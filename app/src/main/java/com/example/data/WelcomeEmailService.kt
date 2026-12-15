package com.example.data

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

const val ADMIN_VERIFICATION_EMAIL = "punkfranuk@gmail.com"
private const val WELCOME_EMAIL_PREFS = "pawguard_welcome_email_prefs_v1"
private const val TAG = "WelcomeEmailService"

enum class WelcomeEmailDispatchStatus {
    IDLE,
    AWAITING_EMAIL_CONFIRMATION,
    SENDING,
    SENT,
    FALLBACK
}

data class WelcomeVerificationModalState(
    val visible: Boolean = false,
    val recipientEmail: String = "",
    val requiresEmailConfirmation: Boolean = false,
    val dispatchStatus: WelcomeEmailDispatchStatus = WelcomeEmailDispatchStatus.IDLE
)

/**
 * Injectable boundary for triggering the $0 Google Apps Script verification email webhook.
 */
interface WelcomeEmailGateway {
    fun isConfigured(): Boolean
    suspend fun sendVerificationEmail(
        idToken: String,
        languageCode: String
    ): WelcomeEmailDispatchStatus
    fun hasCompletedRequest(uid: String): Boolean
    fun markRequestCompleted(uid: String)
}

/**
 * Production HTTP client calling the Google Apps Script Web App (`POST` with `text/plain` JSON body).
 * Recipient email is never passed by the client; Apps Script verifies `idToken` server-side.
 */
class HttpWelcomeEmailGateway(
    private val appContext: Context?,
    private val webhookUrl: String = BuildConfig.WELCOME_EMAIL_WEBHOOK_URL,
    private val isEmulator: Boolean = BuildConfig.USE_FIREBASE_EMULATOR,
    private val httpClient: OkHttpClient = defaultHttpClient
) : WelcomeEmailGateway {

    override fun isConfigured(): Boolean {
        val clean = webhookUrl.trim()
        return !isEmulator && clean.startsWith("https://")
    }

    override suspend fun sendVerificationEmail(
        idToken: String,
        languageCode: String
    ): WelcomeEmailDispatchStatus {
        val cleanUrl = webhookUrl.trim()
        val cleanToken = idToken.trim()
        if (!isConfigured() || cleanToken.isEmpty()) {
            return WelcomeEmailDispatchStatus.FALLBACK
        }

        val normalizedLang = if (languageCode.equals("uk", ignoreCase = true)) "uk" else "en"
        val jsonPayload = JSONObject()
            .put("idToken", cleanToken)
            .put("language", normalizedLang)
            .toString()

        return withContext(Dispatchers.IO) {
            try {
                val requestBody = jsonPayload.toRequestBody(TEXT_PLAIN_UTF8)
                val request = Request.Builder()
                    .url(cleanUrl)
                    .post(requestBody)
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        runCatching {
                            Log.w(TAG, "Verification webhook returned HTTP ${response.code}")
                        }
                        return@withContext WelcomeEmailDispatchStatus.FALLBACK
                    }
                    val bodyText = response.body?.string().orEmpty().trim()
                    parseWebhookResponseStatus(bodyText)
                }
            } catch (err: Exception) {
                runCatching {
                    Log.w(TAG, "Verification webhook request failed: ${err.javaClass.simpleName}")
                }
                WelcomeEmailDispatchStatus.FALLBACK
            }
        }
    }

    override fun hasCompletedRequest(uid: String): Boolean {
        val ctx = appContext ?: return false
        if (uid.isBlank()) return false
        return runCatching {
            ctx.getSharedPreferences(WELCOME_EMAIL_PREFS, Context.MODE_PRIVATE)
                .getBoolean(prefKey(uid), false)
        }.getOrDefault(false)
    }

    override fun markRequestCompleted(uid: String) {
        val ctx = appContext ?: return
        if (uid.isBlank()) return
        runCatching {
            ctx.getSharedPreferences(WELCOME_EMAIL_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(prefKey(uid), true)
                .apply()
        }
    }

    companion object {
        private val TEXT_PLAIN_UTF8 = "text/plain; charset=utf-8".toMediaType()

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }

        private fun prefKey(uid: String): String = "sent_$uid"

        internal fun parseWebhookResponseStatus(rawBody: String): WelcomeEmailDispatchStatus {
            if (rawBody.isBlank()) return WelcomeEmailDispatchStatus.FALLBACK
            return try {
                val json = JSONObject(rawBody)
                when (json.optString("status", "")) {
                    "sent", "already_sent", "not_pending" -> WelcomeEmailDispatchStatus.SENT
                    "awaiting_email_verification" ->
                        WelcomeEmailDispatchStatus.AWAITING_EMAIL_CONFIRMATION
                    else -> WelcomeEmailDispatchStatus.FALLBACK
                }
            } catch (_: Exception) {
                WelcomeEmailDispatchStatus.FALLBACK
            }
        }
    }
}
