package com.example.firebase

import android.util.Log

/**
 * Release no-op stub for [DebugAppCheckProviderBridge].
 *
 * `firebase-appcheck-debug` is declared as `debugImplementation` and is not packaged
 * in release builds, so release binaries cannot instantiate or install the debug provider.
 */
internal object DebugAppCheckProviderBridge {
    fun installDebugProvider(tag: String, sourceLabel: String): Boolean {
        Log.e(tag, "DebugAppCheckProviderFactory is unavailable in release builds ($sourceLabel).")
        return false
    }
}
