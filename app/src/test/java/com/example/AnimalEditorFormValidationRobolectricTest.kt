package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.firebase.FirebaseEmulatorConfig
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.MAX_ANIMAL_TAGS
import com.example.ui.screens.AnimalEditorScreen
import com.example.ui.theme.PawGuardTheme
import com.example.viewmodel.AiParseState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fast, isolated Robolectric JVM UI test suite for [AnimalEditorScreen] form validation,
 * conditional fields, button states, error banners, and [FirebaseEmulatorConfig] release guards.
 *
 * Uses mocked Compose state exclusively — zero Firebase or network calls.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnimalEditorFormValidationRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @After
    fun tearDown() {
        FirebaseEmulatorConfig.resetForTest()
    }

    @Test
    fun blankAndWhitespaceName_showsInlineError_blocksSave_andClearsOnTyping() {
        var savedRecord: AnimalRecord? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 50.4501,
                        initialLon = 30.5234,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { rec, _, _, _ -> savedRecord = rec },
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("animal_editor_view").assertIsDisplayed()

        // 1. Submit empty form -> editor_name_error renders and onSave is never invoked
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertNull("Empty name must block save callback", savedRecord)
        composeTestRule.onNodeWithTag("editor_name_error")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains(EnStrings.nameRequiredError)

        // 2. Typing whitespace clears the error, but submitting whitespace re-triggers validation
        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("   ")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_name_error").assertDoesNotExist()

        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertNull("Whitespace-only name must block save callback", savedRecord)
        composeTestRule.onNodeWithTag("editor_name_error").performScrollTo().assertIsDisplayed()

        // 3. Entering a valid name clears the error and submits a trimmed AnimalRecord
        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("  Lucky  ")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_name_error").assertDoesNotExist()

        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertNotNull("Valid name must invoke onSave", savedRecord)
        assertEquals("Lucky", savedRecord?.name)
    }

    @Test
    fun conditionalFields_savingState_andTopLevelSaveErrorBanner_behaveCorrectly() {
        var isSaving by mutableStateOf(false)
        var saveError by mutableStateOf<String?>(null)
        var savedRecord: AnimalRecord? = null
        var cancelClicked = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 50.4501,
                        initialLon = 30.5234,
                        aiParseState = AiParseState.Idle,
                        isSaving = isSaving,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { rec, _, _, _ -> savedRecord = rec },
                        onBack = { cancelClicked = true },
                        saveError = saveError
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // Shelter & urgent reason inputs are hidden by default
        composeTestRule.onNodeWithTag("editor_shelter_name_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("editor_urgent_reason_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("editor_form_error").assertDoesNotExist()

        // Selecting IN_SHELTER reveals shelter name input
        composeTestRule.onNodeWithTag("editor_status_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_option_in_shelter").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_shelter_name_input")
            .performScrollTo()
            .assertIsDisplayed()
            .performTextInput("Sirius Rescue Center")

        // Toggling urgent switch reveals urgent reason input
        composeTestRule.onNodeWithTag("editor_urgent_switch").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_urgent_reason_input")
            .performScrollTo()
            .assertIsDisplayed()
            .performTextInput("Needs immediate foster")

        // Top-level save error banner renders when saveError state is populated
        saveError = "Firestore write rejected: permission-denied"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_form_error")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("permission-denied", substring = true)

        // While isSaving = true, Save button is disabled and ignores clicks
        isSaving = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_save_button")
            .performScrollTo()
            .assertIsNotEnabled()

        // Re-enabling save allows valid submission
        isSaving = false
        saveError = null
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().assertIsEnabled()

        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("Patron")
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Patron", savedRecord?.name)
        assertEquals(AnimalStatus.IN_SHELTER.name, savedRecord?.status)
        assertEquals("Sirius Rescue Center", savedRecord?.shelterName)
        assertTrue(savedRecord?.urgentAdoption == true)
        assertEquals("Needs immediate foster", savedRecord?.urgentReason)

        // Cancel button fires onBack cleanly
        composeTestRule.onNodeWithTag("editor_cancel_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(cancelClicked)
    }

    @Test
    fun distinctMicrochipAndCustomTags_enforceMaxTagLimitAndPersistCleanPayload() {
        val prefilledTags = (1..MAX_ANIMAL_TAGS).map { "tag$it" }
        val existingWithMaxTags = AnimalRecord(
            id = "anm_max_tags",
            name = "MaxTagDog",
            species = AnimalSpecies.DOG.name,
            sex = AnimalSex.MALE.name,
            tags = prefilledTags
        )
        var savedRecord: AnimalRecord? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = existingWithMaxTags,
                        existingMedia = emptyList(),
                        initialLat = 50.4501,
                        initialLon = 30.5234,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { rec, _, _, _ -> savedRecord = rec },
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // 1. Microchip input is completely independent from custom tags (inside collapsible Details)
        composeTestRule.onNodeWithTag("editor_details_toggle")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_microchip_input")
            .performScrollTo()
            .performTextInput("MC-998877")

        // 2. At 15/15 tags, editor_add_tag_button stays disabled even after typing in custom tag input
        composeTestRule.onNodeWithTag("editor_custom_tag_input")
            .performScrollTo()
            .performTextInput("overflow")
        composeTestRule.onNodeWithTag("editor_add_tag_button")
            .performScrollTo()
            .assertIsNotEnabled()

        // Tapping a preset tag chip at max capacity shows editor_tag_error
        composeTestRule.onNodeWithTag("editor_preset_tag_friendly")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_tag_error")
            .performScrollTo()
            .assertIsDisplayed()

        // Removing one tag unlocks adding a new tag and clears the error
        composeTestRule.onNodeWithTag("editor_tag_chip_tag15")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_tag_error").assertDoesNotExist()
        composeTestRule.onNodeWithTag("editor_add_tag_button")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("editor_tag_chip_overflow").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertNotNull(savedRecord)
        assertEquals("MC-998877", savedRecord?.tagNumber)
        assertEquals(MAX_ANIMAL_TAGS, savedRecord?.tags?.size)
        assertTrue(savedRecord?.tags?.contains("overflow") == true)
    }

    @Test
    fun firebaseEmulatorConfig_strictlyRejectsReleaseBuildsAndDefaultsToAndroidHost10022() {
        // Release builds must NEVER enable emulator mode regardless of build or intent flags
        assertFalse(
            FirebaseEmulatorConfig.shouldEnableEmulator(
                isDebugBuild = false,
                buildFlag = true,
                intentFlag = true
            )
        )
        // Debug builds require explicit build flag OR launch intent extra
        assertFalse(
            FirebaseEmulatorConfig.shouldEnableEmulator(
                isDebugBuild = true,
                buildFlag = false,
                intentFlag = false
            )
        )
        assertTrue(
            FirebaseEmulatorConfig.shouldEnableEmulator(
                isDebugBuild = true,
                buildFlag = true,
                intentFlag = false
            )
        )
        assertTrue(
            FirebaseEmulatorConfig.shouldEnableEmulator(
                isDebugBuild = true,
                buildFlag = false,
                intentFlag = true
            )
        )

        // Default Android emulator host resolves to 10.0.2.2 (host loopback from AVD)
        assertEquals("10.0.2.2", FirebaseEmulatorConfig.DEFAULT_ANDROID_EMULATOR_HOST)
        assertEquals(9099, FirebaseEmulatorConfig.AUTH_EMULATOR_PORT)
        assertEquals(8085, FirebaseEmulatorConfig.FIRESTORE_EMULATOR_PORT)
        assertEquals(
            "10.0.2.2",
            FirebaseEmulatorConfig.resolveHost(intentHost = null, buildHost = null)
        )
        assertEquals(
            "10.0.2.2",
            FirebaseEmulatorConfig.resolveHost(intentHost = "  ", buildHost = "")
        )
        assertEquals(
            "192.168.1.50",
            FirebaseEmulatorConfig.resolveHost(intentHost = "192.168.1.50", buildHost = "10.0.2.2")
        )
    }

    @Test
    fun firebaseEmulatorConfig_authConnectionFailureIsRethrownAndLeavesModeInactive() {
        val failure = IllegalStateException("Auth emulator connection failed")
        var firestoreConnected = false

        val thrown = runCatching {
            FirebaseEmulatorConfig.configureEmulatorConnections(
                connectAuth = { throw failure },
                connectFirestore = { firestoreConnected = true }
            )
        }.exceptionOrNull()

        assertSame(failure, thrown)
        assertFalse(firestoreConnected)
        assertFalse(FirebaseEmulatorConfig.isEmulatorModeActive)
    }

    @Test
    fun firebaseEmulatorConfig_firestoreConnectionFailureIsRethrownAndLeavesModeInactive() {
        val failure = IllegalStateException("Firestore emulator connection failed")
        var authConnected = false

        val thrown = runCatching {
            FirebaseEmulatorConfig.configureEmulatorConnections(
                connectAuth = { authConnected = true },
                connectFirestore = { throw failure }
            )
        }.exceptionOrNull()

        assertSame(failure, thrown)
        assertTrue(authConnected)
        assertFalse(FirebaseEmulatorConfig.isEmulatorModeActive)
    }

    @Test
    fun firebaseEmulatorConfig_activatesOnlyAfterBothConnectionsSucceed() {
        FirebaseEmulatorConfig.configureEmulatorConnections(
            connectAuth = {},
            connectFirestore = {}
        )

        assertTrue(FirebaseEmulatorConfig.isEmulatorModeActive)
    }

    @Test
    fun editorScreen_collaborativePhotoAndLegacyCoverDelete_andSaveErrorBackButton() {
        val otherVolAnimal = AnimalRecord(
            id = "anm_collab_1",
            name = "Buddy",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.ON_STREET.name,
            createdByUid = "vol_owner",
            coverPhotoBase64 = "LEGACY_COVER_BASE64",
            photoCount = 1
        )
        var savedRecord: AnimalRecord? = null
        var backInvoked = false
        var saveError by mutableStateOf<String?>(null)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = otherVolAnimal,
                        existingMedia = emptyList(),
                        initialLat = 50.4501,
                        initialLon = 30.5234,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        currentUserId = "vol_collaborator",
                        userRole = com.example.model.UserRole.VOLUNTEER,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { rec, _, _, _ -> savedRecord = rec },
                        onBack = { backInvoked = true },
                        saveError = saveError
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // Collaborator volunteer sees removable legacy cover photo at top section
        composeTestRule.onNodeWithTag("editor_remove_existing_photo_0")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        // Saving clears coverPhotoBase64 cleanly
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertNotNull(savedRecord)
        assertNull("Removing legacy cover must clear coverPhotoBase64", savedRecord?.coverPhotoBase64)

        // When saveError occurs, error banner displays Back button that returns to previous page
        saveError = EnStrings.savePermissionDeniedError
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_form_error")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains(EnStrings.savePermissionDeniedError, substring = true)
        composeTestRule.onNodeWithTag("editor_error_back_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        assertTrue("Back button in error banner must invoke onBack", backInvoked)
    }
}
