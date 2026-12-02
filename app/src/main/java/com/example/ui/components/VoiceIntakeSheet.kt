package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.MedicalCardAiService
import com.example.data.VoiceDictationAction
import com.example.data.VoiceDictationErrorType
import com.example.data.VoiceDictationReducer
import com.example.data.VoiceDictationState
import com.example.firebase.isAppCheckFailureMessage
import com.example.localization.AppLanguage
import com.example.localization.AppStrings
import com.example.localization.LocalAppStrings
import com.example.ui.theme.StatusStreetRed
import com.example.viewmodel.VoiceParseState

internal fun mapDictationErrorMessage(
    errorType: VoiceDictationErrorType,
    strings: AppStrings
): String? = when (errorType) {
    VoiceDictationErrorType.NONE -> null
    VoiceDictationErrorType.NOT_AVAILABLE -> strings.voiceNotAvailable
    VoiceDictationErrorType.PERMISSION_DENIED -> strings.voicePermissionDenied
    VoiceDictationErrorType.NO_SPEECH_DETECTED -> strings.voiceNoSpeechDetected
    VoiceDictationErrorType.NETWORK_ERROR -> strings.voiceNetworkError
    VoiceDictationErrorType.AUDIO_ERROR -> strings.voiceAudioError
    VoiceDictationErrorType.SERVICE_BUSY -> strings.voiceServiceBusy
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceIntakeSheet(
    voiceParseState: VoiceParseState,
    onParseTranscript: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var dictationLanguage by remember(strings.language) { mutableStateOf(strings.language) }
    var dictationState by remember { mutableStateOf(VoiceDictationState()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val latestLanguage by rememberUpdatedState(dictationLanguage)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var pendingRestartRunnable by remember { mutableStateOf<Runnable?>(null) }

    val speechAvailable = remember(context) {
        runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
    }

    val speechRecognizer = remember(context, speechAvailable) {
        if (speechAvailable) {
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        } else null
    }

    fun cancelScheduledRestart() {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRestartRunnable = null
    }

    fun buildSpeechIntent(language: AppLanguage): Intent {
        val localeTag = if (language == AppLanguage.UK) "uk-UA" else "en-US"
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            // Request generous silence windows so devices that honor them don't cut off mid-sentence
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 10_000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 8_000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 30_000L)
        }
    }

    fun launchRecognizerSession() {
        val recognizer = speechRecognizer
        if (recognizer == null) {
            dictationState = VoiceDictationReducer.onStartFailure(dictationState, speechAvailable = false)
            return
        }
        runCatching {
            recognizer.startListening(buildSpeechIntent(latestLanguage))
        }.onFailure {
            dictationState = VoiceDictationReducer.onStartFailure(dictationState, speechAvailable = speechAvailable)
        }
    }

    fun handleAction(nextState: VoiceDictationState) {
        dictationState = nextState
        when (nextState.lastAction) {
            VoiceDictationAction.START_RECOGNIZER -> {
                cancelScheduledRestart()
                launchRecognizerSession()
            }
            VoiceDictationAction.SCHEDULE_RESTART -> {
                cancelScheduledRestart()
                val runnable = Runnable {
                    pendingRestartRunnable = null
                    if (dictationState.keepListening) {
                        launchRecognizerSession()
                    }
                }
                pendingRestartRunnable = runnable
                mainHandler.postDelayed(runnable, nextState.restartDelayMs)
            }
            VoiceDictationAction.CANCEL_AND_SCHEDULE_RESTART -> {
                cancelScheduledRestart()
                runCatching { speechRecognizer?.cancel() }
                val runnable = Runnable {
                    pendingRestartRunnable = null
                    if (dictationState.keepListening) {
                        launchRecognizerSession()
                    }
                }
                pendingRestartRunnable = runnable
                mainHandler.postDelayed(runnable, nextState.restartDelayMs)
            }
            VoiceDictationAction.STOP_RECOGNIZER -> {
                cancelScheduledRestart()
                runCatching { speechRecognizer?.stopListening() }
                runCatching { speechRecognizer?.cancel() }
            }
            VoiceDictationAction.NONE -> Unit
        }
    }

    DisposableEffect(speechRecognizer) {
        if (speechRecognizer != null) {
            speechRecognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    dictationState = VoiceDictationReducer.onReadyForSpeech(dictationState)
                }

                override fun onBeginningOfSpeech() {
                    dictationState = VoiceDictationReducer.onBeginningOfSpeech(dictationState)
                }

                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    dictationState = VoiceDictationReducer.onEndOfSpeech(dictationState)
                }

                override fun onError(error: Int) {
                    val next = VoiceDictationReducer.onError(
                        state = dictationState,
                        errorCode = error,
                        speechAvailable = speechAvailable
                    )
                    handleAction(next)
                }

                override fun onResults(results: Bundle?) {
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    val next = VoiceDictationReducer.onResults(dictationState, spoken)
                    handleAction(next)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    dictationState = VoiceDictationReducer.onPartialResults(dictationState, partial)
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
        onDispose {
            cancelScheduledRestart()
            mainHandler.removeCallbacksAndMessages(null)
            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            }
        }
    }

    fun startSpeechCapture() {
        validationError = null
        val next = VoiceDictationReducer.onStartRequested(
            state = dictationState,
            speechAvailable = speechAvailable && speechRecognizer != null
        )
        handleAction(next)
    }

    fun stopSpeechCapture() {
        val next = VoiceDictationReducer.onStopRequested(dictationState)
        handleAction(next)
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startSpeechCapture()
        } else {
            dictationState = dictationState.copy(
                keepListening = false,
                isListening = false,
                errorType = VoiceDictationErrorType.PERMISSION_DENIED,
                lastAction = VoiceDictationAction.NONE
            )
        }
    }

    fun toggleListening() {
        if (dictationState.keepListening || dictationState.isListening) {
            stopSpeechCapture()
            return
        }
        if (!speechAvailable || speechRecognizer == null) {
            startSpeechCapture()
            return
        }
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            startSpeechCapture()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val isListening = dictationState.isListening
    val combinedTranscript = dictationState.combinedTranscript
    val statusMessage = validationError ?: mapDictationErrorMessage(dictationState.errorType, strings)
    val isParsing = voiceParseState is VoiceParseState.Parsing

    ModalBottomSheet(
        onDismissRequest = {
            stopSpeechCapture()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("voice_intake_sheet")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = strings.voiceModeTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = {
                        stopSpeechCapture()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("voice_sheet_close_btn")
                ) {
                    Icon(Icons.Default.Close, contentDescription = strings.cancel)
                }
            }

            // Spoken language selector (EN / УКР)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = strings.voiceLanguageLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = dictationLanguage == lang,
                            onClick = {
                                if (dictationState.keepListening || dictationState.isListening) {
                                    stopSpeechCapture()
                                }
                                dictationLanguage = lang
                            },
                            label = { Text(lang.nativeLabel) },
                            modifier = Modifier.testTag("voice_lang_${lang.code}")
                        )
                    }
                }
            }

            // Pulsing Microphone Control
            val pulseTransition = rememberInfiniteTransition(label = "micPulse")
            val pulseScale by pulseTransition.animateFloat(
                initialValue = 1f,
                targetValue = 1.24f,
                animationSpec = infiniteRepeatable(
                    animation = tween(750),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "micPulseScale"
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(92.dp)
            ) {
                if (isListening) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(StatusStreetRed.copy(alpha = 0.22f))
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(
                            if (isListening) StatusStreetRed else MaterialTheme.colorScheme.primary
                        )
                        .clickable(enabled = !isParsing) { toggleListening() }
                        .testTag("voice_mic_toggle_btn")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = if (isListening) strings.voiceTapToStop else strings.voiceTapToSpeak,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Text(
                text = if (isListening) strings.voiceListening else strings.voiceTapToSpeak,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isListening) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isListening) StatusStreetRed else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("voice_listening_label")
            )

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_status_message")
                )
            }

            // Editable transcript box (supports editing + manual typing fallback)
            OutlinedTextField(
                value = combinedTranscript,
                onValueChange = { edited ->
                    validationError = null
                    handleAction(VoiceDictationReducer.onManualEdit(dictationState, edited))
                },
                label = { Text(strings.voiceTranscriptLabel) },
                placeholder = { Text(strings.voiceTranscriptPlaceholder) },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voice_transcript_input")
            )

            if (voiceParseState is VoiceParseState.Error) {
                AiParseErrorBanner(
                    rawMessage = voiceParseState.message,
                    errorPrefix = strings.voiceParseErrorPrefix,
                    onRetry = if (combinedTranscript.isNotBlank() && !isParsing) {
                        {
                            stopSpeechCapture()
                            validationError = null
                            onParseTranscript(dictationState.combinedTranscript.trim())
                        }
                    } else null,
                    messageTestTag = "voice_ai_error_message",
                    retryButtonTestTag = "voice_ai_retry_btn"
                )
            }

            // Actions Row
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(
                    onClick = {
                        validationError = null
                        handleAction(VoiceDictationReducer.onClear(dictationState))
                    },
                    enabled = !isParsing && combinedTranscript.isNotBlank(),
                    modifier = Modifier.testTag("voice_clear_btn")
                ) {
                    Text(strings.voiceClearTranscript)
                }

                Button(
                    onClick = {
                        stopSpeechCapture()
                        val finalText = dictationState.combinedTranscript.trim()
                        if (finalText.isEmpty()) {
                            validationError = strings.voiceEmptyTranscriptError
                        } else {
                            validationError = null
                            onParseTranscript(finalText)
                        }
                    },
                    enabled = !isParsing,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("voice_fill_form_btn")
                ) {
                    if (isParsing) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(strings.voiceParsing)
                    } else {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(strings.voiceFillFormButton, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

internal data class FriendlyAiError(
    val title: String?,
    val body: String,
    val isTransient: Boolean
)

internal fun formatUserFriendlyAiError(
    rawMessage: String,
    errorPrefix: String,
    strings: AppStrings
): FriendlyAiError {
    val trimmed = rawMessage.trim()
    if (!isAppCheckFailureMessage(trimmed)) {
        if (MedicalCardAiService.isTransientAiOverloadMessage(trimmed)) {
            return FriendlyAiError(
                title = strings.aiServiceBusyTitle,
                body = strings.aiServiceBusyMessage,
                isTransient = true
            )
        }
        val lower = trimmed.lowercase()
        if (lower.contains("timed out") || lower.contains("timeout")) {
            return FriendlyAiError(
                title = null,
                body = strings.aiTimeoutMessage,
                isTransient = true
            )
        }
        if (lower.contains("unable to resolve host") ||
            lower.contains("failed to connect") ||
            lower.contains("no address associated") ||
            lower.contains("network is unreachable")
        ) {
            return FriendlyAiError(
                title = null,
                body = strings.aiNetworkErrorMessage,
                isTransient = true
            )
        }
    }
    return FriendlyAiError(
        title = null,
        body = "$errorPrefix$trimmed",
        isTransient = false
    )
}

@Composable
internal fun AiParseErrorBanner(
    rawMessage: String,
    errorPrefix: String,
    onRetry: (() -> Unit)? = null,
    messageTestTag: String? = null,
    retryButtonTestTag: String? = null
) {
    val strings = LocalAppStrings.current
    val friendly = remember(rawMessage, errorPrefix, strings) {
        formatUserFriendlyAiError(rawMessage, errorPrefix, strings)
    }
    val containerColor = if (friendly.isTransient) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)
    }
    val contentColor = if (friendly.isTransient) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = if (friendly.isTransient) Icons.Default.HourglassTop else Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp)
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (!friendly.title.isNullOrBlank()) {
                        Text(
                            text = friendly.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor
                        )
                    }
                    Text(
                        text = friendly.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor,
                        modifier = if (messageTestTag != null) {
                            Modifier.testTag(messageTestTag)
                        } else {
                            Modifier
                        }
                    )
                }
            }
            if (onRetry != null && friendly.isTransient) {
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(
                        onClick = onRetry,
                        modifier = if (retryButtonTestTag != null) {
                            Modifier.testTag(retryButtonTestTag)
                        } else {
                            Modifier
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(strings.retry, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
