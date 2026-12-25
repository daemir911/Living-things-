package com.invi.app.data.calendar

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.invi.app.core.AppLogger
import kotlinx.coroutines.tasks.await

/**
 * Result of requesting Google Calendar OAuth authorization via Google Identity Services.
 */
sealed class GoogleAuthOutcome {
    data class Authorized(
        val accessToken: String,
        val accountEmail: String?
    ) : GoogleAuthOutcome()

    data class ResolutionRequired(
        val pendingIntent: PendingIntent
    ) : GoogleAuthOutcome()

    data class Denied(val message: String) : GoogleAuthOutcome()
    data class ConfigurationError(val message: String) : GoogleAuthOutcome()
    data class Failed(val message: String) : GoogleAuthOutcome()
}

/**
 * Manages Google OAuth authorization using the official Google Identity Services
 * AuthorizationClient API.
 *
 * - Never collects or stores user passwords.
 * - Never persists access tokens to disk (memory cache only, cleared on disconnect/expiry).
 * - Requests minimal required Calendar scopes:
 *   1. calendar.events   (create/read events & reminders)
 *   2. calendar.readonly (list user's calendars to select primary or another calendar)
 */
class GoogleAuthManager(private val context: Context) {

    companion object {
        private const val TAG = "GoogleAuth"
        const val SCOPE_CALENDAR_EVENTS = "https://www.googleapis.com/auth/calendar.events"
        const val SCOPE_CALENDAR_READONLY = "https://www.googleapis.com/auth/calendar.readonly"

        val REQUIRED_SCOPES: List<Scope> = listOf(
            Scope(SCOPE_CALENDAR_EVENTS),
            Scope(SCOPE_CALENDAR_READONLY)
        )
    }

    @Volatile
    private var cachedAccessToken: String? = null

    @Volatile
    private var cachedAccountEmail: String? = null

    private val authClient by lazy {
        Identity.getAuthorizationClient(context.applicationContext)
    }

    fun getInMemoryAccessToken(): String? = cachedAccessToken

    fun getInMemoryAccountEmail(): String? = cachedAccountEmail

    fun invalidateToken() {
        cachedAccessToken = null
        AppLogger.i(TAG, "Cleared in-memory OAuth access token")
    }

    fun disconnect() {
        cachedAccessToken = null
        cachedAccountEmail = null
        AppLogger.i(TAG, "Disconnected Google account state from memory")
    }

    /**
     * Initiates Google Identity Services OAuth authorization.
     * If the user has not yet consented (or needs to pick an account), returns [GoogleAuthOutcome.ResolutionRequired]
     * with a [PendingIntent] to launch via ActivityResultContracts.StartIntentSenderForResult.
     */
    suspend fun authorize(): GoogleAuthOutcome {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(REQUIRED_SCOPES)
                .build()

            val result = authClient.authorize(request).await()
            processAuthorizationResult(result)
        } catch (e: ApiException) {
            AppLogger.e(TAG, "GIS authorize ApiException code=${e.statusCode}: ${e.message}", e)
            mapApiException(e)
        } catch (e: Exception) {
            AppLogger.e(TAG, "Unexpected error during Google authorization", e)
            GoogleAuthOutcome.Failed(
                e.message ?: "Unable to connect Google account right now. Please try again."
            )
        }
    }

    /**
     * Parses the ActivityResult returned after the user completes the Google consent/account picker.
     */
    fun handleAuthorizationActivityResult(resultCode: Int, data: Intent?): GoogleAuthOutcome {
        if (resultCode != Activity.RESULT_OK || data == null) {
            AppLogger.w(TAG, "User cancelled or denied Google Calendar consent (resultCode=$resultCode)")
            return GoogleAuthOutcome.Denied(
                "Google Calendar authorization was cancelled. INVI needs Calendar access to save events."
            )
        }
        return try {
            val authResult = authClient.getAuthorizationResultFromIntent(data)
            processAuthorizationResult(authResult)
        } catch (e: ApiException) {
            AppLogger.e(TAG, "Failed extracting auth result code=${e.statusCode}", e)
            mapApiException(e)
        } catch (e: Exception) {
            AppLogger.e(TAG, "Unexpected error reading authorization result", e)
            GoogleAuthOutcome.Failed(e.message ?: "Failed to complete Google authorization.")
        }
    }

    private fun processAuthorizationResult(result: AuthorizationResult): GoogleAuthOutcome {
        if (result.hasResolution()) {
            val pendingIntent = result.pendingIntent
                ?: return GoogleAuthOutcome.Failed("Google authorization requires consent, but no consent prompt was returned.")
            AppLogger.i(TAG, "Google authorization requires interactive user consent")
            return GoogleAuthOutcome.ResolutionRequired(pendingIntent)
        }

        val token = result.accessToken
        if (token.isNullOrBlank()) {
            return GoogleAuthOutcome.Denied(
                "No access token was granted. Please approve Google Calendar permissions to continue."
            )
        }

        val email = result.toGoogleSignInAccount()?.email
        cachedAccessToken = token
        if (!email.isNullOrBlank()) {
            cachedAccountEmail = email
        }
        AppLogger.i(TAG, "Google Calendar authorization succeeded (accountPresent=${email != null})")
        return GoogleAuthOutcome.Authorized(
            accessToken = token,
            accountEmail = email ?: cachedAccountEmail
        )
    }

    private fun mapApiException(e: ApiException): GoogleAuthOutcome {
        return when (e.statusCode) {
            CommonStatusCodes.DEVELOPER_ERROR -> GoogleAuthOutcome.ConfigurationError(
                "Google Cloud OAuth client is not configured for this build's package name (com.invi.app) " +
                    "and SHA-1 signing fingerprint. Follow GOOGLE_CALENDAR_SETUP.md to register the Android OAuth client."
            )
            CommonStatusCodes.SIGN_IN_REQUIRED -> GoogleAuthOutcome.Denied(
                "Please select a Google account to authorize Calendar access."
            )
            CommonStatusCodes.NETWORK_ERROR -> GoogleAuthOutcome.Failed(
                "Network error while contacting Google Play Services. Check your internet connection."
            )
            CommonStatusCodes.INTERNAL_ERROR -> GoogleAuthOutcome.Failed(
                "Google Play Services encountered an internal error. Please try again."
            )
            CommonStatusCodes.API_NOT_CONNECTED -> GoogleAuthOutcome.ConfigurationError(
                "Google Play Services is unavailable or outdated on this device."
            )
            16 -> GoogleAuthOutcome.Denied("Google authorization was cancelled.")
            else -> GoogleAuthOutcome.Failed(
                "Google authorization failed (code ${e.statusCode}). ${e.localizedMessage.orEmpty()}".trim()
            )
        }
    }
}
