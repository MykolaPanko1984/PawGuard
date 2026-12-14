package com.example.data

import android.util.Log
import com.example.firebase.isAppCheckFailureMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap

private const val SWITCHER_TAG = "AiModelSwitcher"
private const val MODEL_TRANSIENT_COOLDOWN_MS = 2 * 60 * 1_000L
private const val PER_CANDIDATE_TIMEOUT_MS = 25_000L

private val DEPRECATED_MODEL_REGEX = Regex("^gemini-(?:1\\.5|2\\.0|2\\.5)-", RegexOption.IGNORE_CASE)
private val SUGGESTED_MODEL_REGEX = Regex("\\bmodels/(gemini-[a-z0-9][a-z0-9.-]*)\\b", RegexOption.IGNORE_CASE)
private val NON_TRANSIENT_AUTH_REGEX = Regex("\\b(?:401|403)\\b")
private val HTTP_404_REGEX = Regex("\\b404\\b")

/**
 * Self-healing, on-the-fly Gemini model switcher for Firebase AI Logic:
 * - Cycles across supported free-tier models automatically.
 * - On 404 / model-retired / unsupported responses, extracts any replacement model ID suggested
 *   by the server error (e.g. `models/gemini-...`), caches the dead model as unavailable for the
 *   session, and switches immediately without failing the user request.
 * - On 429 / 503 / 504 / timeout overload, applies a short cooldown and fails over immediately.
 * - Fails fast on App Check (403), Auth (401), and invalid-request errors so real bugs stay visible.
 */
