package com.invi.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.invi.app.core.AppLogger
import com.invi.app.ui.InviApp
import com.invi.app.ui.InviViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: InviViewModel by viewModels {
        InviViewModel.Factory((application as InviApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        handleIncomingShareIntent(intent)

        setContent {
            InviApp(viewModel = viewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    /**
     * Extracts shared invitation image URI(s) from ACTION_SEND and ACTION_SEND_MULTIPLE
     * intents (WhatsApp, Instagram, Messages, Gallery, etc.) and immediately kicks off scanning.
     */
    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        val type = intent.type.orEmpty()
        if (!type.startsWith("image/")) return

        val uris = mutableListOf<Uri>()
        when (action) {
            Intent.ACTION_SEND -> {
                val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) uris += uri
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list: ArrayList<Uri>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (list != null) uris.addAll(list)
            }
        }

        if (uris.isEmpty()) return

        AppLogger.i("MainActivity", "Received ${uris.size} shared image URI(s) via $action")

        // Best-effort persistable permission if granted by source app
        uris.forEach { uri ->
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }

        // Prevent re-processing the same share intent on configuration change
        intent.action = Intent.ACTION_MAIN
        viewModel.onSharedImagesReceived(uris)
    }
}
