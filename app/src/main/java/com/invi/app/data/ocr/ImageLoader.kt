package com.invi.app.data.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.exifinterface.media.ExifInterface
import com.invi.app.core.AppLogger
import com.invi.app.core.ImageHashUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Loaded, EXIF-oriented, memory-safe invitation image ready for ML Kit OCR and persisted locally
 * so temporary share-intent permissions do not break later viewing.
 */
data class LoadedImage(
    val bitmap: Bitmap,
    val localFile: File,
    val localUri: Uri,
    val mimeType: String,
    val sha256: String,
    val originalWidth: Int,
    val originalHeight: Int,
    val orientationDegrees: Int
)

class ImageLoadException(message: String, cause: Throwable? = null) : IOException(message, cause)

interface InvitationImageLoader {
    suspend fun loadAndPersist(uri: Uri): LoadedImage
}

/**
 * Loads JPG, JPEG, PNG, and WebP images from content:// (WhatsApp, Photo Picker, Gallery,
 * Instagram, Messages) and file:// URIs, applies EXIF orientation, downsamples oversized images
 * cleanly, validates format, and caches a private copy inside app storage.
 */
class AndroidImageLoader(
    private val context: Context,
    private val maxDimensionPx: Int = 2560,
    private val maxBytes: Long = 25L * 1024L * 1024L // 25 MB safety limit
) : InvitationImageLoader {

    companion object {
        private const val TAG = "ImageLoader"
        private const val SCANS_DIR = "scans"

        val SUPPORTED_MIME_TYPES = setOf(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "image/webp"
        )

        fun detectMimeTypeFromBytes(bytes: ByteArray): String? {
            if (bytes.size < 12) return null
            // JPEG: FF D8 FF
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
                return "image/jpeg"
            }
            // PNG: 89 50 4E 47 0D 0A 1A 0A
            if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
            ) {
                return "image/png"
            }
            // WebP: RIFF....WEBP
            if (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
            ) {
                return "image/webp"
            }
            return null
        }

        fun extensionForMime(mime: String): String = when (mime.lowercase()) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }

        fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
            var sampleSize = 1
            val largest = maxOf(width, height)
            while (largest / sampleSize > maxDim) {
                sampleSize *= 2
            }
            return sampleSize.coerceAtLeast(1)
        }

        fun exifOrientationToDegrees(orientation: Int): Int = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_TRANSPOSE -> 90
            ExifInterface.ORIENTATION_ROTATE_180,
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> 180
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_TRANSVERSE -> 270
            else -> 0
        }

        fun applyExifTransform(bitmap: Bitmap, orientation: Int): Bitmap {
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_NORMAL -> return bitmap
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                    matrix.setRotate(180f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.setRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.setRotate(-90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
                else -> return bitmap
            }
            val transformed = Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true
            )
            if (transformed !== bitmap) {
                bitmap.recycle()
            }
            return transformed
        }
    }

    override suspend fun loadAndPersist(uri: Uri): LoadedImage = withContext(Dispatchers.IO) {
        AppLogger.i(TAG, "Loading invitation image from URI scheme=${uri.scheme}")

        val rawBytes = readBytesSafely(uri)
        if (rawBytes.isEmpty()) {
            throw ImageLoadException("The selected image file is empty.")
        }

        val resolvedMime = resolveMimeType(uri, rawBytes)
        if (resolvedMime !in SUPPORTED_MIME_TYPES) {
            throw ImageLoadException(
                "Unsupported image format ($resolvedMime). Please select a JPG, JPEG, PNG, or WebP invitation image."
            )
        }

        val exifOrientation = readExifOrientation(rawBytes)
        val orientationDegrees = exifOrientationToDegrees(exifOrientation)

        val bounds = decodeBounds(rawBytes)
        if (bounds.first <= 0 || bounds.second <= 0) {
            throw ImageLoadException("Could not decode image dimensions. The file may be corrupted.")
        }

        val bitmap = decodeOrientedBitmap(rawBytes, exifOrientation, bounds.first, bounds.second)
            ?: throw ImageLoadException("Could not decode the invitation image. It may be corrupted or incomplete.")

        val sha256 = ImageHashUtil.sha256Hex(rawBytes)
        val persistedFile = persistImageCopy(rawBytes, sha256, resolvedMime)

        AppLogger.i(
            TAG,
            "Loaded image ${bitmap.width}x${bitmap.height} (orig ${bounds.first}x${bounds.second}, " +
                "mime=$resolvedMime, exifDeg=$orientationDegrees, sha=${sha256.take(10)})"
        )

        LoadedImage(
            bitmap = bitmap,
            localFile = persistedFile,
            localUri = Uri.fromFile(persistedFile),
            mimeType = resolvedMime,
            sha256 = sha256,
            originalWidth = bounds.first,
            originalHeight = bounds.second,
            orientationDegrees = orientationDegrees
        )
    }

    private fun readBytesSafely(uri: Uri): ByteArray {
        val stream = try {
            context.contentResolver.openInputStream(uri)
        } catch (se: SecurityException) {
            throw ImageLoadException(
                "Permission to read this image expired. Please share or select the invitation again.",
                se
            )
        } catch (e: Exception) {
            throw ImageLoadException("Unable to open the selected image: ${e.message}", e)
        } ?: throw ImageLoadException("Unable to read the selected image URI.")

        return stream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw ImageLoadException("Image is too large (over 25 MB). Please share a smaller copy.")
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
    }

    private fun resolveMimeType(uri: Uri, bytes: ByteArray): String {
        // Prefer magic bytes so WhatsApp/provider URIs without extensions work reliably.
        detectMimeTypeFromBytes(bytes)?.let { return it }

        val resolverMime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (!resolverMime.isNullOrBlank()) {
            return if (resolverMime.equals("image/jpg", ignoreCase = true)) {
                "image/jpeg"
            } else {
                resolverMime.lowercase()
            }
        }

        val ext = MimeTypeMap.getFileExtensionFromUrl(uri.toString())
        val mapped = ext?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.lowercase()) }
        return mapped?.lowercase() ?: "unknown"
    }

    private fun readExifOrientation(bytes: ByteArray): Int {
        return runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }

    private fun decodeBounds(bytes: ByteArray): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        return opts.outWidth to opts.outHeight
    }

    private fun decodeOrientedBitmap(
        bytes: ByteArray,
        exifOrientation: Int,
        origWidth: Int,
        origHeight: Int
    ): Bitmap? {
        val sampleSize = calculateInSampleSize(origWidth, origHeight, maxDimensionPx)

        // Use ImageDecoder on API 28+ (handles EXIF orientation & WebP cleanly); fallback to BitmapFactory.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(bytes)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val largest = maxOf(info.size.width, info.size.height)
                    if (largest > maxDimensionPx) {
                        val scale = maxDimensionPx.toFloat() / largest.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
            if (decoded != null) {
                return if (decoded.config != Bitmap.Config.ARGB_8888) {
                    decoded.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    decoded
                }
            }
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
        return applyExifTransform(raw, exifOrientation)
    }

    private fun persistImageCopy(bytes: ByteArray, sha256: String, mimeType: String): File {
        val dir = File(context.filesDir, SCANS_DIR).apply { mkdirs() }
        val ext = extensionForMime(mimeType)
        val target = File(dir, "$sha256.$ext")
        if (!target.exists()) {
            FileOutputStream(target).use { out ->
                out.write(bytes)
                out.flush()
            }
        }
        return target
    }
}
