package com.example.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

// App Check contract keys defined by the Firebase SDK and AI Studio runtime harness.
internal const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
internal const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
internal const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
internal const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

internal enum class AppCheckProviderMode {
    DEBUG_INTENT_TOKEN,
    DEBUG_BUILD_TOKEN,
    DEBUG_GENERATED_TOKEN,
    RELEASE_RECAPTCHA,
    RELEASE_MISSING_SITE_KEY
}

internal data class AppCheckResolution(
    val mode: AppCheckProviderMode,
    val tokenOrSiteKey: String? = null
)

internal fun resolveAppCheckMode(
    isDebugBuild: Boolean,
    intentDebugToken: String?,
    buildDebugToken: String?,
    recaptchaSiteKey: String?
): AppCheckResolution {
    if (isDebugBuild) {
        val fromIntent = intentDebugToken?.trim()?.takeIf { it.isNotEmpty() }
        if (fromIntent != null) {
            return AppCheckResolution(AppCheckProviderMode.DEBUG_INTENT_TOKEN, fromIntent)
        }
        val fromBuild = buildDebugToken?.trim()?.takeIf { it.isNotEmpty() }
        if (fromBuild != null) {
            return AppCheckResolution(AppCheckProviderMode.DEBUG_BUILD_TOKEN, fromBuild)
        }
        return AppCheckResolution(AppCheckProviderMode.DEBUG_GENERATED_TOKEN, null)
    }
    val siteKey = recaptchaSiteKey?.trim()?.takeIf { it.isNotEmpty() }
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

internal fun formatAppCheckAiError(
    rawMessage: String,
    isDebugBuild: Boolean,
    localDebugToken: String?
): String {
    if (!isAppCheckFailureMessage(rawMessage)) return rawMessage
    if (!isDebugBuild) return rawMessage
    return if (!localDebugToken.isNullOrBlank()) {
        "$rawMessage (Debug build token: $localDebugToken — register it in Firebase Console → App Check → Manage debug tokens, or set FIREBASE_APPCHECK_DEBUG_TOKEN in GitHub Secrets.)"
    } else {
        "$rawMessage (Debug build requires a registered App Check debug token in Firebase Console → App Check → Manage debug tokens, or a signed release build.)"
    }
}

internal fun lookupRecaptchaSiteKey(context: Context): String? {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (resId == 0) return null
    return runCatching { context.getString(resId) }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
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
            recaptchaSiteKey = if (!BuildConfig.DEBUG) lookupRecaptchaSiteKey(appContext) else null
        )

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

            AppCheckProviderMode.DEBUG_GENERATED_TOKEN -> {
                Log.w(TAG, "No debug token found in Intent extra or build config; using local DebugAppCheckProviderFactory secret.")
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
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
