package com.example.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

private const val TAG = "AppCheckInit"

// App Check contract keys defined by the Firebase SDK and AI Studio runtime harness.
internal const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
internal const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
internal const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
internal const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

internal enum class AppCheckProviderMode(val usesDebugProvider: Boolean) {
    DEBUG_INTENT_TOKEN(usesDebugProvider = true),
    DEBUG_BUILD_TOKEN(usesDebugProvider = true),
    DEBUG_RECAPTCHA_FALLBACK(usesDebugProvider = false),
    DEBUG_GENERATED_TOKEN(usesDebugProvider = true),
    RELEASE_RECAPTCHA(usesDebugProvider = false),
    RELEASE_MISSING_SITE_KEY(usesDebugProvider = false)
}

internal data class AppCheckResolution(
    val mode: AppCheckProviderMode,
    val tokenOrSiteKey: String? = null
)

internal sealed interface AppCheckTokenProbeResult {
    data class Success(val tokenLength: Int) : AppCheckTokenProbeResult
    data class Failure(val reason: String) : AppCheckTokenProbeResult
}

@Volatile
internal var activeAppCheckMode: AppCheckProviderMode? = null
    private set

@Volatile
internal var lastAppCheckInitError: String? = null
    private set

@Volatile
internal var firstAppCheckTokenError: String? = null
    private set

@Volatile
internal var lastAppCheckTokenError: String? = null
    private set

@Volatile
private var lastAppliedResolution: AppCheckResolution? = null

internal fun resetAppCheckStateForTest() {
    activeAppCheckMode = null
    lastAppCheckInitError = null
    firstAppCheckTokenError = null
    lastAppCheckTokenError = null
    lastAppliedResolution = null
}

internal fun resolveAppCheckMode(
    isDebugBuild: Boolean,
    intentDebugToken: String?,
    buildDebugToken: String?,
    recaptchaSiteKey: String?
): AppCheckResolution {
    val siteKey = recaptchaSiteKey?.trim()?.takeIf { it.isNotEmpty() }
    if (isDebugBuild) {
        val fromIntent = intentDebugToken?.trim()?.takeIf { it.isNotEmpty() }
        if (fromIntent != null) {
            return AppCheckResolution(AppCheckProviderMode.DEBUG_INTENT_TOKEN, fromIntent)
        }
        val fromBuild = buildDebugToken?.trim()?.takeIf { it.isNotEmpty() }
        if (fromBuild != null) {
            return AppCheckResolution(AppCheckProviderMode.DEBUG_BUILD_TOKEN, fromBuild)
        }
        // Sideloaded debug APKs installed on physical phones (without AI Studio Intent or CI
        // debug tokens) should attest with the provisioned Android reCAPTCHA Enterprise key so
        // every user works automatically without registering per-device debug UUIDs.
        if (siteKey != null) {
            return AppCheckResolution(AppCheckProviderMode.DEBUG_RECAPTCHA_FALLBACK, siteKey)
        }
        return AppCheckResolution(AppCheckProviderMode.DEBUG_GENERATED_TOKEN, null)
    }
    return if (siteKey != null) {
        AppCheckResolution(AppCheckProviderMode.RELEASE_RECAPTCHA, siteKey)
    } else {
        AppCheckResolution(AppCheckProviderMode.RELEASE_MISSING_SITE_KEY, null)
    }
}

internal fun persistAppCheckDebugSecretSync(
    context: Context,
    persistenceKey: String,
    debugToken: String
): Boolean {
    val prefs = context.getSharedPreferences(
        "$DEBUG_STORE_PREFIX$persistenceKey",
        Context.MODE_PRIVATE
    )
    if (prefs.getString(DEBUG_SECRET_KEY, null) == debugToken) {
        return true
    }
    // CRITICAL: MUST use commit() instead of apply() so the secret is persisted synchronously
    // before DebugAppCheckProviderFactory initializes and reads it.
    return prefs.edit()
        .putString(DEBUG_SECRET_KEY, debugToken)
        .commit()
}

internal fun readStoredAppCheckDebugSecret(
    context: Context,
    persistenceKey: String
): String? {
    val prefs = context.getSharedPreferences(
        "$DEBUG_STORE_PREFIX$persistenceKey",
        Context.MODE_PRIVATE
    )
    return prefs.getString(DEBUG_SECRET_KEY, null)?.trim()?.takeIf { it.isNotEmpty() }
}

fun readLocalAppCheckDebugSecret(): String? = runCatching {
    val app = FirebaseApp.getInstance()
    readStoredAppCheckDebugSecret(app.applicationContext, app.persistenceKey)
}.getOrNull()

