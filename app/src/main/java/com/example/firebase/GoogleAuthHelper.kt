package com.example.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun getGoogleWebClientId(context: Context): String? {
    val resourceId = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName
    )
    if (resourceId == 0) return null
    return context.getString(resourceId).takeIf { it.isNotBlank() }
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
): Job? {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return null
    }
    val activity = context.findActivity()
    if (activity == null) {
        onUnauthenticated()
        return null
    }
    val clientId = getGoogleWebClientId(context) ?: run {
        onUnauthenticated()
        return null
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    return scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: NoCredentialException) {
            // No previously authorized Google account available for silent sign-in
            onUnauthenticated()
        } catch (_: GetCredentialCancellationException) {
            onUnauthenticated()
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: (String?) -> Unit = {}
) {
    val clientId = getGoogleWebClientId(context) ?: run {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onAuthError("Unable to resolve host activity for Google Sign-In")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled(e.message)
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google credentials available on device: ${e.message}", e)
            onAuthError("No Google account found on this device. Please add a Google account in device Settings and try again.")
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.e("Auth", "Credential provider misconfigured: ${e.message}", e)
            onAuthError("Google Play services sign-in provider is unavailable. Please update Google Play services on your phone.")
        } catch (e: GetCredentialUnsupportedException) {
            Log.e("Auth", "Credential Manager unsupported: ${e.message}", e)
            onAuthError("Google Sign-In is not supported on this device configuration (${e.message ?: "unsupported"}). Please update Google Play services.")
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

fun signOutGoogle(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onBeforeSignOut: () -> Unit = {},
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            onBeforeSignOut()
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

private fun mapEmailAuthError(error: Exception): String {
    val authEx = error as? com.google.firebase.auth.FirebaseAuthException
    return when (authEx?.errorCode) {
        "ERROR_INVALID_EMAIL" -> "Please enter a valid email address."
        "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL", "ERROR_USER_NOT_FOUND" ->
            "Invalid email or password. Please check your credentials and try again."
        "ERROR_EMAIL_ALREADY_IN_USE" ->
            "An account with this email already exists. Try signing in instead."
        "ERROR_WEAK_PASSWORD" ->
            "Password must be at least 6 characters long."
        "ERROR_TOO_MANY_REQUESTS" ->
            "Too many attempts. Please wait a moment and try again."
        "ERROR_OPERATION_NOT_ALLOWED" ->
            "Email/Password sign-in is not enabled yet in Firebase Console. Please enable Email/Password under Authentication -> Sign-in method or sign in with Google."
        "ERROR_USER_DISABLED" ->
            "This account has been disabled."
        else -> {
            val msg = error.localizedMessage ?: "Authentication failed"
            if (msg.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ||
                msg.contains("OPERATION_NOT_ALLOWED", ignoreCase = true)
            ) {
                "Email/Password sign-in is not enabled yet in Firebase Console. Please enable Email/Password under Authentication -> Sign-in method or sign in with Google."
            } else {
                msg
            }
        }
    }
}

fun signInWithEmailPassword(
    email: String,
    password: String,
    scope: CoroutineScope,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    val cleanEmail = email.trim()
    if (cleanEmail.isEmpty() || !cleanEmail.contains("@")) {
        onError("Please enter a valid email address.")
        return
    }
    if (password.length < 6) {
        onError("Password must be at least 6 characters long.")
        return
    }
    scope.launch {
        try {
            Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
            onSuccess()
        } catch (e: Exception) {
            Log.w("Auth", "Email sign-in failed: ${e.message}")
            onError(mapEmailAuthError(e))
        }
    }
}

fun signUpWithEmailPassword(
    displayName: String,
    email: String,
    password: String,
    scope: CoroutineScope,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    val cleanName = displayName.trim().take(80)
    val cleanEmail = email.trim()
    if (cleanName.isEmpty()) {
        onError("Please enter your name.")
        return
    }
    if (cleanEmail.isEmpty() || !cleanEmail.contains("@")) {
        onError("Please enter a valid email address.")
        return
    }
    if (password.length < 6) {
        onError("Password must be at least 6 characters long.")
        return
    }
    scope.launch {
        try {
            val result = Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val user = result.user
            if (user != null) {
                try {
                    val profileUpdates = com.google.firebase.auth.userProfileChangeRequest {
                        this.displayName = cleanName
                    }
                    user.updateProfile(profileUpdates).await()
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to set displayName on new user: ${e.message}")
                }
                try {
                    user.sendEmailVerification().await()
                } catch (e: Exception) {
                    Log.w("Auth", "Non-fatal sendEmailVerification failure: ${e.message}")
                }
            }
            onSuccess()
        } catch (e: Exception) {
            Log.w("Auth", "Email sign-up failed: ${e.message}")
            onError(mapEmailAuthError(e))
        }
    }
}

fun sendPasswordReset(
    email: String,
    scope: CoroutineScope,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    val cleanEmail = email.trim()
    if (cleanEmail.isEmpty() || !cleanEmail.contains("@")) {
        onError("Please enter your email address first.")
        return
    }
    scope.launch {
        try {
            Firebase.auth.sendPasswordResetEmail(cleanEmail).await()
            onSuccess()
        } catch (e: Exception) {
            Log.w("Auth", "Password reset failed: ${e.message}")
            onError(mapEmailAuthError(e))
        }
    }
}

