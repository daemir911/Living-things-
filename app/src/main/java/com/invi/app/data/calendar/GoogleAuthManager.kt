package com.invi.app.data.calendar

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.invi.app.core.AppLogger
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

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

    fun getPackageName(): String = context.packageName

    /**
     * Computes the live SHA-1 certificate fingerprint of the currently installed APK.
     * Useful for registering the exact Android OAuth 2.0 Client ID in Google Cloud Console.
     */
    fun getAppSigningSha1(): String {
        return runCatching {
            val pm = context.packageManager
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val sigs = info.signingInfo?.apkContentsSigners
                sigs?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures?.firstOrNull()?.toByteArray()
            } ?: return "Unavailable"

            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        }.getOrElse { "Unavailable" }
    }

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
     * Parses the ActivityResult returned after the user completes (or Play Services cancels)
     * the Google consent/account picker. Always inspects [data] even when [resultCode] is
     * RESULT_CANCELED so real ApiException codes (like DEVELOPER_ERROR / 10) are surfaced honestly.
     */
    fun handleAuthorizationActivityResult(resultCode: Int, data: Intent?): GoogleAuthOutcome {
        if (data != null) {
            try {
                val authResult = authClient.getAuthorizationResultFromIntent(data)
                if (resultCode == Activity.RESULT_OK) {
                    return processAuthorizationResult(authResult)
                }
                if (!authResult.accessToken.isNullOrBlank()) {
                    return processAuthorizationResult(authResult)
                }
            } catch (e: ApiException) {
                AppLogger.e(TAG, "Auth result ApiException code=${e.statusCode} (resultCode=$resultCode): ${e.message}", e)
                return mapApiException(e)
            } catch (e: Exception) {
                AppLogger.w(TAG, "Could not parse authorization intent on resultCode=$resultCode: ${e.message}")
            }
        }

        if (resultCode != Activity.RESULT_OK) {
            val sha1 = getAppSigningSha1()
            AppLogger.w(TAG, "Google Calendar auth returned resultCode=$resultCode (dataNull=${data == null})")
            return GoogleAuthOutcome.ConfigurationError(
                "Google Calendar could not complete authorization (code $resultCode). " +
                    "If you tapped Cancel, try again. Otherwise, register this app in Google Cloud Console " +
                    "with package \"${context.packageName}\" and SHA-1 \"$sha1\", enable Google Calendar API, " +
                    "and add your email as an OAuth Test User (see GOOGLE_CALENDAR_SETUP.md)."
            )
        }

        return GoogleAuthOutcome.Denied(
            "Google authorization did not return account data. Please try connecting again."
        )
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
        val sha1 = getAppSigningSha1()
        return when (e.statusCode) {
            CommonStatusCodes.DEVELOPER_ERROR -> GoogleAuthOutcome.ConfigurationError(
                "Google Cloud OAuth client is not registered for this APK.\n" +
                    "Package: ${context.packageName}\n" +
                    "SHA-1: $sha1\n" +
                    "Enable Google Calendar API and add this Android OAuth client + Test User in Google Cloud Console."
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
                "Google authorization failed (code ${e.statusCode}). ${e.localizedMessage.orEmpty()}\n" +
                    "Package: ${context.packageName} • SHA-1: $sha1".trim()
            )
        }
    }
}