internal fun isAppCheckFailureMessage(message: String?): Boolean {
    if (message.isNullOrBlank()) return false
    val lower = message.lowercase()
    return lower.contains("app check") ||
        lower.contains("appcheck") ||
        lower.contains("attestation")
}

internal fun formatAppCheckException(error: Throwable): String {
    val parts = mutableListOf<String>()
    var current: Throwable? = error
    var depth = 0
    while (current != null && depth < 4) {
        val label = current.javaClass.simpleName.ifBlank { "Exception" }
        val msg = current.localizedMessage?.trim()?.takeIf { it.isNotEmpty() }
        val entry = if (msg != null) "$label: $msg" else label
        if (parts.none { it.contains(entry) }) {
            parts.add(entry)
        }
        current = current.cause
        depth++
    }
    return parts.joinToString(" <- ").take(320)
}

internal fun isAppCheckBackoffError(message: String?): Boolean {
    if (message.isNullOrBlank()) return false
    return message.contains("too many attempts", ignoreCase = true)
}

internal fun recordAppCheckTokenError(reason: String) {
    val cleaned = reason.trim()
    if (cleaned.isEmpty()) return
    lastAppCheckTokenError = cleaned
    val existingFirst = firstAppCheckTokenError
    if (existingFirst == null || (isAppCheckBackoffError(existingFirst) && !isAppCheckBackoffError(cleaned))) {
        firstAppCheckTokenError = cleaned
    }
}

internal fun clearAppCheckTokenErrors() {
    firstAppCheckTokenError = null
    lastAppCheckTokenError = null
}

internal fun effectiveAppCheckTokenError(
    latestError: String? = lastAppCheckTokenError,
    firstError: String? = firstAppCheckTokenError
): String? {
    val latest = latestError?.trim()?.takeIf { it.isNotEmpty() }
    val first = firstError?.trim()?.takeIf { it.isNotEmpty() }
    if (latest == null) return first
    if (isAppCheckBackoffError(latest) && first != null && !isAppCheckBackoffError(first)) {
        return "$first (then: $latest)"
    }
    return latest
}

private suspend fun fetchAppCheckTokenOnce(
    forceRefresh: Boolean,
    timeoutMs: Long
): AppCheckTokenProbeResult {
    return try {
        val result = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<AppCheckTokenProbeResult> { cont ->
                FirebaseAppCheck.getInstance()
                    .getAppCheckToken(forceRefresh)
                    .addOnSuccessListener { token ->
                        clearAppCheckTokenErrors()
                        if (cont.isActive) {
                            cont.resume(AppCheckTokenProbeResult.Success(token.token.length))
                        }
                    }
                    .addOnFailureListener { ex ->
                        val reason = formatAppCheckException(ex)
                        recordAppCheckTokenError(reason)
                        Log.e(TAG, "App Check token fetch (forceRefresh=$forceRefresh) failed: $reason", ex)
                        if (cont.isActive) {
                            cont.resume(
                                AppCheckTokenProbeResult.Failure(
                                    effectiveAppCheckTokenError(reason) ?: reason
                                )
                            )
                        }
                    }
            }
        }
        result ?: run {
            val timeoutReason = "App Check token refresh timed out after ${timeoutMs}ms"
            recordAppCheckTokenError(timeoutReason)
            AppCheckTokenProbeResult.Failure(effectiveAppCheckTokenError(timeoutReason) ?: timeoutReason)
        }
    } catch (e: Exception) {
        val reason = formatAppCheckException(e)
        recordAppCheckTokenError(reason)
        Log.e(TAG, "App Check token probe threw exception: $reason", e)
        AppCheckTokenProbeResult.Failure(effectiveAppCheckTokenError(reason) ?: reason)
    }
}

internal suspend fun refreshAppCheckTokenForDiagnostics(
    timeoutMs: Long = 8_000L
): AppCheckTokenProbeResult {
    // Avoid hammering getAppCheckToken(true) while Firebase SDK's RetryManager is in backoff,
    // which would extend the lockout and mask the original attestation error.
    if (isAppCheckBackoffError(lastAppCheckTokenError)) {
        val preserved = effectiveAppCheckTokenError() ?: lastAppCheckTokenError!!
        return AppCheckTokenProbeResult.Failure(preserved)
    }

    // Check cached/non-forced token first so we don't burn an extra exchange attempt when
    // attestation itself is failing. Only force-refresh if a cached token existed (meaning
    // the backend rejected a stale token rather than attestation failing locally).
    return when (val cachedProbe = fetchAppCheckTokenOnce(forceRefresh = false, timeoutMs = timeoutMs)) {
        is AppCheckTokenProbeResult.Failure -> cachedProbe
        is AppCheckTokenProbeResult.Success -> fetchAppCheckTokenOnce(forceRefresh = true, timeoutMs = timeoutMs)
    }
}