internal class AiModelSwitcher(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    @Volatile
    private var preferredModel: String? = null
    private val unavailableModels = ConcurrentHashMap.newKeySet<String>()
    private val cooldownUntilMs = ConcurrentHashMap<String, Long>()

    fun activePreferredModel(): String? = preferredModel

    fun resetForTest() {
        preferredModel = null
        unavailableModels.clear()
        cooldownUntilMs.clear()
    }

    fun buildQueue(defaultCandidates: List<String>): List<String> {
        val now = clockMs()
        val ordered = LinkedHashSet<String>()
        preferredModel?.let { pref ->
            if (pref.isNotBlank() && !DEPRECATED_MODEL_REGEX.containsMatchIn(pref) && pref !in unavailableModels) {
                ordered.add(pref)
            }
        }
        defaultCandidates.forEach { candidate ->
            val clean = candidate.trim()
            if (clean.isNotEmpty() && !DEPRECATED_MODEL_REGEX.containsMatchIn(clean) && clean !in unavailableModels) {
                ordered.add(clean)
            }
        }

        val base = if (ordered.isNotEmpty()) ordered.toList() else defaultCandidates
        val healthy = mutableListOf<String>()
        val coolingDown = mutableListOf<String>()
        for (model in base) {
            val until = cooldownUntilMs[model] ?: 0L
            if (until > now) {
                coolingDown.add(model)
            } else {
                if (until > 0L) cooldownUntilMs.remove(model)
                healthy.add(model)
            }
        }
        return healthy + coolingDown
    }

    suspend fun <T> execute(
        defaultCandidates: List<String>,
        perCandidateTimeoutMs: Long = PER_CANDIDATE_TIMEOUT_MS,
        invoke: suspend (modelName: String) -> T
    ): T {
        val queue = ArrayDeque(buildQueue(defaultCandidates))
        val tried = mutableSetOf<String>()
        var lastError: Exception? = null

        while (queue.isNotEmpty()) {
            val modelName = queue.removeFirst()
            if (!tried.add(modelName)) continue

            try {
                val hasMoreCandidates = queue.isNotEmpty()
                val result = if (hasMoreCandidates && perCandidateTimeoutMs > 0L) {
                    withTimeout(perCandidateTimeoutMs) { invoke(modelName) }
                } else {
                    invoke(modelName)
                }
                preferredModel = modelName
                unavailableModels.remove(modelName)
                cooldownUntilMs.remove(modelName)
                return result
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                cooldownUntilMs[modelName] = clockMs() + MODEL_TRANSIENT_COOLDOWN_MS
                safeWarn("Model $modelName timed out; switching on the fly", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                when {
                    isModelUnavailableError(e) -> {
                        unavailableModels.add(modelName)
                        if (preferredModel == modelName) {
                            preferredModel = null
                        }
                        val suggested = extractSuggestedModelFromError(e, modelName)
                        if (suggested != null && suggested !in tried && suggested !in unavailableModels) {
                            queue.addFirst(suggested)
                        }
                        safeWarn(
                            "Model $modelName unavailable/retired (suggested=$suggested); switching on the fly",
                            e
                        )
                    }

                    MedicalCardAiService.isTransientAiOverloadError(e) -> {
                        cooldownUntilMs[modelName] = clockMs() + MODEL_TRANSIENT_COOLDOWN_MS
                        safeWarn("Model $modelName overloaded/rate-limited; switching on the fly", e)
                    }

                    else -> throw e
                }
            }
        }

        throw lastError ?: IllegalStateException("No available Gemini models succeeded.")
    }

    private fun safeWarn(message: String, error: Throwable) {
        runCatching { Log.w(SWITCHER_TAG, message, error) }
    }

    companion object {
        val VOICE_MODEL_CANDIDATES = listOf(
            "gemini-3.5-flash-lite",
            "gemini-4-hydrogen",
            "gemini-3.8-flash"
        )

        val MEDICAL_CARD_MODEL_CANDIDATES = listOf(
            "gemini-4-hydrogen",
            "gemini-3.5-flash-lite",
            "gemini-3.8-flash"
        )

        internal fun collectErrorMessages(error: Throwable): String {
            val parts = mutableListOf<String>()
            var current: Throwable? = error
            var depth = 0
            while (current != null && depth < 4) {
                current.localizedMessage?.takeIf { it.isNotBlank() }?.let(parts::add)
                current.message?.takeIf { it.isNotBlank() && it !in parts }?.let(parts::add)
                current = current.cause
                depth++
            }
            return parts.joinToString(" | ")
        }

        internal fun isAppCheckOrAuthMessage(message: String?): Boolean {
            if (message.isNullOrBlank()) return false
            if (isAppCheckFailureMessage(message)) return true
            val lower = message.lowercase()
            return NON_TRANSIENT_AUTH_REGEX.containsMatchIn(lower) ||
                lower.contains("unauthenticated") ||
                lower.contains("permission_denied")
        }

        internal fun isModelUnavailableMessage(message: String?): Boolean {
            if (message.isNullOrBlank()) return false
            if (isAppCheckOrAuthMessage(message)) return false
            val lower = message.lowercase()
            return HTTP_404_REGEX.containsMatchIn(lower) ||
                lower.contains("no longer available") ||
                lower.contains("model not found") ||
                lower.contains("is not found") ||
                lower.contains("not found") ||
                lower.contains("does not exist") ||
                lower.contains("is not supported") ||
                lower.contains("deprecated") ||
                lower.contains("retired") ||
                lower.contains("invalid model")
        }

        internal fun isModelUnavailableError(error: Throwable): Boolean =
            isModelUnavailableMessage(collectErrorMessages(error))

        internal fun extractSuggestedModelFromError(error: Throwable, failedModel: String): String? {
            val combined = collectErrorMessages(error)
            if (combined.isBlank()) return null
            val failedLower = failedModel.trim().lowercase()
            for (match in SUGGESTED_MODEL_REGEX.findAll(combined)) {
                val candidate = match.groupValues[1].trimEnd('.', ',', ';', ':', '!', '?', ')').trim()
                if (candidate.isEmpty()) continue
                if (candidate.lowercase() == failedLower) continue
                if (DEPRECATED_MODEL_REGEX.containsMatchIn(candidate)) continue
                return candidate
            }
            return null
        }
    }
}
