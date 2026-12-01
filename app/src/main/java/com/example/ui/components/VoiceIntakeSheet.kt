package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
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
import androidx.compose.material.icons.filled.Mic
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.localization.AppLanguage
import com.example.localization.LocalAppStrings
import com.example.ui.theme.StatusStreetRed
import com.example.viewmodel.VoiceParseState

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
    var transcript by remember { mutableStateOf("") }
    var partialSpeech by remember { mutableStateOf("") }
    var isListening by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val speechAvailable = remember(context) {
        runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
    }

    val speechRecognizer = remember(context, speechAvailable) {
        if (speechAvailable) {
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        } else null
    }

    DisposableEffect(speechRecognizer) {
        if (speechRecognizer != null) {
            speechRecognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    statusMessage = null
                }

                override fun onBeginningOfSpeech() {
                    isListening = true
                }

                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    isListening = false
                }

                override fun onError(error: Int) {
                    isListening = false
                    partialSpeech = ""
                    statusMessage = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> strings.voiceNoSpeechDetected
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> strings.voicePermissionDenied
                        else -> strings.voiceNotAvailable
                    }
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    partialSpeech = ""
                    if (spoken.isNotEmpty()) {
                        transcript = if (transcript.isBlank()) spoken else "${transcript.trim()} $spoken"
                        statusMessage = null
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    partialSpeech = partial
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
        onDispose {
            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            }
        }
    }

    fun startSpeechCapture() {
        val recognizer = speechRecognizer
        if (recognizer == null) {
            statusMessage = strings.voiceNotAvailable
            return
        }
        val localeTag = if (dictationLanguage == AppLanguage.UK) "uk-UA" else "en-US"
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
        }
        statusMessage = null
        partialSpeech = ""
        isListening = true
        runCatching {
            recognizer.startListening(intent)
        }.onFailure {
            isListening = false
            statusMessage = strings.voiceNotAvailable
        }
    }

    fun stopSpeechCapture() {
        isListening = false
        runCatching { speechRecognizer?.stopListening() }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startSpeechCapture()
        } else {
            statusMessage = strings.voicePermissionDenied
        }
    }

    fun toggleListening() {
        if (isListening) {
            stopSpeechCapture()
            return
        }
        if (!speechAvailable || speechRecognizer == null) {
            statusMessage = strings.voiceNotAvailable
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

    val combinedTranscript = remember(transcript, partialSpeech) {
        when {
            partialSpeech.isBlank() -> transcript
            transcript.isBlank() -> partialSpeech
            else -> "${transcript.trim()} $partialSpeech"
        }
    }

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
                                if (isListening) stopSpeechCapture()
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
                textAlign = TextAlign.Center
            )

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage!!,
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
                    if (isListening) stopSpeechCapture()
                    partialSpeech = ""
                    transcript = edited
                    statusMessage = null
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
                Text(
                    text = "${strings.voiceParseErrorPrefix}${voiceParseState.message}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth()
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
                        stopSpeechCapture()
                        transcript = ""
                        partialSpeech = ""
                        statusMessage = null
                    },
                    enabled = !isParsing && combinedTranscript.isNotBlank(),
                    modifier = Modifier.testTag("voice_clear_btn")
                ) {
                    Text(strings.voiceClearTranscript)
                }

                Button(
                    onClick = {
                        stopSpeechCapture()
                        val finalText = combinedTranscript.trim()
                        if (finalText.isEmpty()) {
                            statusMessage = strings.voiceEmptyTranscriptError
                        } else {
                            transcript = finalText
                            partialSpeech = ""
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