internal fun formatAppCheckAiError(
    rawMessage: String,
    isDebugBuild: Boolean,
    localDebugToken: String?,
    activeMode: AppCheckProviderMode? = activeAppCheckMode,
    initError: String? = lastAppCheckInitError,
    tokenError: String? = lastAppCheckTokenError,
    firstTokenError: String? = firstAppCheckTokenError,
    versionName: String = BuildConfig.VERSION_NAME
): String {
    if (!isAppCheckFailureMessage(rawMessage)) return rawMessage
    if (!isDebugBuild) return rawMessage
    if (!initError.isNullOrBlank()) {
        return "$rawMessage [v$versionName | AppCheck init failed: $initError]"
    }
    val resolvedCause = effectiveAppCheckTokenError(tokenError, firstTokenError)
    val causeSuffix = resolvedCause?.let { " | cause=$it" } ?: ""
    if (activeMode != null && !activeMode.usesDebugProvider) {
        val base = "$rawMessage [v$versionName | provider=${activeMode.name}$causeSuffix]"
        return if (activeMode == AppCheckProviderMode.DEBUG_RECAPTCHA_FALLBACK) {
            "$base (Set FIREBASE_APPCHECK_DEBUG_TOKEN in GitHub Secrets with a token registered in Firebase Console → App Check → Manage debug tokens for sideloaded debug APKs, or use a signed Release APK.)"
        } else {
            base
        }
    }
    val modeTag = activeMode?.name ?: "UNINITIALIZED"
    return if (!localDebugToken.isNullOrBlank()) {
        "$rawMessage [v$versionName | provider=$modeTag$causeSuffix] (Debug build token: $localDebugToken — register it in Firebase Console → App Check → Manage debug tokens.)"
    } else {
        "$rawMessage [v$versionName | provider=$modeTag$causeSuffix] (Debug build requires a registered App Check debug token or reCAPTCHA Enterprise attestation.)"
    }
}

internal fun lookupRecaptchaSiteKey(context: Context): String? {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (resId != 0) {
        val resolved = runCatching { context.getString(resId) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (resolved != null) return resolved
    }
    return runCatching { context.getString(com.example.R.string.recaptcha_site_key) }
        .getOrNull()
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val appContext = context.applicationContext ?: context
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }

        val resolution = resolveAppCheckMode(
            isDebugBuild = BuildConfig.DEBUG,
            intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA),
            buildDebugToken = BuildConfig.APPCHECK_DEBUG_TOKEN,
            recaptchaSiteKey = lookupRecaptchaSiteKey(appContext)
        )

        if (lastAppliedResolution == resolution) {
            Log.d(TAG, "App Check already configured with ${resolution.mode}; skipping duplicate install.")
            return
        }

        when (resolution.mode) {
            AppCheckProviderMode.DEBUG_INTENT_TOKEN -> {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                persistAppCheckDebugSecretSync(appContext, persistenceKey, resolution.tokenOrSiteKey!!)
                Log.d(TAG, "App Check debug secret configured from launch Intent.")
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed (intent token).")
            }

            AppCheckProviderMode.DEBUG_BUILD_TOKEN -> {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                persistAppCheckDebugSecretSync(appContext, persistenceKey, resolution.tokenOrSiteKey!!)
                Log.d(TAG, "App Check debug secret configured from build environment.")
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed (build token).")
            }

            AppCheckProviderMode.DEBUG_RECAPTCHA_FALLBACK -> {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(resolution.tokenOrSiteKey!!)
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed for sideloaded debug build (no debug token provided).")
            }

            AppCheckProviderMode.DEBUG_GENERATED_TOKEN -> {
                Log.w(TAG, "No debug token or recaptcha_site_key found; using local DebugAppCheckProviderFactory secret.")
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed (device-generated token).")
            }

            AppCheckProviderMode.RELEASE_RECAPTCHA -> {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(resolution.tokenOrSiteKey!!)
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            }

            AppCheckProviderMode.RELEASE_MISSING_SITE_KEY -> {
                Log.e(TAG, "recaptcha_site_key string resource not found or blank in package.")
            }
        }
        activeAppCheckMode = resolution.mode
        lastAppCheckInitError = null
        lastAppliedResolution = resolution
    } catch (e: Exception) {
        lastAppCheckInitError = "${e.javaClass.simpleName}: ${e.message ?: "unknown error"}"
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
