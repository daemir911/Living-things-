package com.invi.app.data.ocr

import android.graphics.Bitmap
import android.os.SystemClock
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.invi.app.core.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

interface TextRecognizerEngine {
    suspend fun recognize(bitmap: Bitmap, rotationDegrees: Int = 0): OcrResult
}

/**
 * Production on-device OCR engine backed by Google ML Kit Text Recognition (Latin script).
 * Runs completely locally with no external network calls or paid APIs.
 */
class MlKitTextRecognizerEngine : TextRecognizerEngine {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    companion object {
        private const val TAG = "MlKitOCR"
    }

    override suspend fun recognize(bitmap: Bitmap, rotationDegrees: Int): OcrResult =
        withContext(Dispatchers.Default) {
            val startMs = SystemClock.elapsedRealtime()
            AppLogger.i(TAG, "Starting ML Kit OCR on ${bitmap.width}x${bitmap.height} bitmap")

            val inputImage = InputImage.fromBitmap(bitmap, rotationDegrees)
            val visionText = recognizer.process(inputImage).await()

            val blocks = visionText.textBlocks.map { block ->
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

            val durationMs = SystemClock.elapsedRealtime() - startMs
            val result = OcrResult(
                fullText = visionText.text.trim(),
                blocks = blocks,
                imageWidth = bitmap.width,
                imageHeight = bitmap.height,
                durationMs = durationMs
            )

            AppLogger.i(
                TAG,
                "ML Kit OCR completed in ${durationMs}ms: ${blocks.size} blocks, " +
                    "${blocks.sumOf { it.lines.size }} lines, ${result.fullText.length} chars"
            )
            result
        }
}
