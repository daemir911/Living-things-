package com.invi.app.core

import android.content.Context
import com.invi.app.data.calendar.GoogleAuthManager
import com.invi.app.data.calendar.GoogleCalendarApiClient
import com.invi.app.data.local.InviDatabase
import com.invi.app.data.local.UserPreferencesDataStore
import com.invi.app.data.ocr.AndroidImageLoader
import com.invi.app.data.ocr.MlKitTextRecognizerEngine
import com.invi.app.data.parser.InvitationParser
import com.invi.app.data.repository.InvitationRepository
import com.invi.app.data.repository.ScanPipeline

/**
 * Simple manual dependency container avoiding heavyweight reflection DI setup.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: InviDatabase by lazy { InviDatabase.getInstance(appContext) }
    val preferences: UserPreferencesDataStore by lazy { UserPreferencesDataStore(appContext) }
    val imageLoader: AndroidImageLoader by lazy { AndroidImageLoader(appContext) }
    val textRecognizer: MlKitTextRecognizerEngine by lazy { MlKitTextRecognizerEngine() }
    val invitationParser: InvitationParser by lazy { InvitationParser() }
    val authManager: GoogleAuthManager by lazy { GoogleAuthManager(appContext) }
    val calendarApiClient: GoogleCalendarApiClient by lazy { GoogleCalendarApiClient() }

    val scanPipeline: ScanPipeline by lazy {
        ScanPipeline(
            imageLoader = imageLoader,
            textRecognizer = textRecognizer,
            parser = invitationParser,
            dao = database.scannedInvitationDao()
        )
    }

    val repository: InvitationRepository by lazy {
        InvitationRepository(
            dao = database.scannedInvitationDao(),
            calendarApi = calendarApiClient
        )
    }
}
