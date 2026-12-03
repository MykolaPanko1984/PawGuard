package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.MedicalCardAiService
import com.example.fakes.FakeAuthIdentityProvider
import com.example.fakes.FakeConnectivitySource
import com.example.fakes.FakeLanguagePreferences
import com.example.fakes.FakeMedicalCardAiService
import com.example.fakes.FakePawGuardRepository
import com.example.fakes.FakeReportExportContract
import com.example.localization.AppLanguage
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.localization.UkStrings
import com.example.model.ActivityAction
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.ParsedMedicalCard
import com.example.ui.screens.AnimalEditorScreen
import com.example.ui.theme.PawGuardTheme
import com.example.viewmodel.AiParseState
import com.example.viewmodel.PawGuardViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.json.JSONException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class MedicalCardAiParsingTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val testDispatcher = StandardTestDispatcher()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val storesToClear = mutableListOf<ViewModelStore>()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        storesToClear.forEach { it.clear() }
        storesToClear.clear()
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        ai: FakeMedicalCardAiService,
        repo: FakePawGuardRepository = FakePawGuardRepository(),
        langPrefs: FakeLanguagePreferences = FakeLanguagePreferences(AppLanguage.EN)
    ): PawGuardViewModel {
        val store = ViewModelStore()
        storesToClear.add(store)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return PawGuardViewModel(
                    repository = repo,
                    aiService = ai,
                    connectivityMonitor = FakeConnectivitySource(true),
                    languagePreferences = langPrefs,
                    currentUserId = "vol_1",
                    appContext = context,
                    authIdentityProvider = FakeAuthIdentityProvider(),
                    reportExporter = FakeReportExportContract()
                ) as T
            }
        }
        return ViewModelProvider(store, factory)[PawGuardViewModel::class.java]
    }

    @Test
    fun `parseMedicalCardJson handles EN and UK structured responses cleanly`() {
        val enJson = """
            {
              "name": "Buddy",
              "species": "DOG",
              "age": "3 years",
              "sex": "MALE",
              "tagNumber": "CHIP-9042",
              "healthNotes": "Sterilized, healed fracture on right foreleg.",
              "vaccinations": ["Rabies (2026-01-12)", "DHPPi (2026-02-01)"],
              "urgentCareNeeded": true,
              "summary": "Adult male dog recovering well; needs indoor foster care."
            }
        """.trimIndent()
        val parsedEn = MedicalCardAiService.parseMedicalCardJson(enJson)
        assertEquals("Buddy", parsedEn.name)
        assertEquals(AnimalSpecies.DOG, parsedEn.species)
        assertEquals("3 years", parsedEn.age)
        assertEquals(AnimalSex.MALE, parsedEn.sex)
        assertEquals("CHIP-9042", parsedEn.tagNumber)
        assertEquals(listOf("Rabies (2026-01-12)", "DHPPi (2026-02-01)"), parsedEn.vaccinations)
        assertTrue(parsedEn.urgentCareNeeded)
        assertTrue(parsedEn.summary.contains("indoor foster"))

        val ukJson = """
            {
              "name": "Мурка",
              "species": "CAT",
              "age": "1.5 роки",
              "sex": "FEMALE",
              "tagNumber": "UA-5510",
              "healthNotes": "Стерилізована, оброблена від паразитів.",
              "vaccinations": ["Сказ (2026-03-01)"],
              "urgentCareNeeded": false,
              "summary": "Здорова кицька, готова до прилаштування."
            }
        """.trimIndent()
        val parsedUk = MedicalCardAiService.parseMedicalCardJson(ukJson)
        assertEquals("Мурка", parsedUk.name)
        assertEquals(AnimalSpecies.CAT, parsedUk.species)
        assertEquals("1.5 роки", parsedUk.age)
        assertEquals(AnimalSex.FEMALE, parsedUk.sex)
        assertEquals("UA-5510", parsedUk.tagNumber)
        assertEquals(listOf("Сказ (2026-03-01)"), parsedUk.vaccinations)
        assertFalse(parsedUk.urgentCareNeeded)
    }

    @Test
    fun `parseMedicalCardJson handles optional missing fields, unknown enums, bounds, malformed and empty responses`() {
        // Minimal JSON with all optional fields omitted
        val minimal = MedicalCardAiService.parseMedicalCardJson("{}")
        assertEquals("", minimal.name)
        assertNull(minimal.species)
        assertEquals("", minimal.age)
        assertEquals(AnimalSex.UNKNOWN, minimal.sex)
        assertEquals("", minimal.tagNumber)
        assertEquals("", minimal.healthNotes)
        assertTrue(minimal.vaccinations.isEmpty())
        assertFalse(minimal.urgentCareNeeded)

        // Unknown enum values fall back safely
        val unknownEnums = MedicalCardAiService.parseMedicalCardJson(
            """
            {
              "name": "Mystery",
              "species": "HAMSTER",
              "sex": "NEUTERED_UNKNOWN",
              "vaccinations": ["", "   ", "Rabies"]
            }
            """.trimIndent()
        )
        assertNull("Unknown species enum must map to null", unknownEnums.species)
        assertEquals("Unknown sex enum must map to UNKNOWN", AnimalSex.UNKNOWN, unknownEnums.sex)
        assertEquals("Blank vaccination entries must be dropped", listOf("Rabies"), unknownEnums.vaccinations)

        // Malformed JSON throws JSONException
        try {
            MedicalCardAiService.parseMedicalCardJson("{not-valid-json")
            fail("Expected JSONException for malformed JSON")
        } catch (_: JSONException) {
            // expected
        }

        // Empty/whitespace response throws IllegalStateException
        try {
            MedicalCardAiService.parseMedicalCardJson("   ")
            fail("Expected IllegalStateException for empty response")
        } catch (_: IllegalStateException) {
            // expected
        }
    }

    @Test
    fun `ViewModel medical-card parsing passes active language, surfaces failure and timeout, and preserves cancellation`() =
        runTest(testDispatcher) {
            val ai = FakeMedicalCardAiService()
            val repo = FakePawGuardRepository()
            val langPrefs = FakeLanguagePreferences(AppLanguage.UK)
            val vm = createViewModel(ai = ai, repo = repo, langPrefs = langPrefs)
            vm.language.launchIn(backgroundScope)
            vm.currentUserRole.launchIn(backgroundScope)
            advanceUntilIdle()

            val fakeUri = Uri.parse("content://pawguard.test/vet_card.pdf")

            // 1. Success in UK records MEDICAL_PARSED activity log
            val expectedUk = ParsedMedicalCard(
                name = "Рея",
                species = AnimalSpecies.DOG,
                age = "4 роки",
                sex = AnimalSex.FEMALE,
                healthNotes = "Огляд лапи",
                vaccinations = listOf("Сказ 2026"),
                urgentCareNeeded = true,
                summary = "Потребує лікування"
            )
            ai.onParseMedicalCard = { _, _, lang ->
                assertEquals(AppLanguage.UK, lang)
                Result.success(expectedUk)
            }
            vm.parseMedicalCardWithAi(fakeUri, "application/pdf", "reya_card.pdf")
            advanceUntilIdle()
            assertEquals(AiParseState.Success(expectedUk), vm.aiParseState.value)
            assertTrue(repo.recordedActions.contains(ActivityAction.MEDICAL_PARSED))

            // 2. Explicit failure surfaces AiParseState.Error
            ai.onParseMedicalCard = { _, _, _ ->
                Result.failure(IllegalStateException("Malformed AI payload"))
            }
            vm.parseMedicalCardWithAi(fakeUri, "image/jpeg", "bad.jpg")
            advanceUntilIdle()
            val err = vm.aiParseState.value as? AiParseState.Error
            assertNotNull("Expected AiParseState.Error", err)
            assertEquals("Malformed AI payload", err?.message)

            // 3. TimeoutCancellationException surfaces explicit timeout error (not swallowed or left Parsing)
            ai.onParseMedicalCard = { _, _, _ ->
                withTimeout(10L) {
                    CompletableDeferred<Result<ParsedMedicalCard>>().await()
                }
            }
            vm.parseMedicalCardWithAi(fakeUri, "application/pdf", "slow.pdf")
            advanceUntilIdle()
            val timeoutErr = vm.aiParseState.value as? AiParseState.Error
            assertNotNull("Timeout must transition to AiParseState.Error", timeoutErr)
            assertTrue(
                "Timeout message should be surfaced cleanly",
                timeoutErr!!.message.contains("timed out", ignoreCase = true)
            )

            // 4. Cooperative CancellationException is NOT turned into an Error state when ViewModel is cleared
            val gate = CompletableDeferred<Unit>()
            var sawCancellation = false
            ai.onParseMedicalCard = { _, _, _ ->
                try {
                    gate.await()
                    Result.success(expectedUk)
                } catch (e: CancellationException) {
                    sawCancellation = true
                    throw e
                }
            }
            vm.resetAiParseState()
            vm.parseMedicalCardWithAi(fakeUri, "application/pdf", "cancelled.pdf")
            testDispatcher.scheduler.runCurrent()
            assertEquals(AiParseState.Parsing, vm.aiParseState.value)

            storesToClear.forEach { it.clear() }
            storesToClear.clear()
            advanceUntilIdle()

            assertTrue("CancellationException must propagate when ViewModel scope cancels", sawCancellation)
            assertFalse(
                "Cancelled parse must not be turned into AiParseState.Error",
                vm.aiParseState.value is AiParseState.Error
            )
        }

    @Test
    fun `editor maps parsed medical card in EN and UK and lets user review and edit fields before save`() {
        var parseState by mutableStateOf<AiParseState>(AiParseState.Idle)
        var savedRecord: AnimalRecord? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 50.45,
                        initialLon = 30.52,
                        aiParseState = parseState,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = { parseState = AiParseState.Idle },
                        onSave = { rec, _, _, _ -> savedRecord = rec },
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // Emit AI parsed result (Ukrainian medical card)
        parseState = AiParseState.Success(
            ParsedMedicalCard(
                name = "Рея",
                species = AnimalSpecies.DOG,
                age = "4 роки",
                sex = AnimalSex.FEMALE,
                tagNumber = "UA-3301",
                healthNotes = "Забій задньої лапи",
                vaccinations = listOf("Сказ 2026"),
                urgentCareNeeded = true,
                summary = "Потрібен огляд ортопеда"
            )
        )
        composeTestRule.waitForIdle()

        // Parsed fields are auto-filled AND reviewable before saving (not auto-saved!)
        assertNull("AI parse must never auto-save before human review", savedRecord)
        composeTestRule.onNodeWithText(UkStrings.aiParsedSuccess).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Рея").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Сказ 2026").performScrollTo().assertIsDisplayed()

        // User reviews and edits the parsed name & age before tapping Save
        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("Рея (перевірено)")
        composeTestRule.onNodeWithTag("editor_age_input").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("editor_age_input").performScrollTo().performTextInput("4.5 роки")

        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertNotNull(savedRecord)
        assertEquals("Рея (перевірено)", savedRecord?.name)
        assertEquals(AnimalSpecies.DOG.name, savedRecord?.species)
        assertEquals(AnimalSex.FEMALE.name, savedRecord?.sex)
        assertEquals("4.5 роки", savedRecord?.age)
        assertEquals("UA-3301", savedRecord?.tagNumber)
        assertEquals("Забій задньої лапи", savedRecord?.healthNotes)
        assertEquals(listOf("Сказ 2026"), savedRecord?.vaccinations)
        assertEquals("Потрібен огляд ортопеда", savedRecord?.medicalCardSummary)
        assertTrue(savedRecord?.urgentAdoption == true)
    }

    @Test
    fun `editor maps English parsed medical card with optional fields omitted without overwriting existing data`() {
        var parseState by mutableStateOf<AiParseState>(AiParseState.Idle)
        var savedRecord: AnimalRecord? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 50.45,
                        initialLon = 30.52,
                        aiParseState = parseState,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = { parseState = AiParseState.Idle },
                        onSave = { rec, _, _, _ -> savedRecord = rec },
                        onBack = {}
                    )
                }
            }
        }

        // User enters name manually before parsing a card that omits the name
        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("Manual Name")
        composeTestRule.waitForIdle()

        parseState = AiParseState.Success(
            ParsedMedicalCard(
                name = "",
                species = AnimalSpecies.CAT,
                age = "",
                sex = AnimalSex.UNKNOWN,
                tagNumber = "EN-100",
                healthNotes = "Healthy coat",
                vaccinations = emptyList(),
                urgentCareNeeded = false,
                summary = "Routine checkup"
            )
        )
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertNotNull(savedRecord)
        assertEquals("Manual Name", savedRecord?.name)
        assertEquals(AnimalSpecies.CAT.name, savedRecord?.species)
        assertEquals("EN-100", savedRecord?.tagNumber)
        assertEquals("Healthy coat", savedRecord?.healthNotes)
    }

    @Test
    fun `executeWithTransientFallback switches to fallback model on high demand and retries transient errors`() =
        runTest(testDispatcher) {
            val highDemand = RuntimeException(
                "This model is currently experiencing high demand. Spikes in demand are usually temporary. Please try again later."
            )
            assertTrue(MedicalCardAiService.isTransientAiOverloadError(highDemand))
            assertFalse(
                MedicalCardAiService.isTransientAiOverloadMessage("Firebase App Check token is invalid.")
            )

            // 1. Primary busy -> succeeds transparently via fallback model
            var primaryAttempts = 0
            var fallbackAttempts = 0
            val fallbackResult = MedicalCardAiService.executeWithTransientFallback(
                primaryCall = {
                    primaryAttempts++
                    throw highDemand
                },
                fallbackCall = {
                    fallbackAttempts++
                    "parsed-from-fallback"
                },
                retryDelayMs = 0L
            )
            assertEquals("parsed-from-fallback", fallbackResult)
            assertEquals(1, primaryAttempts)
            assertEquals(1, fallbackAttempts)

            // 2. Primary busy + first fallback 503 -> retries fallback once and succeeds
            fallbackAttempts = 0
            val retriedResult = MedicalCardAiService.executeWithTransientFallback(
                primaryCall = { throw highDemand },
                fallbackCall = {
                    fallbackAttempts++
                    if (fallbackAttempts == 1) {
                        throw RuntimeException("503 Service Unavailable")
                    }
                    "parsed-after-retry"
                },
                retryDelayMs = 0L
            )
            assertEquals("parsed-after-retry", retriedResult)
            assertEquals(2, fallbackAttempts)

            // 3. Non-transient error (e.g. App Check) does NOT invoke fallback model
            fallbackAttempts = 0
            try {
                MedicalCardAiService.executeWithTransientFallback(
                    primaryCall = { throw IllegalStateException("Firebase App Check token is invalid.") },
                    fallbackCall = {
                        fallbackAttempts++
                        "should-not-run"
                    },
                    retryDelayMs = 0L
                )
                fail("Expected non-transient error to be rethrown immediately")
            } catch (e: IllegalStateException) {
                assertTrue(e.message!!.contains("App Check"))
                assertEquals(0, fallbackAttempts)
            }
        }
}
