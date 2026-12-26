package com.invi.app.data.calendar

import android.accounts.Account
import android.accounts.AccountManager
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.invi.app.core.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * Result of requesting Google Calendar OAuth authorization.
 */
sealed class GoogleAuthOutcome {
    data class Authorized(
        val accessToken: String,
        val accountEmail: String?
    ) : GoogleAuthOutcome()

    data class ResolutionRequired(
        val pendingIntent: PendingIntent
    ) : GoogleAuthOutcome()

    data class IntentRequired(
        val intent: Intent
    ) : GoogleAuthOutcome()

    data class Denied(val message: String) : GoogleAuthOutcome()
    data class ConfigurationError(val message: String) : GoogleAuthOutcome()
    data class Failed(val message: String) : GoogleAuthOutcome()
}

/**
 * Manages Google OAuth authorization using:
 * 1. Primary: Official Google Identity Services `Identity.getAuthorizationClient(activity)`
 * 2. Fallback: Android `AccountManager` account picker + `GoogleAuthUtil.getToken`
 *    (same official OAuth scopes & Google Cloud client; recovers on OEM devices where GIS
 *    returns `CommonStatusCodes.INTERNAL_ERROR` / code 8).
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

        private const val OAUTH2_SCOPE_STRING =
            "oauth2:$SCOPE_CALENDAR_EVENTS $SCOPE_CALENDAR_READONLY"
    }

    @Volatile
    private var cachedAccessToken: String? = null

    @Volatile
    private var cachedAccountEmail: String? = null

    @Volatile
    private var pendingFallbackAccountEmail: String? = null

    private fun getAuthClient(activity: Activity? = null) =
        Identity.getAuthorizationClient(activity ?: context.applicationContext)

    fun getInMemoryAccessToken(): String? = cachedAccessToken

    fun getInMemoryAccountEmail(): String? = cachedAccountEmail

    fun getPackageName(): String = context.packageName

    /**
     * Computes the live SHA-1 certificate fingerprint of the currently installed APK.
     */
    fun getAppSigningSha1(): String {
        return runCatching {
            val pm = context.packageManager
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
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
        val oldToken = cachedAccessToken
        cachedAccessToken = null
        if (!oldToken.isNullOrBlank()) {
            runCatching { GoogleAuthUtil.clearToken(context.applicationContext, oldToken) }
        }
        AppLogger.i(TAG, "Cleared in-memory OAuth access token")
    }

    fun disconnect() {
        invalidateToken()
        cachedAccountEmail = null
        pendingFallbackAccountEmail = null
        AppLogger.i(TAG, "Disconnected Google account state from memory")
    }

    /**
     * Primary flow: Google Identity Services `AuthorizationClient.authorize()`.
     * Prefers an [Activity] context to avoid OEM Play Services `INTERNAL_ERROR` (code 8).
     */
    suspend fun authorize(activity: Activity? = null): GoogleAuthOutcome {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(REQUIRED_SCOPES)
                .build()

            val result = getAuthClient(activity).authorize(request).await()
            processAuthorizationResult(result)
        } catch (e: ApiException) {
            AppLogger.e(
                TAG,
                "GIS authorize ApiException code=${e.statusCode} statusMsg=${e.status.statusMessage}: ${e.message}",
                e
            )
            mapApiException(e)
        } catch (e: Exception) {
            AppLogger.e(TAG, "Unexpected error during Google authorization", e)
            GoogleAuthOutcome.Failed(
                e.message ?: "Unable to connect Google account right now. Please try again."
            )
        }
    }

    /**
     * Fallback account picker intent (uses official Google OAuth2 via Play Services `GoogleAuthUtil`).
     * Works with any Google account on the device and surfaces real consent errors clearly.
     */
    fun createAccountPickerIntent(): Intent {
        return AccountManager.newChooseAccountIntent(
            null,
            null,
            arrayOf("com.google"),
            null,
            null,
            null,
            null
        )
    }

    /**
     * Exchanges the chosen Google account for an OAuth2 Calendar access token via `GoogleAuthUtil`.
     * Runs off the main thread. If user consent is needed, returns [GoogleAuthOutcome.IntentRequired]
     * containing Google's official consent screen [Intent].
     */
    suspend fun authorizeWithPickedAccount(accountEmail: String): GoogleAuthOutcome =
        withContext(Dispatchers.IO) {
            pendingFallbackAccountEmail = accountEmail
            try {
                val account = Account(accountEmail, "com.google")
                val token = GoogleAuthUtil.getToken(context.applicationContext, account, OAUTH2_SCOPE_STRING)
                cachedAccessToken = token
                cachedAccountEmail = accountEmail
                AppLogger.i(TAG, "Fallback GoogleAuthUtil authorization succeeded")
                GoogleAuthOutcome.Authorized(accessToken = token, accountEmail = accountEmail)
            } catch (e: UserRecoverableAuthException) {
                val recoveryIntent = e.intent
                if (recoveryIntent != null) {
                    AppLogger.i(TAG, "GoogleAuthUtil requires user consent screen")
                    GoogleAuthOutcome.IntentRequired(recoveryIntent)
                } else {
                    GoogleAuthOutcome.Failed("Google requires permission approval, but no consent prompt was returned.")
                }
            } catch (e: Exception) {
                val sha1 = getAppSigningSha1()
                AppLogger.e(TAG, "GoogleAuthUtil token error: ${e.message}", e)
                GoogleAuthOutcome.ConfigurationError(
                    "Google account sign-in failed: ${e.localizedMessage ?: e.javaClass.simpleName}\n" +
                        "Check: (1) Android OAuth client package=${context.packageName} & SHA-1=$sha1, " +
                        "(2) Google Calendar API enabled, (3) OAuth consent screen Published (for any Google account) or email added to Test Users, " +
                        "(4) phone date/time set to Automatic."
                )
            }
        }

    suspend fun retryPendingFallbackAccount(): GoogleAuthOutcome {
        val email = pendingFallbackAccountEmail
            ?: return GoogleAuthOutcome.Failed("No Google account selected. Please pick an account again.")
        return authorizeWithPickedAccount(email)
    }

    /**
     * Parses the ActivityResult returned after the user completes (or Play Services cancels)
     * the GIS consent/account picker.
     */
    fun handleAuthorizationActivityResult(
        resultCode: Int,
        data: Intent?,
        activity: Activity? = null
    ): GoogleAuthOutcome {
        if (data != null) {
            try {
                val authResult = getAuthClient(activity).getAuthorizationResultFromIntent(data)
                if (resultCode == Activity.RESULT_OK || !authResult.accessToken.isNullOrBlank()) {
                    return processAuthorizationResult(authResult)
                }
            } catch (e: ApiException) {
                AppLogger.e(
                    TAG,
                    "Auth result ApiException code=${e.statusCode} statusMsg=${e.status.statusMessage} (resultCode=$resultCode)",
                    e
                )
                return mapApiException(e)
            } catch (e: Exception) {
                AppLogger.w(TAG, "Could not parse authorization intent on resultCode=$resultCode: ${e.message}")
            }
        }

        if (resultCode != Activity.RESULT_OK) {
            val sha1 = getAppSigningSha1()
            return GoogleAuthOutcome.ConfigurationError(
                "Google Calendar authorization did not finish (result code $resultCode).\n" +
                    "Tap \"Try Alternate Sign-In\" below, or verify in Google Cloud Console:\n" +
                    "• Android OAuth client: ${context.packageName}\n" +
                    "• SHA-1: $sha1\n" +
                    "• Calendar API enabled & OAuth app Published (or email in Test Users)."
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
        val detail = listOfNotNull(
            e.status.statusMessage?.takeIf { it.isNotBlank() },
            e.localizedMessage?.takeIf { it.isNotBlank() && it != e.status.statusMessage }
        ).joinToString(" • ")

        return when (e.statusCode) {
            CommonStatusCodes.DEVELOPER_ERROR -> GoogleAuthOutcome.ConfigurationError(
                "Google Cloud OAuth client is not registered for this APK (code 10).\n" +
                    "Package: ${context.packageName}\n" +
                    "SHA-1: $sha1\n" +
                    "Make sure client type is Android (not Web), Calendar API is enabled, and the OAuth app is Published (for any Google account)."
            )
            CommonStatusCodes.INTERNAL_ERROR -> GoogleAuthOutcome.ConfigurationError(
                "Google Play Services returned INTERNAL_ERROR (code 8)" +
                    (if (detail.isNotBlank()) ": $detail" else ".") + "\n" +
                    "Tap \"Try Alternate Sign-In\" below. Also check: phone Date/Time = Automatic, Google Play Services up to date, " +
                    "Android OAuth client matches ${context.packageName} + SHA-1, and OAuth consent screen is Published (not Testing) for other Google accounts."
            )
            CommonStatusCodes.SIGN_IN_REQUIRED -> GoogleAuthOutcome.Denied(
                "Please select a Google account to authorize Calendar access."
            )
            CommonStatusCodes.NETWORK_ERROR -> GoogleAuthOutcome.Failed(
                "Network error while contacting Google Play Services (code 7). Check your internet connection."
            )
            CommonStatusCodes.API_NOT_CONNECTED -> GoogleAuthOutcome.ConfigurationError(
                "Google Play Services is unavailable or outdated on this device (code 17)."
            )
            16 -> GoogleAuthOutcome.Denied("Google authorization was cancelled.")
            else -> GoogleAuthOutcome.Failed(
                "Google authorization failed (code ${e.statusCode})" +
                    (if (detail.isNotBlank()) ": $detail" else ".") + "\n" +
                    "Package: ${context.packageName} • SHA-1: $sha1"
            )
        }
    }
}
