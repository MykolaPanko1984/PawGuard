package com.example.data

import android.speech.SpeechRecognizer

enum class VoiceDictationErrorType {
    NONE,
    NOT_AVAILABLE,
    PERMISSION_DENIED,
    NO_SPEECH_DETECTED,
    NETWORK_ERROR,
    AUDIO_ERROR,
    SERVICE_BUSY
}

enum class VoiceDictationAction {
    NONE,
    START_RECOGNIZER,
    SCHEDULE_RESTART,
    CANCEL_AND_SCHEDULE_RESTART,
    STOP_RECOGNIZER
}

data class VoiceDictationState(
    val keepListening: Boolean = false,
    val isListening: Boolean = false,
    val transcript: String = "",
    val partialSpeech: String = "",
    val consecutiveSilentRetries: Int = 0,
    val errorType: VoiceDictationErrorType = VoiceDictationErrorType.NONE,
    val lastAction: VoiceDictationAction = VoiceDictationAction.NONE,
    val restartDelayMs: Long = 0L
) {
    val combinedTranscript: String
        get() = VoiceDictationReducer.mergeTranscript(transcript, partialSpeech)
}

object VoiceDictationReducer {
    const val SEGMENT_RESTART_DELAY_MS = 250L
    const val SILENCE_RESTART_DELAY_MS = 320L
    const val BUSY_RESTART_DELAY_MS = 450L
    const val MAX_CONSECUTIVE_SILENT_RETRIES = 12
    const val MAX_BUSY_RETRIES = 4
    const val MAX_CLIENT_HANDOVER_RETRIES = 2

    fun mergeTranscript(base: String, addition: String): String {
        val b = base.trim()
        val a = addition.trim()
        return when {
            a.isEmpty() -> b
            b.isEmpty() -> a
            else -> "$b $a"
        }
    }

    private fun mergeFinalWithoutTailDuplication(base: String, finalSegment: String): String {
        val b = base.trim()
        val f = finalSegment.trim()
        if (f.isEmpty()) return b
        if (b.isEmpty()) return f
        if (b.equals(f, ignoreCase = true) || b.endsWith(" $f", ignoreCase = true)) {
            return b
        }
        return "$b $f"
    }

    fun onStartRequested(
        state: VoiceDictationState,
        speechAvailable: Boolean
    ): VoiceDictationState {
        if (!speechAvailable) {
            return state.copy(
                keepListening = false,
                isListening = false,
                partialSpeech = "",
                consecutiveSilentRetries = 0,
                errorType = VoiceDictationErrorType.NOT_AVAILABLE,
                lastAction = VoiceDictationAction.NONE,
                restartDelayMs = 0L
            )
        }
        return state.copy(
            keepListening = true,
            isListening = true,
            partialSpeech = "",
            consecutiveSilentRetries = 0,
            errorType = VoiceDictationErrorType.NONE,
            lastAction = VoiceDictationAction.START_RECOGNIZER,
            restartDelayMs = 0L
        )
    }

    fun onStopRequested(state: VoiceDictationState): VoiceDictationState {
        val committed = mergeTranscript(state.transcript, state.partialSpeech)
        return state.copy(
            keepListening = false,
            isListening = false,
            transcript = committed,
            partialSpeech = "",
            consecutiveSilentRetries = 0,
            errorType = VoiceDictationErrorType.NONE,
            lastAction = VoiceDictationAction.STOP_RECOGNIZER,
            restartDelayMs = 0L
        )
    }

    fun onReadyForSpeech(state: VoiceDictationState): VoiceDictationState {
        if (!state.keepListening) {
            return state.copy(lastAction = VoiceDictationAction.NONE, restartDelayMs = 0L)
        }
        return state.copy(
            isListening = true,
            errorType = VoiceDictationErrorType.NONE,
            lastAction = VoiceDictationAction.NONE,
            restartDelayMs = 0L
        )
    }

    fun onBeginningOfSpeech(state: VoiceDictationState): VoiceDictationState {
        if (!state.keepListening) {
            return state.copy(lastAction = VoiceDictationAction.NONE, restartDelayMs = 0L)
        }
        return state.copy(
            isListening = true,
            consecutiveSilentRetries = 0,
            errorType = VoiceDictationErrorType.NONE,
            lastAction = VoiceDictationAction.NONE,
            restartDelayMs = 0L
        )
    }

