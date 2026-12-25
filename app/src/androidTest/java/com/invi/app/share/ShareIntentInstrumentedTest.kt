package com.invi.app.share

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.invi.app.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies INVI registers correctly in Android's share sheet for ACTION_SEND and ACTION_SEND_MULTIPLE
 * image MIME intents (e.g., WhatsApp, Instagram, Gallery, Messages).
 */
@RunWith(AndroidJUnit4::class)
class ShareIntentInstrumentedTest {

    @Test
    fun mainActivityHandlesSingleImageSendIntent() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            `package` = context.packageName
        }
        val matches = context.packageManager.queryIntentActivities(intent, 0)
        assertTrue(matches.any { it.activityInfo.name == MainActivity::class.java.name })
    }

    @Test
    fun mainActivityHandlesMultipleImageSendIntent() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            `package` = context.packageName
        }
        val matches = context.packageManager.queryIntentActivities(intent, 0)
        assertTrue(matches.any { it.activityInfo.name == MainActivity::class.java.name })
    }
}
