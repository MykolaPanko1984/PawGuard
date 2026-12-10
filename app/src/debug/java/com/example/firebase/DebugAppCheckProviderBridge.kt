package com.example.firebase

import android.util.Log
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug-only bridge to Firebase's [DebugAppCheckProviderFactory].
 *
 * Isolating this reference in the `debug` source set allows `firebase-appcheck-debug`
 * to stay scoped to `debugImplementation` so the debug provider SDK is completely
 * excluded from release APKs and AABs.
 */
internal object DebugAppCheckProviderBridge {
    fun installDebugProvider(tag: String, sourceLabel: String): Boolean {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        Log.d(tag, "DebugAppCheckProviderFactory installed ($sourceLabel).")
        return true
    }
}
