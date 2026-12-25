package com.invi.app.ocr

import androidx.exifinterface.media.ExifInterface
import com.invi.app.data.ocr.AndroidImageLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies real image format detection (JPG, PNG, WebP fixtures), EXIF rotation math,
 * and memory-safe downsampling calculations.
 *
 * NOTE: This test validates image-format handling and decoding prep on JVM — it does NOT
 * run ML Kit OCR. Real ML Kit OCR execution requires an Android device/emulator
 * (see androidTest/java/com/invi/app/ocr/MlKitOcrInstrumentedTest.kt).
 */
class ImageLoaderFormatTest {

    private fun readFixture(name: String): ByteArray {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "Missing fixture: fixtures/$name"
        }
        return stream.use { it.readBytes() }
    }

    @Test
    fun `10 detects real PNG JPG and WebP invitation fixtures by magic bytes`() {
        val pngBytes = readFixture("tech_fest.png")
        val jpgBytes = readFixture("tech_fest.jpg")
        val webpBytes = readFixture("tech_fest.webp")
        val blurryJpg = readFixture("tech_fest_blurry.jpg")

        assertTrue(pngBytes.isNotEmpty())
        assertTrue(jpgBytes.isNotEmpty())
        assertTrue(webpBytes.isNotEmpty())
        assertTrue(blurryJpg.isNotEmpty())

        assertEquals("image/png", AndroidImageLoader.detectMimeTypeFromBytes(pngBytes))
        assertEquals("image/jpeg", AndroidImageLoader.detectMimeTypeFromBytes(jpgBytes))
        assertEquals("image/webp", AndroidImageLoader.detectMimeTypeFromBytes(webpBytes))
        assertEquals("image/jpeg", AndroidImageLoader.detectMimeTypeFromBytes(blurryJpg))
    }

    @Test
    fun `rejects non image or truncated byte sequences`() {
        assertNull(AndroidImageLoader.detectMimeTypeFromBytes(ByteArray(0)))
        assertNull(AndroidImageLoader.detectMimeTypeFromBytes("not an image".toByteArray()))
    }

    @Test
    fun `computes safe power-of-two downsample factor`() {
        assertEquals(1, AndroidImageLoader.calculateInSampleSize(1080, 1350, 2560))
        assertEquals(2, AndroidImageLoader.calculateInSampleSize(4000, 3000, 2560))
        assertEquals(4, AndroidImageLoader.calculateInSampleSize(8000, 6000, 2560))
    }

    @Test
    fun `maps EXIF orientations to expected rotation degrees`() {
        assertEquals(0, AndroidImageLoader.exifOrientationToDegrees(ExifInterface.ORIENTATION_NORMAL))
        assertEquals(90, AndroidImageLoader.exifOrientationToDegrees(ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(180, AndroidImageLoader.exifOrientationToDegrees(ExifInterface.ORIENTATION_ROTATE_180))
        assertEquals(270, AndroidImageLoader.exifOrientationToDegrees(ExifInterface.ORIENTATION_ROTATE_270))
    }
}