    fun onPartialResults(state: VoiceDictationState, partial: String): VoiceDictationState {
        if (!state.keepListening) {
            return state.copy(lastAction = VoiceDictationAction.NONE, restartDelayMs = 0L)
        }
        val cleaned = partial.trim()
        return state.copy(
            partialSpeech = cleaned,
            consecutiveSilentRetries = if (cleaned.isNotEmpty()) 0 else state.consecutiveSilentRetries,
            errorType = VoiceDictationErrorType.NONE,
            lastAction = VoiceDictationAction.NONE,
            restartDelayMs = 0L
        )
    }

    fun onEndOfSpeech(state: VoiceDictationState): VoiceDictationState {
        // Keep listening visually active during pause-between-phrases while continuous dictation is enabled.
        return state.copy(
            isListening = state.keepListening,
            lastAction = VoiceDictationAction.NONE,
            restartDelayMs = 0L
        )
    }

    fun onResults(state: VoiceDictationState, spoken: String): VoiceDictationState {
        val cleaned = spoken.trim()
        val updatedTranscript = if (state.keepListening) {
            mergeTranscript(state.transcript, cleaned)
        } else {
            mergeFinalWithoutTailDuplication(state.transcript, cleaned)
        }
        return if (state.keepListening) {
            state.copy(
                isListening = true,
                transcript = updatedTranscript,
                partialSpeech = "",
                consecutiveSilentRetries = 0,
                errorType = VoiceDictationErrorType.NONE,
                lastAction = VoiceDictationAction.SCHEDULE_RESTART,
                restartDelayMs = SEGMENT_RESTART_DELAY_MS
            )
        } else {
            state.copy(
                isListening = false,
                transcript = updatedTranscript,
                partialSpeech = "",
                consecutiveSilentRetries = 0,
                errorType = VoiceDictationErrorType.NONE,
                lastAction = VoiceDictationAction.NONE,
                restartDelayMs = 0L
            )
        }
    }

