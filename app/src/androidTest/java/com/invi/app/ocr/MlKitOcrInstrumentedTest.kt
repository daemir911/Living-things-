package com.invi.app.ocr

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.invi.app.data.ocr.MlKitTextRecognizerEngine
import com.invi.app.data.parser.InvitationParser
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime

/**
 * Instrumented test that executes REAL on-device Google ML Kit Text Recognition
 * on the bundled invitation PNG fixture, then feeds the real OCR output into [InvitationParser].
 *
 * Run on an Android device or emulator via: ./gradlew connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class MlKitOcrInstrumentedTest {

    @Test
    fun realMlKitOcrReadsBundledInvitationAndExtractsCorrectEventAndRsvpDates() = runTest {
        val context = InstrumentationRegistry.getInstrumentation().context
        val bitmap = context.assets.open("fixtures/tech_fest.png").use { stream ->
            BitmapFactory.decodeStream(stream)
        }
        val engine = MlKitTextRecognizerEngine()
        val ocrResult = engine.recognize(bitmap)
        bitmap.recycle()

        assertTrue("OCR text should not be empty", ocrResult.fullText.isNotBlank())
        assertTrue(ocrResult.fullText.contains("Tech Fest", ignoreCase = true))

        val parsed = InvitationParser().parse(ocrResult, LocalDate.of(2026, 12, 25))
        assertEquals(LocalDate.of(2027, 1, 16), parsed.eventDate)
        assertEquals(LocalDate.of(2027, 1, 10), parsed.rsvpDeadline)
        assertEquals(LocalTime.of(18, 0), parsed.startTime)
        assertTrue(parsed.venue.contains("Ramdeobaba", ignoreCase = true))
    }
}
