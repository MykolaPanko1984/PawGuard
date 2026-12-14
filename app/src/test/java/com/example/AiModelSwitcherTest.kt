package com.example

import com.example.data.AiModelSwitcher
import com.example.data.MedicalCardAiService
import com.google.firebase.ai.type.ThinkingLevel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiModelSwitcherTest {

    @Test
    fun extractsSuggestedReplacementModelOn404AndSwitchesOnTheFly() = runTest {
        val switcher = AiModelSwitcher()
        val attempts = mutableListOf<String>()

        val result = switcher.execute(
            defaultCandidates = listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen"),
            perCandidateTimeoutMs = 0L
        ) { modelName ->
            attempts.add(modelName)
            if (modelName == "gemini-3.5-flash-lite") {
                throw RuntimeException(
                    "[404 ] This model models/gemini-3.5-flash-lite is no longer available to new users. " +
                        "Please update your code to use models/gemini-4.2-flash-lite for the latest features."
                )
            }
            "ok:$modelName"
        }

        assertEquals("ok:gemini-4.2-flash-lite", result)
        assertEquals(listOf("gemini-3.5-flash-lite", "gemini-4.2-flash-lite"), attempts)
        assertEquals("gemini-4.2-flash-lite", switcher.activePreferredModel())

        val nextQueue = switcher.buildQueue(AiModelSwitcher.VOICE_MODEL_CANDIDATES)
        assertEquals("gemini-4.2-flash-lite", nextQueue.first())
        assertFalse(nextQueue.contains("gemini-3.5-flash-lite"))
    }

    @Test
    fun switchesOnTransientOverloadAndDeprioritizesBusyModelDuringCooldown() = runTest {
        var fakeNow = 1_000_000L
        val switcher = AiModelSwitcher(clockMs = { fakeNow })
        val attempts = mutableListOf<String>()

        val result = switcher.execute(
            defaultCandidates = listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-3.8-flash"),
            perCandidateTimeoutMs = 0L
        ) { modelName ->
            attempts.add(modelName)
            if (modelName == "gemini-4-hydrogen") {
                throw RuntimeException("503 Service Unavailable: high demand / overloaded")
            }
            "parsed:$modelName"
        }

        assertEquals("parsed:gemini-3.5-flash-lite", result)
        assertEquals(listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite"), attempts)

        fakeNow += 10_000L
        val queueDuringCooldown = switcher.buildQueue(AiModelSwitcher.MEDICAL_CARD_MODEL_CANDIDATES)
        assertEquals("gemini-3.5-flash-lite", queueDuringCooldown.first())
        assertEquals("gemini-4-hydrogen", queueDuringCooldown.last())
    }

    @Test
    fun failsFastOnAppCheckErrorsWithoutSwitchingModels() = runTest {
        val switcher = AiModelSwitcher()
        val attempts = mutableListOf<String>()

        val failure = runCatching {
            switcher.execute(
                defaultCandidates = listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen"),
                perCandidateTimeoutMs = 0L
            ) { modelName ->
                attempts.add(modelName)
                throw IllegalStateException("403 Firebase App Check token is invalid.")
            }
        }.exceptionOrNull()

        assertTrue(failure?.message?.contains("App Check") == true)
        assertEquals(listOf("gemini-3.5-flash-lite"), attempts)
    }

    @Test
    fun selectsSafeThinkingLevelsForKnownAndDynamicModels() {
        assertEquals(ThinkingLevel.MINIMAL, MedicalCardAiService.recommendedThinkingLevelFor("gemini-3.5-flash-lite"))
        assertEquals(ThinkingLevel.LOW, MedicalCardAiService.recommendedThinkingLevelFor("gemini-4-hydrogen"))
        assertEquals(ThinkingLevel.LOW, MedicalCardAiService.recommendedThinkingLevelFor("gemini-3.8-flash"))
        assertNull(MedicalCardAiService.recommendedThinkingLevelFor("gemini-5.0-future-flash"))
    }
}
