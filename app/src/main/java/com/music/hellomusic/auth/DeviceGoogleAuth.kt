package com.music.hellomusic.auth

import android.accounts.Account
import android.accounts.AccountManager
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.music.hellomusic.data.DebugLog as Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Fast YouTube Music sign-in using Google accounts already signed into the device.
 *
 * Uses Android's native account picker ([AccountManager.newChooseAccountIntent])
 * and Google Play services' `weblogin:` token scope so the listener picks an
 * existing device account in one tap instead of typing email, password, and 2FA
 * inside the WebView. Falls back cleanly to standard web login if unavailable.
 */
object DeviceGoogleAuth {

    private const val TAG = "HelloMusic"
    private const val GOOGLE_ACCOUNT_TYPE = "com.google"
    private const val WEBLOGIN_YOUTUBE_SCOPE =
        "weblogin:continue=https%3A%2F%2Fmusic.youtube.com%2F"

    sealed interface Outcome {
        data class LoginUrl(val url: String) : Outcome
        data class NeedsConsent(val intent: Intent) : Outcome
        data object FallbackToWebLogin : Outcome
    }

    /** System account picker listing all Google accounts on the device. */
    fun chooseGoogleAccountIntent(): Intent =
        AccountManager.newChooseAccountIntent(
            null,
            null,
            arrayOf(GOOGLE_ACCOUNT_TYPE),
            null,
            null,
            null,
            null,
        )

    /**
     * Exchanges the chosen device [email] for a one-time Google `MergeSession`
     * URL that signs the WebView straight into `music.youtube.com`.
     */
    suspend fun obtainYouTubeWebLoginUrl(context: Context, email: String): Outcome =
        withContext(Dispatchers.IO) {
            val account = Account(email, GOOGLE_ACCOUNT_TYPE)
            try {
                val url = GoogleAuthUtil.getToken(context.applicationContext, account, WEBLOGIN_YOUTUBE_SCOPE)
                if (url.startsWith("https://")) {
                    Outcome.LoginUrl(url)
                } else {
                    Log.w(TAG, "unexpected weblogin token format; falling back to web login")
                    Outcome.FallbackToWebLogin
                }
            } catch (recoverable: UserRecoverableAuthException) {
                val intent = recoverable.intent
                if (intent != null) Outcome.NeedsConsent(intent) else Outcome.FallbackToWebLogin
            } catch (t: Throwable) {
                Log.w(TAG, "device Google auth unavailable, falling back to web login: ${t.message}")
                Outcome.FallbackToWebLogin
            }
        }
}
