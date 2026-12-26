package com.invi.app.data.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.SystemClock
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.invi.app.core.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

interface TextRecognizerEngine {
    suspend fun recognize(bitmap: Bitmap, rotationDegrees: Int = 0): OcrResult
}

/**
 * Multi-pass on-device OCR engine backed by Google ML Kit Text Recognition (Latin script).
 *
 * Pass 1: runs ML Kit directly on the oriented original bitmap (fast path).
 * Pass 2: if text is sparse or no month/date token is spotted (common on dark, stylized,
 *         or low-contrast posters & cards), runs a grayscale + high-contrast pass (inverted
 *         automatically for dark backgrounds) and merges any newly recovered blocks/lines.
 *
 * Runs 100% locally with zero network calls or paid APIs.
 */
class MlKitTextRecognizerEngine : TextRecognizerEngine {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    companion object {
        private const val TAG = "MlKitOCR"
        private val MONTH_HINT_REGEX = Regex(
            "\\b(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|" +
                "aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?|" +
                "\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{2,4})\\b",
            RegexOption.IGNORE_CASE
        )

        fun shouldRunEnhancedPass(text: String): Boolean {
            val trimmed = text.trim()
            if (trimmed.length < 90) return true
            if (!MONTH_HINT_REGEX.containsMatchIn(trimmed)) return true
            return false
        }

        /**
         * Merges newly discovered lines/blocks from an enhanced OCR pass while avoiding duplicates.
         */
        fun mergeBlocks(primary: List<OcrBlock>, secondary: List<OcrBlock>): Pair<List<OcrBlock>, Int> {
            val seenLines = primary
                .flatMap { it.lines }
                .map { normalizeKey(it.text) }
                .filter { it.isNotEmpty() }
                .toMutableSet()

            val extraBlocks = mutableListOf<OcrBlock>()
            var addedLines = 0

            for (block in secondary) {
                val freshLines = block.lines.filter { line ->
                    val key = normalizeKey(line.text)
                    key.length >= 2 && seenLines.add(key)
                }
                if (freshLines.isNotEmpty()) {
                    extraBlocks += block.copy(
                        text = freshLines.joinToString("\n") { it.text },
                        lines = freshLines
                    )
                    addedLines += freshLines.size
                }
            }
            return (primary + extraBlocks) to addedLines
        }

        private fun normalizeKey(text: String): String =
            text.lowercase(Locale.ENGLISH).replace(Regex("[^a-z0-9]"), "")
    }

    override suspend fun recognize(bitmap: Bitmap, rotationDegrees: Int): OcrResult =
        withContext(Dispatchers.Default) {
            val startMs = SystemClock.elapsedRealtime()
            AppLogger.i(TAG, "Starting ML Kit OCR Pass 1 on ${bitmap.width}x${bitmap.height} bitmap")

            val pass1Text = recognizer.process(InputImage.fromBitmap(bitmap, rotationDegrees)).await()
            var mergedBlocks = extractBlocks(pass1Text)
            var fullText = pass1Text.text.trim()
            var enhancedUsed = false

            if (shouldRunEnhancedPass(fullText)) {
                AppLogger.i(TAG, "Running enhanced high-contrast OCR Pass 2 (pass1Chars=${fullText.length})")
                var enhanced: Bitmap? = null
                try {
                    val isDark = estimateAverageLuminance(bitmap) < 120.0
                    enhanced = createHighContrastBitmap(bitmap, invert = isDark)
                    val pass2Text = recognizer.process(InputImage.fromBitmap(enhanced, rotationDegrees)).await()
                    val pass2Blocks = extractBlocks(pass2Text)
                    val (combined, addedCount) = mergeBlocks(mergedBlocks, pass2Blocks)
                    if (addedCount > 0) {
                        mergedBlocks = combined
                        fullText = mergedBlocks.joinToString("\n") { it.text }.trim()
                        enhancedUsed = true
                        AppLogger.i(TAG, "Enhanced OCR Pass 2 recovered $addedCount new line(s) (invert=$isDark)")
                    }
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Enhanced OCR Pass 2 skipped: ${e.message}")
                } finally {
                    runCatching { enhanced?.recycle() }
                }
            }

            val durationMs = SystemClock.elapsedRealtime() - startMs
            val result = OcrResult(
                fullText = fullText,
                blocks = mergedBlocks,
                imageWidth = bitmap.width,
                imageHeight = bitmap.height,
                durationMs = durationMs,
                enhancedPassUsed = enhancedUsed
            )

            AppLogger.i(
                TAG,
                "ML Kit OCR completed in ${durationMs}ms (enhanced=$enhancedUsed): " +
                    "${mergedBlocks.size} blocks, ${mergedBlocks.sumOf { it.lines.size }} lines, ${fullText.length} chars"
            )
            result
        }

    private fun extractBlocks(visionText: Text): List<OcrBlock> {
        return visionText.textBlocks.map { block ->
            val blockBounds = block.boundingBox?.let {
                OcrBounds(it.left, it.top, it.right, it.bottom)
            }
            val lines = block.lines.map { line ->
                val lineBounds = line.boundingBox?.let {
                    OcrBounds(it.left, it.top, it.right, it.bottom)
                }
                OcrLine(
                    text = line.text.trim(),
                    bounds = lineBounds,
                    confidence = runCatching { line.confidence }.getOrNull()
                )
            }.filter { it.text.isNotEmpty() }

            OcrBlock(
                text = block.text.trim(),
                lines = lines,
                bounds = blockBounds
            )
        }.filter { it.text.isNotEmpty() }
    }

    private fun estimateAverageLuminance(bitmap: Bitmap): Double {
        val stepX = (bitmap.width / 20).coerceAtLeast(1)
        val stepY = (bitmap.height / 20).coerceAtLeast(1)
        var sum = 0.0
        var count = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val px = bitmap.getPixel(x, y)
                sum += 0.299 * Color.red(px) + 0.587 * Color.green(px) + 0.114 * Color.blue(px)
                count++
                x += stepX
            }
            y += stepY
        }
        return if (count > 0) sum / count else 128.0
    }

    private fun createHighContrastBitmap(source: Bitmap, invert: Boolean): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val gray = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.65f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        gray.postConcat(contrastMatrix)
        if (invert) {
            gray.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        -1f, 0f, 0f, 0f, 255f,
                        0f, -1f, 0f, 0f, 255f,
                        0f, 0f, -1f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(gray)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }
}