    fun onError(
        state: VoiceDictationState,
        errorCode: Int,
        speechAvailable: Boolean
    ): VoiceDictationState {
        val committed = mergeTranscript(state.transcript, state.partialSpeech)

        // Ignore teardown callbacks fired after the user already stopped dictation.
        if (!state.keepListening) {
            return state.copy(
                isListening = false,
                transcript = committed,
                partialSpeech = "",
                consecutiveSilentRetries = 0,
                lastAction = VoiceDictationAction.NONE,
                restartDelayMs = 0L
            )
        }

        return when (errorCode) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                val nextRetries = state.consecutiveSilentRetries + 1
                if (nextRetries <= MAX_CONSECUTIVE_SILENT_RETRIES) {
                    state.copy(
                        keepListening = true,
                        isListening = true,
                        transcript = committed,
                        partialSpeech = "",
                        consecutiveSilentRetries = nextRetries,
                        errorType = VoiceDictationErrorType.NONE,
                        lastAction = VoiceDictationAction.SCHEDULE_RESTART,
                        restartDelayMs = SILENCE_RESTART_DELAY_MS
                    )
                } else {
                    state.copy(
                        keepListening = false,
                        isListening = false,
                        transcript = committed,
                        partialSpeech = "",
                        consecutiveSilentRetries = 0,
                        errorType = if (committed.isBlank()) {
                            VoiceDictationErrorType.NO_SPEECH_DETECTED
                        } else {
                            VoiceDictationErrorType.NONE
                        },
                        lastAction = VoiceDictationAction.STOP_RECOGNIZER,
                        restartDelayMs = 0L
                    )
                }
            }

            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                val nextRetries = state.consecutiveSilentRetries + 1
                if (nextRetries <= MAX_BUSY_RETRIES) {
                    state.copy(
                        keepListening = true,
                        isListening = true,
                        transcript = committed,
                        partialSpeech = "",
                        consecutiveSilentRetries = nextRetries,
                        errorType = VoiceDictationErrorType.NONE,
                        lastAction = VoiceDictationAction.CANCEL_AND_SCHEDULE_RESTART,
                        restartDelayMs = BUSY_RESTART_DELAY_MS
                    )
                } else {
                    state.copy(
                        keepListening = false,
                        isListening = false,
                        transcript = committed,
                        partialSpeech = "",
                        consecutiveSilentRetries = 0,
                        errorType = VoiceDictationErrorType.SERVICE_BUSY,
                        lastAction = VoiceDictationAction.STOP_RECOGNIZER,
                        restartDelayMs = 0L
                    )
                }
            }

            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> {
                val nextRetries = state.consecutiveSilentRetries + 1
                if (speechAvailable && nextRetries <= MAX_CLIENT_HANDOVER_RETRIES) {
                    state.copy(
                        keepListening = true,
                        isListening = true,
                        transcript = committed,
                        partialSpeech = "",
                        consecutiveSilentRetries = nextRetries,
                        errorType = VoiceDictationErrorType.NONE,
                        lastAction = VoiceDictationAction.CANCEL_AND_SCHEDULE_RESTART,
                        restartDelayMs = BUSY_RESTART_DELAY_MS
                    )
                } else {
                    state.copy(
                        keepListening = false,
                        isListening = false,
                        transcript = committed,
                        partialSpeech = "",
                        consecutiveSilentRetries = 0,
                        errorType = if (speechAvailable) {
                            VoiceDictationErrorType.SERVICE_BUSY
                        } else {
                            VoiceDictationErrorType.NOT_AVAILABLE
                        },
                        lastAction = VoiceDictationAction.STOP_RECOGNIZER,
                        restartDelayMs = 0L
                    )
                }
            }

            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                state.copy(
                    keepListening = false,
                    isListening = false,
                    transcript = committed,
                    partialSpeech = "",
                    consecutiveSilentRetries = 0,
                    errorType = VoiceDictationErrorType.PERMISSION_DENIED,
                    lastAction = VoiceDictationAction.STOP_RECOGNIZER,
                    restartDelayMs = 0L
                )
            }

            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_SERVER -> {
                state.copy(
                    keepListening = false,
                    isListening = false,
                    transcript = committed,
                    partialSpeech = "",
                    consecutiveSilentRetries = 0,
                    errorType = VoiceDictationErrorType.NETWORK_ERROR,
                    lastAction = VoiceDictationAction.STOP_RECOGNIZER,
                    restartDelayMs = 0L
                )
            }

            SpeechRecognizer.ERROR_AUDIO -> {
                state.copy(
                    keepListening = false,
                    isListening = false,
                    transcript = committed,
                    partialSpeech = "",
                    consecutiveSilentRetries = 0,
                    errorType = VoiceDictationErrorType.AUDIO_ERROR,
                    lastAction = VoiceDictationAction.STOP_RECOGNIZER,
                    restartDelayMs = 0L
                )
            }

            else -> {
                state.copy(
                    keepListening = false,
                    isListening = false,
                    transcript = committed,
                    partialSpeech = "",
                    consecutiveSilentRetries = 0,
                    errorType = if (speechAvailable) {
                        VoiceDictationErrorType.SERVICE_BUSY
                    } else {
                        VoiceDictationErrorType.NOT_AVAILABLE
                    },
                    lastAction = VoiceDictationAction.STOP_RECOGNIZER,
                    restartDelayMs = 0L
                )
            }
        }
    }

    fun onStartFailure(
        state: VoiceDictationState,
        speechAvailable: Boolean
    ): VoiceDictationState {
        val committed = mergeTranscript(state.transcript, state.partialSpeech)
        return state.copy(
            keepListening = false,
            isListening = false,
            transcript = committed,
            partialSpeech = "",
            consecutiveSilentRetries = 0,
            errorType = if (speechAvailable) {
                VoiceDictationErrorType.SERVICE_BUSY
            } else {
                VoiceDictationErrorType.NOT_AVAILABLE
            },
            lastAction = VoiceDictationAction.STOP_RECOGNIZER,
            restartDelayMs = 0L
        )
    }

    fun onManualEdit(state: VoiceDictationState, editedText: String): VoiceDictationState {
        return state.copy(
            keepListening = false,
            isListening = false,
            transcript = editedText,
            partialSpeech = "",
            consecutiveSilentRetries = 0,
            errorType = VoiceDictationErrorType.NONE,
            lastAction = if (state.keepListening) VoiceDictationAction.STOP_RECOGNIZER else VoiceDictationAction.NONE,
            restartDelayMs = 0L
        )
    }

    fun onClear(state: VoiceDictationState): VoiceDictationState {
        return state.copy(
            keepListening = false,
            isListening = false,
            transcript = "",
            partialSpeech = "",
            consecutiveSilentRetries = 0,
            errorType = VoiceDictationErrorType.NONE,
            lastAction = if (state.keepListening) VoiceDictationAction.STOP_RECOGNIZER else VoiceDictationAction.NONE,
            restartDelayMs = 0L
        )
    }
}
