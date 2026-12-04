package com.example

import android.content.Context
import android.content.Intent
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import com.example.data.VoiceDictationAction
import com.example.data.VoiceDictationErrorType
import com.example.data.VoiceDictationReducer
import com.example.data.VoiceDictationState
import com.example.firebase.AppCheckProviderMode
import com.example.firebase.activeAppCheckMode
import com.example.firebase.clearAppCheckTokenErrors
import com.example.firebase.configureAppCheck
import com.example.firebase.effectiveAppCheckTokenError
import com.example.firebase.firstAppCheckTokenError
import com.example.firebase.formatAppCheckAiError
import com.example.firebase.formatAppCheckException
import com.example.firebase.isAppCheckBackoffError
import com.example.firebase.isAppCheckFailureMessage
import com.example.firebase.lastAppCheckInitError
import com.example.firebase.lastAppCheckTokenError
import com.example.firebase.lookupRecaptchaSiteKey
import com.example.firebase.persistAppCheckDebugSecretSync
import com.example.firebase.readStoredAppCheckDebugSecret
import com.example.firebase.recordAppCheckTokenError
import com.example.firebase.resetAppCheckStateForTest
import com.example.firebase.resolveAppCheckMode
import com.example.localization.EnStrings
import com.example.localization.UkStrings
import com.example.ui.components.mapDictationErrorMessage
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceDictationAndAppCheckTest {

    // -------------------------------------------------------------------------
    // Issue 1: Continuous voice dictation (no 3-5 second cutoff after 1st phrase)
    // -------------------------------------------------------------------------

    @Test
    fun voiceDictation_continuesListeningAcrossMultipleUtterancesUntilManualStop() {
        var state = VoiceDictationState()

        state = VoiceDictationReducer.onStartRequested(state, speechAvailable = true)
        assertTrue(state.keepListening)
        assertTrue(state.isListening)
        assertEquals(VoiceDictationAction.START_RECOGNIZER, state.lastAction)

        // First 3-5s phrase spoken in Ukrainian
        state = VoiceDictationReducer.onReadyForSpeech(state)
        state = VoiceDictationReducer.onPartialResults(state, "собака Рея")
        assertEquals("собака Рея", state.combinedTranscript)

        // onEndOfSpeech fires on brief breath pause: must NOT drop listening state
        state = VoiceDictationReducer.onEndOfSpeech(state)
        assertTrue("onEndOfSpeech must keep listening active during continuous dictation", state.isListening)
        assertTrue(state.keepListening)

        // First final result arrives -> appends and schedules immediate restart
        state = VoiceDictationReducer.onResults(state, "собака Рея три роки")
        assertTrue(state.keepListening)
        assertTrue(state.isListening)
        assertEquals("собака Рея три роки", state.transcript)
        assertEquals("", state.partialSpeech)
        assertEquals(VoiceDictationAction.SCHEDULE_RESTART, state.lastAction)
        assertEquals(VoiceDictationReducer.SEGMENT_RESTART_DELAY_MS, state.restartDelayMs)
        assertEquals(VoiceDictationErrorType.NONE, state.errorType)

        // Second phrase arrives after automatic session restart
        state = VoiceDictationReducer.onResults(state, "самка хвора задня лапа")
        assertTrue(state.keepListening)
        assertTrue(state.isListening)
        assertEquals("собака Рея три роки самка хвора задня лапа", state.transcript)
        assertEquals(VoiceDictationAction.SCHEDULE_RESTART, state.lastAction)

        // Third phrase arrives while user keeps talking
        state = VoiceDictationReducer.onResults(state, "потребує термінової допомоги")
        assertEquals(
            "собака Рея три роки самка хвора задня лапа потребує термінової допомоги",
            state.transcript
        )
        assertEquals(VoiceDictationAction.SCHEDULE_RESTART, state.lastAction)

        // User explicitly taps Stop
        state = VoiceDictationReducer.onStopRequested(state)
        assertFalse(state.keepListening)
        assertFalse(state.isListening)
        assertEquals(VoiceDictationAction.STOP_RECOGNIZER, state.lastAction)
        assertEquals(VoiceDictationErrorType.NONE, state.errorType)
    }

    @Test
    fun voiceDictation_recoversSilentlyFromSpeechTimeoutsAndPausesGracefullyAfterLimit() {
        var state = VoiceDictationReducer.onStartRequested(VoiceDictationState(), speechAvailable = true)
        state = VoiceDictationReducer.onResults(state, "5 year old male dog")

        // Repeated brief pauses / speech timeouts must auto-restart silently without any error
        for (i in 1..VoiceDictationReducer.MAX_CONSECUTIVE_SILENT_RETRIES) {
            state = VoiceDictationReducer.onError(
                state = state,
                errorCode = if (i % 2 == 0) SpeechRecognizer.ERROR_NO_MATCH else SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                speechAvailable = true
            )
            assertTrue("Should keep listening on silent retry #$i", state.keepListening)
            assertTrue(state.isListening)
            assertEquals(VoiceDictationErrorType.NONE, state.errorType)
            assertEquals(VoiceDictationAction.SCHEDULE_RESTART, state.lastAction)
            assertEquals(i, state.consecutiveSilentRetries)
        }

        // One more timeout beyond the cap stops cleanly WITHOUT showing an error because transcript exists
        state = VoiceDictationReducer.onError(
            state = state,
            errorCode = SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            speechAvailable = true
        )
        assertFalse(state.keepListening)
        assertFalse(state.isListening)
        assertEquals(VoiceDictationErrorType.NONE, state.errorType)
        assertEquals("5 year old male dog", state.transcript)
    }

    @Test
    fun voiceDictation_showsNoSpeechDetectedOnlyWhenEmptyAfterSilentCap() {
        var state = VoiceDictationReducer.onStartRequested(VoiceDictationState(), speechAvailable = true)
        repeat(VoiceDictationReducer.MAX_CONSECUTIVE_SILENT_RETRIES + 1) {
            state = VoiceDictationReducer.onError(
                state = state,
                errorCode = SpeechRecognizer.ERROR_NO_MATCH,
                speechAvailable = true
            )
        }
        assertFalse(state.keepListening)
        assertEquals(VoiceDictationErrorType.NO_SPEECH_DETECTED, state.errorType)
        assertNotEquals(VoiceDictationErrorType.NOT_AVAILABLE, state.errorType)
    }

    // -------------------------------------------------------------------------
    // Issue 2: False "Speech recognition unavailable" error after speech / Stop
    // -------------------------------------------------------------------------

    @Test
    fun voiceDictation_ignoresTeardownClientErrorsAfterUserStops() {
        var state = VoiceDictationReducer.onStartRequested(VoiceDictationState(), speechAvailable = true)
        state = VoiceDictationReducer.onResults(state, "собака Рея три роки самка хвора задня лапа")
        state = VoiceDictationReducer.onStopRequested(state)

        // Android / Samsung often emits ERROR_CLIENT or ERROR_NO_MATCH right after stopListening/cancel
        val afterClientErr = VoiceDictationReducer.onError(
            state = state,
            errorCode = SpeechRecognizer.ERROR_CLIENT,
            speechAvailable = true
        )
        assertEquals(VoiceDictationErrorType.NONE, afterClientErr.errorType)
        assertEquals("собака Рея три роки самка хвора задня лапа", afterClientErr.transcript)
        assertEquals(VoiceDictationAction.NONE, afterClientErr.lastAction)

        val afterNoMatch = VoiceDictationReducer.onError(
            state = afterClientErr,
            errorCode = SpeechRecognizer.ERROR_NO_MATCH,
            speechAvailable = true
        )
        assertEquals(VoiceDictationErrorType.NONE, afterNoMatch.errorType)
    }

    @Test
    fun voiceDictation_retriesTransientClientAndBusyErrorsAndNeverFalselyClaimsUnavailable() {
        // Transient ERROR_CLIENT during session handover retries first, then pauses as SERVICE_BUSY
        var clientState = VoiceDictationReducer.onStartRequested(VoiceDictationState(), speechAvailable = true)
        repeat(VoiceDictationReducer.MAX_CLIENT_HANDOVER_RETRIES) {
            clientState = VoiceDictationReducer.onError(
                state = clientState,
                errorCode = SpeechRecognizer.ERROR_CLIENT,
                speechAvailable = true
            )
            assertTrue(clientState.keepListening)
            assertEquals(VoiceDictationAction.CANCEL_AND_SCHEDULE_RESTART, clientState.lastAction)
            assertEquals(VoiceDictationErrorType.NONE, clientState.errorType)
        }
        clientState = VoiceDictationReducer.onError(
            state = clientState,
            errorCode = SpeechRecognizer.ERROR_CLIENT,
            speechAvailable = true
        )
        assertFalse(clientState.keepListening)
        assertEquals(VoiceDictationErrorType.SERVICE_BUSY, clientState.errorType)
        assertNotEquals(VoiceDictationErrorType.NOT_AVAILABLE, clientState.errorType)

        // ERROR_RECOGNIZER_BUSY retries with cancel + restart, then pauses cleanly as SERVICE_BUSY
        var busyState = VoiceDictationReducer.onStartRequested(VoiceDictationState(), speechAvailable = true)
        repeat(VoiceDictationReducer.MAX_BUSY_RETRIES) {
            busyState = VoiceDictationReducer.onError(
                state = busyState,
                errorCode = SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                speechAvailable = true
            )
            assertTrue(busyState.keepListening)
            assertEquals(VoiceDictationAction.CANCEL_AND_SCHEDULE_RESTART, busyState.lastAction)
        }
        busyState = VoiceDictationReducer.onError(
            state = busyState,
            errorCode = SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            speechAvailable = true
        )
        assertFalse(busyState.keepListening)
        assertEquals(VoiceDictationErrorType.SERVICE_BUSY, busyState.errorType)
    }

    @Test
    fun voiceDictation_mapsSpecificFatalErrorsAccuratelyInEnglishAndUkrainian() {
        val active = VoiceDictationReducer.onStartRequested(VoiceDictationState(), speechAvailable = true)

        val permErr = VoiceDictationReducer.onError(active, SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, true)
        assertEquals(VoiceDictationErrorType.PERMISSION_DENIED, permErr.errorType)
        assertEquals(EnStrings.voicePermissionDenied, mapDictationErrorMessage(permErr.errorType, EnStrings))
        assertEquals(UkStrings.voicePermissionDenied, mapDictationErrorMessage(permErr.errorType, UkStrings))

        val netErr = VoiceDictationReducer.onError(active, SpeechRecognizer.ERROR_NETWORK, true)
        assertEquals(VoiceDictationErrorType.NETWORK_ERROR, netErr.errorType)
        assertEquals(EnStrings.voiceNetworkError, mapDictationErrorMessage(netErr.errorType, EnStrings))
        assertEquals(UkStrings.voiceNetworkError, mapDictationErrorMessage(netErr.errorType, UkStrings))

        val audioErr = VoiceDictationReducer.onError(active, SpeechRecognizer.ERROR_AUDIO, true)
        assertEquals(VoiceDictationErrorType.AUDIO_ERROR, audioErr.errorType)
        assertEquals(EnStrings.voiceAudioError, mapDictationErrorMessage(audioErr.errorType, EnStrings))
        assertEquals(UkStrings.voiceAudioError, mapDictationErrorMessage(audioErr.errorType, UkStrings))

        val unknownAvailable = VoiceDictationReducer.onError(active, 999, speechAvailable = true)
        assertEquals(VoiceDictationErrorType.SERVICE_BUSY, unknownAvailable.errorType)

        val unavailableStart = VoiceDictationReducer.onStartRequested(VoiceDictationState(), speechAvailable = false)
        assertEquals(VoiceDictationErrorType.NOT_AVAILABLE, unavailableStart.errorType)
        assertEquals(UkStrings.voiceNotAvailable, mapDictationErrorMessage(unavailableStart.errorType, UkStrings))
        assertNull(mapDictationErrorMessage(VoiceDictationErrorType.NONE, EnStrings))
    }

    @Test
    fun voiceDictation_commitsPartialSpeechOnStopWithoutDuplicatingDelayedFinalResults() {
        var state = VoiceDictationReducer.onStartRequested(VoiceDictationState(), speechAvailable = true)
        state = VoiceDictationReducer.onResults(state, "5 years dog male")
        state = VoiceDictationReducer.onPartialResults(state, "bleeding laceration")

        // User stops mid-utterance -> partial speech must be committed, never lost
        state = VoiceDictationReducer.onStopRequested(state)
        assertEquals("5 years dog male bleeding laceration", state.transcript)
        assertEquals("", state.partialSpeech)

        // Delayed onResults with the same trailing words must NOT duplicate them
        state = VoiceDictationReducer.onResults(state, "bleeding laceration")
        assertEquals("5 years dog male bleeding laceration", state.transcript)
    }

    // -------------------------------------------------------------------------
    // Issue 3: Firebase App Check provider selection, persistence & diagnostics
    // -------------------------------------------------------------------------

    @Test
    fun appCheck_resolvesCorrectProviderAcrossDebugAndReleaseVariants() {
        // 1. Debug build with AI Studio launch intent extra takes highest priority
        val debugIntent = resolveAppCheckMode(
            isDebugBuild = true,
            intentDebugToken = "11111111-2222-3333-4444-555555555555",
            buildDebugToken = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
            recaptchaSiteKey = "6LdSiteKey"
        )
        assertEquals(AppCheckProviderMode.DEBUG_INTENT_TOKEN, debugIntent.mode)
        assertEquals("11111111-2222-3333-4444-555555555555", debugIntent.tokenOrSiteKey)
        assertTrue(debugIntent.mode.usesDebugProvider)

        // 2. Debug build from CI/GitHub secret uses build token when intent extra is absent
        val debugBuild = resolveAppCheckMode(
            isDebugBuild = true,
            intentDebugToken = null,
            buildDebugToken = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
            recaptchaSiteKey = "6LdSiteKey"
        )
        assertEquals(AppCheckProviderMode.DEBUG_BUILD_TOKEN, debugBuild.mode)
        assertEquals("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", debugBuild.tokenOrSiteKey)
        assertTrue(debugBuild.mode.usesDebugProvider)

        // 3. Sideloaded debug build on a physical phone without debug tokens uses provisioned reCAPTCHA
        val debugRecaptchaFallback = resolveAppCheckMode(
            isDebugBuild = true,
            intentDebugToken = "",
            buildDebugToken = "   ",
            recaptchaSiteKey = "6LdF8DkuAAAAAMAAgXxpzLxHdCzq5YQkQSNsqjnA"
        )
        assertEquals(AppCheckProviderMode.DEBUG_RECAPTCHA_FALLBACK, debugRecaptchaFallback.mode)
        assertEquals("6LdF8DkuAAAAAMAAgXxpzLxHdCzq5YQkQSNsqjnA", debugRecaptchaFallback.tokenOrSiteKey)
        assertFalse(debugRecaptchaFallback.mode.usesDebugProvider)

        // 4. Debug build without debug tokens AND without reCAPTCHA key falls back to local debug UUID
        val debugLocal = resolveAppCheckMode(
            isDebugBuild = true,
            intentDebugToken = "",
            buildDebugToken = "   ",
            recaptchaSiteKey = "  "
        )
        assertEquals(AppCheckProviderMode.DEBUG_GENERATED_TOKEN, debugLocal.mode)
        assertNull(debugLocal.tokenOrSiteKey)
        assertTrue(debugLocal.mode.usesDebugProvider)

        // 5. Release build with provisioned site key selects reCAPTCHA Enterprise
        val releaseOk = resolveAppCheckMode(
            isDebugBuild = false,
            intentDebugToken = "ignored-in-release",
            buildDebugToken = "ignored-in-release",
            recaptchaSiteKey = "6LdF8DkuAAAAAMAAgXxpzLxHdCzq5YQkQSNsqjnA"
        )
        assertEquals(AppCheckProviderMode.RELEASE_RECAPTCHA, releaseOk.mode)
        assertEquals("6LdF8DkuAAAAAMAAgXxpzLxHdCzq5YQkQSNsqjnA", releaseOk.tokenOrSiteKey)
        assertFalse(releaseOk.mode.usesDebugProvider)

        // 6. Release build with missing site key resolves safely without crashing
        val releaseMissing = resolveAppCheckMode(
            isDebugBuild = false,
            intentDebugToken = null,
            buildDebugToken = null,
            recaptchaSiteKey = "  "
        )
        assertEquals(AppCheckProviderMode.RELEASE_MISSING_SITE_KEY, releaseMissing.mode)
    }

    @Test
    fun appCheck_persistsDebugSecretSynchronouslyAndResolvesRecaptchaResource() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val persistenceKey = "test_default_persistence_key"
        val secret = "99999999-aaaa-bbbb-cccc-dddddddddddd"

        val committed = persistAppCheckDebugSecretSync(context, persistenceKey, secret)
        assertTrue("Debug secret must be persisted synchronously via commit()", committed)
        assertEquals(secret, readStoredAppCheckDebugSecret(context, persistenceKey))

        val siteKey = lookupRecaptchaSiteKey(context)
        assertNotNull("Provisioned recaptcha_site_key must exist in resources", siteKey)
        assertTrue("Provisioned recaptcha_site_key must be non-blank", siteKey!!.isNotBlank())
    }

    @Test
    fun appCheck_configureInstallsRecaptchaFallbackWithoutErrorWhenNoDebugTokenProvided() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).none { it.name == FirebaseApp.DEFAULT_APP_NAME }) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:1234567890:android:pawguard-test")
                    .setApiKey("test-api-key")
                    .setProjectId("pawguard-test")
                    .build()
            )
        }
        resetAppCheckStateForTest()
        try {
            configureAppCheck(context, Intent())
            assertNull(
                "configureAppCheck should not throw when installing RecaptchaAppCheckProviderFactory",
                lastAppCheckInitError
            )
            assertEquals(
                AppCheckProviderMode.DEBUG_RECAPTCHA_FALLBACK,
                activeAppCheckMode
            )
        } finally {
            resetAppCheckStateForTest()
        }
    }

    @Test
    fun appCheck_formatsActionableDebugErrorWithoutLeakingInReleaseOrRecaptchaFallback() {
        val raw = "Firebase App Check token is invalid."
        assertTrue(isAppCheckFailureMessage(raw))
        assertFalse(isAppCheckFailureMessage("Network timed out"))

        // Debug provider mode includes the exact device debug token and version/provider diagnostics
        val debugFormatted = formatAppCheckAiError(
            rawMessage = raw,
            isDebugBuild = true,
            localDebugToken = "abc-123-uuid",
            activeMode = AppCheckProviderMode.DEBUG_GENERATED_TOKEN,
            initError = null,
            versionName = "3.0.1"
        )
        assertTrue(debugFormatted.startsWith(raw))
        assertTrue(debugFormatted.contains("v3.0.1"))
        assertTrue(debugFormatted.contains("DEBUG_GENERATED_TOKEN"))
        assertTrue(debugFormatted.contains("abc-123-uuid"))

        // Sideloaded debug APK using reCAPTCHA includes diagnostic tag, underlying SDK cause,
        // actionable GitHub Secrets guidance, and NEVER displays a stale debug UUID
        val recaptchaFallbackFormatted = formatAppCheckAiError(
            rawMessage = raw,
            isDebugBuild = true,
            localDebugToken = "58979556-7e71-4817-b6f9-d10a9d553935",
            activeMode = AppCheckProviderMode.DEBUG_RECAPTCHA_FALLBACK,
            initError = null,
            tokenError = "FirebaseException: Error returned from API. code: 403 body: App attestation failed.",
            firstTokenError = null,
            versionName = "3.0.1"
        )
        assertTrue(recaptchaFallbackFormatted.contains("v3.0.1"))
        assertTrue(recaptchaFallbackFormatted.contains("DEBUG_RECAPTCHA_FALLBACK"))
        assertTrue(recaptchaFallbackFormatted.contains("App attestation failed"))
        assertTrue(recaptchaFallbackFormatted.contains("FIREBASE_APPCHECK_DEBUG_TOKEN"))
        assertFalse(recaptchaFallbackFormatted.contains("58979556-7e71-4817-b6f9-d10a9d553935"))

        val chained = formatAppCheckException(
            RuntimeException("Outer failure", IllegalStateException("Recaptcha key mismatch"))
        )
        assertTrue(chained.contains("RuntimeException: Outer failure"))
        assertTrue(chained.contains("IllegalStateException: Recaptcha key mismatch"))

        // Init failures report the real initialization exception rather than blaming a stale debug token
        val initErrFormatted = formatAppCheckAiError(
            rawMessage = raw,
            isDebugBuild = true,
            localDebugToken = "58979556-7e71-4817-b6f9-d10a9d553935",
            activeMode = null,
            initError = "IllegalStateException: provider init failed",
            tokenError = null,
            firstTokenError = null,
            versionName = "3.0.1"
        )
        assertTrue(initErrFormatted.contains("AppCheck init failed"))
        assertTrue(initErrFormatted.contains("provider init failed"))
        assertFalse(initErrFormatted.contains("58979556-7e71-4817-b6f9-d10a9d553935"))

        // Release build never exposes debug token hints
        val releaseFormatted = formatAppCheckAiError(
            rawMessage = raw,
            isDebugBuild = false,
            localDebugToken = "abc-123-uuid",
            activeMode = AppCheckProviderMode.RELEASE_RECAPTCHA,
            initError = null,
            tokenError = null,
            firstTokenError = null,
            versionName = "3.0.1"
        )
        assertEquals(raw, releaseFormatted)

        // Non-App-Check errors pass through verbatim
        val otherError = "AI parsing timed out after 60 seconds."
        assertEquals(
            otherError,
            formatAppCheckAiError(
                otherError,
                isDebugBuild = true,
                localDebugToken = "abc-123-uuid",
                activeMode = AppCheckProviderMode.DEBUG_GENERATED_TOKEN,
                initError = null,
                tokenError = null,
                firstTokenError = null,
                versionName = "3.0.1"
            )
        )
    }

    @Test
    fun appCheck_preservesRootCauseWhenSubsequentCallsHitTooManyAttemptsBackoff() {
        resetAppCheckStateForTest()
        try {
            val rootCause = "FirebaseException: Error returned from API. code: 403 body: App attestation failed."
            val backoff = "FirebaseException: Too many attempts."

            assertTrue(isAppCheckBackoffError(backoff))
            assertFalse(isAppCheckBackoffError(rootCause))

            recordAppCheckTokenError(rootCause)
            recordAppCheckTokenError(backoff)

            assertEquals(rootCause, firstAppCheckTokenError)
            assertEquals(backoff, lastAppCheckTokenError)

            val effective = effectiveAppCheckTokenError()
            assertNotNull(effective)
            assertTrue(effective!!.contains("App attestation failed"))
            assertTrue(effective.contains("Too many attempts"))

            val formatted = formatAppCheckAiError(
                rawMessage = "Firebase App Check token is invalid.",
                isDebugBuild = true,
                localDebugToken = "stale-device-uuid",
                activeMode = AppCheckProviderMode.DEBUG_RECAPTCHA_FALLBACK,
                initError = null,
                tokenError = backoff,
                firstTokenError = rootCause,
                versionName = "3.0.1-dev.26"
            )
            assertTrue(formatted.contains("App attestation failed"))
            assertTrue(formatted.contains("Too many attempts"))
            assertTrue(formatted.contains("FIREBASE_APPCHECK_DEBUG_TOKEN"))
            assertFalse(formatted.contains("stale-device-uuid"))

            clearAppCheckTokenErrors()
            assertNull(firstAppCheckTokenError)
            assertNull(lastAppCheckTokenError)
        } finally {
            resetAppCheckStateForTest()
        }
    }
}
