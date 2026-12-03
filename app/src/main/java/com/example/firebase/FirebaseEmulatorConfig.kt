package com.example.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Strictly BuildConfig.DEBUG-gated Firebase Auth (9099) & Firestore (8085) Emulator wiring
 * for automated Android E2E (Maestro) and local emulator development.
 *
 * Production/release builds always resolve [isEmulatorModeActive] to false and never expose
 * or permit email/password authentication.
 */
object FirebaseEmulatorConfig {
    private const val TAG = "FirebaseEmulatorConfig"

    const val EXTRA_USE_FIREBASE_EMULATOR = "USE_FIREBASE_EMULATOR"
    const val EXTRA_FIREBASE_EMULATOR_HOST = "FIREBASE_EMULATOR_HOST"

    const val DEFAULT_ANDROID_EMULATOR_HOST = "10.0.2.2"
    const val AUTH_EMULATOR_PORT = 9099
    const val FIRESTORE_EMULATOR_PORT = 8085

    private val authEmulatorConnected = AtomicBoolean(false)
    private val firestoreEmulatorConnected = AtomicBoolean(false)

    @Volatile
    var isEmulatorModeActive: Boolean = false
        private set

    @Volatile
    var activeEmulatorHost: String = DEFAULT_ANDROID_EMULATOR_HOST
        private set

    internal fun shouldEnableEmulator(
        isDebugBuild: Boolean,
        buildFlag: Boolean,
        intentFlag: Boolean
    ): Boolean = isDebugBuild && (buildFlag || intentFlag)

    internal fun resolveHost(
        intentHost: String?,
        buildHost: String?
    ): String =
        intentHost?.trim()?.takeIf { it.isNotEmpty() }
            ?: buildHost?.trim()?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_ANDROID_EMULATOR_HOST

    fun configureFirebaseEmulators(context: Context, intent: Intent?): Boolean {
        if (!BuildConfig.DEBUG) {
            isEmulatorModeActive = false
            return false
        }

        val intentFlag = intent?.getBooleanExtra(EXTRA_USE_FIREBASE_EMULATOR, false) == true
        val enabled = shouldEnableEmulator(
            isDebugBuild = BuildConfig.DEBUG,
            buildFlag = BuildConfig.USE_FIREBASE_EMULATOR,
            intentFlag = intentFlag
        )
        if (!enabled) {
            return false
        }

        val host = resolveHost(
            intentHost = intent?.getStringExtra(EXTRA_FIREBASE_EMULATOR_HOST),
            buildHost = BuildConfig.FIREBASE_EMULATOR_HOST
        )
        activeEmulatorHost = host
        isEmulatorModeActive = true

        runCatching {
            val appContext = context.applicationContext ?: context
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            if (authEmulatorConnected.compareAndSet(false, true)) {
                Firebase.auth.useEmulator(host, AUTH_EMULATOR_PORT)
                Log.d(TAG, "Connected Firebase Auth to emulator at $host:$AUTH_EMULATOR_PORT")
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed to connect Firebase Auth emulator at $host:$AUTH_EMULATOR_PORT", err)
        }

        return true
    }

    fun applyFirestoreEmulatorIfEnabled(firestore: FirebaseFirestore): Boolean {
        if (!BuildConfig.DEBUG || !isEmulatorModeActive) return false
        if (firestoreEmulatorConnected.compareAndSet(false, true)) {
            runCatching {
                firestore.useEmulator(activeEmulatorHost, FIRESTORE_EMULATOR_PORT)
                Log.d(
                    TAG,
                    "Connected Firestore to emulator at $activeEmulatorHost:$FIRESTORE_EMULATOR_PORT"
                )
            }.onFailure { err ->
                Log.w(TAG, "Firestore emulator already connected or failed: ${err.message}")
            }
        }
        return true
    }

    fun signInWithEmulatorEmailPassword(
        email: String,
        password: String,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        scope: CoroutineScope
    ) {
        if (!BuildConfig.DEBUG || !isEmulatorModeActive) {
            onAuthError("Emulator sign-in is disabled outside debug emulator mode.")
            return
        }
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty() || password.isEmpty()) {
            onAuthError("Email and password are required for emulator sign-in.")
            return
        }
        scope.launch {
            try {
                Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
                onAuthSuccess()
            } catch (e: Exception) {
                Log.e(TAG, "Emulator email/password sign-in failed", e)
                onAuthError(e.localizedMessage ?: "Emulator sign-in failed")
            }
        }
    }

    internal fun resetForTest() {
        isEmulatorModeActive = false
        activeEmulatorHost = DEFAULT_ANDROID_EMULATOR_HOST
        authEmulatorConnected.set(false)
        firestoreEmulatorConnected.set(false)
    }
}
