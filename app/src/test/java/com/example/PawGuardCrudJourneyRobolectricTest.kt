package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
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
import com.example.data.DeepLinkParser
import com.example.fakes.FakeAuthIdentityProvider
import com.example.fakes.FakeConnectivitySource
import com.example.fakes.FakeLanguagePreferences
import com.example.fakes.FakeMedicalCardAiService
import com.example.fakes.FakePawGuardRepository
import com.example.fakes.FakeReportExportContract
import com.example.localization.AppLanguage
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.components.buildUrgentAnimalShareIntent
import com.example.ui.theme.PawGuardTheme
import com.example.viewmodel.PawGuardSubScreen
import com.example.viewmodel.PawGuardViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class PawGuardCrudJourneyRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val storesToClear = mutableListOf<ViewModelStore>()

    @After
    fun tearDown() {
        storesToClear.forEach { it.clear() }
        storesToClear.clear()
    }

    private fun buildTestViewModel(
        repo: FakePawGuardRepository,
        connectivity: FakeConnectivitySource = FakeConnectivitySource(true),
        languagePrefs: FakeLanguagePreferences = FakeLanguagePreferences(AppLanguage.EN),
        uid: String = "vol_journey"
    ): PawGuardViewModel {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ViewModelStore()
        storesToClear.add(store)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return PawGuardViewModel(
                    repository = repo,
                    aiService = FakeMedicalCardAiService(),
                    connectivityMonitor = connectivity,
                    languagePreferences = languagePrefs,
                    currentUserId = uid,
                    appContext = context,
                    authIdentityProvider = FakeAuthIdentityProvider(),
                    reportExporter = FakeReportExportContract()
                ) as T
            }
        }
        return ViewModelProvider(store, factory)[PawGuardViewModel::class.java]
    }

    @Test
    fun `end-to-end Compose CRUD journey across map, editor, detail, list, shelter status, share contract, failure path, and delete`() {
        val volunteerProfile = UserProfile(
            id = "vol_journey",
            uid = "vol_journey",
            displayName = "Olena Rescuer",
            email = "olena@example.com",
            role = UserRole.VOLUNTEER.wireValue,
            preferredLanguage = "en"
        )
        val repo = FakePawGuardRepository(
            actorUid = "vol_journey",
            actorName = "Olena Rescuer",
            initialProfile = volunteerProfile,
            initialAnimals = emptyList()
        )
        val langPrefs = FakeLanguagePreferences(AppLanguage.EN)
        val vm = buildTestViewModel(repo, languagePrefs = langPrefs)

        val capturedShareIntents = mutableListOf<Intent>()
        var shareShouldSucceed = true

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    PawGuardAuthenticatedShell(
                        currentUserId = "vol_journey",
                        languagePreferences = langPrefs,
                        deepLinkAnimalId = null,
                        onDeepLinkConsumed = {},
                        viewModelOverride = vm,
                        onShareAnimal = { animal, strings ->
                            capturedShareIntents.add(buildUrgentAnimalShareIntent(animal, strings))
                            shareShouldSucceed
                        }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // 1. Start on Rescue Map and open Editor via Map FAB
        composeTestRule.onNodeWithTag("rescue_map_canvas").assertIsDisplayed()
        composeTestRule.onNodeWithTag("map_add_animal_fab").performClick()
        composeTestRule.waitForIdle()

        // 2. Validation failure path: blank name blocks save and renders inline validation error
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(EnStrings.nameRequiredError).performScrollTo().assertIsDisplayed()
        assertTrue("Blank animal name must not persist", repo.currentAnimals().isEmpty())

        // 3. Fill required + optional fields and save
        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("Bim")
        composeTestRule.onNodeWithTag("editor_species_dog").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("editor_sex_male").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("editor_age_input").performScrollTo().performTextInput("3 years")
        composeTestRule.onNodeWithTag("editor_details_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_microchip_input").performScrollTo().performTextInput("UA-7788")
        composeTestRule.onNodeWithTag("editor_urgent_switch").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_urgent_reason_input")
            .performScrollTo()
            .performTextInput("Needs warm foster before frost")
        composeTestRule.onNodeWithTag("editor_location_label_input")
            .performScrollTo()
            .performTextInput("Podil Square, Kyiv")
        composeTestRule.onNodeWithTag("editor_health_input")
            .performScrollTo()
            .performTextInput("Limping on left paw, vaccinated")
        composeTestRule.onNodeWithTag("editor_vaccinations_input")
            .performScrollTo()
            .performTextInput("Rabies 2026-03")
        composeTestRule.onNodeWithTag("editor_add_vaccine_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Persistence failure path before succeeding: error surfaced, stays on Editor
        repo.nextCreateFailure = IllegalStateException("Temporary Firestore outage")
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue("Failed create must not add record", repo.currentAnimals().isEmpty())
        assertTrue("Editor must remain open after save failure", vm.subScreen.value is PawGuardSubScreen.Editor)

        // Retry save -> succeeds and opens Detail screen
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val savedAnimal = repo.currentAnimals().singleOrNull()
        assertNotNull("Animal must be persisted after retry", savedAnimal)
        val savedId = savedAnimal!!.id
        assertEquals("Bim", savedAnimal.name)
        assertEquals("UA-7788", savedAnimal.tagNumber)
        assertTrue(savedAnimal.urgentAdoption)
        assertEquals(listOf("Rabies 2026-03"), savedAnimal.vaccinations)

        // 4. Verify consistent visibility in Detail screen
        composeTestRule.onAllNodesWithText("Bim").onFirst().assertIsDisplayed()
        composeTestRule.onNodeWithText("Podil Square, Kyiv").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Limping on left paw, vaccinated").performScrollTo().assertIsDisplayed()

        // 5. Navigate back to Map -> verify pin exists consistently on Map
        composeTestRule.onNodeWithTag("detail_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_pin_$savedId", useUnmergedTree = true).assertIsDisplayed()

        // 6. Switch to Animals list tab -> verify animal card exists consistently in List
        composeTestRule.onNodeWithTag("nav_tab_animals").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("animal_card_$savedId").assertIsDisplayed()

        // Open Detail from List and edit fields
        composeTestRule.onNodeWithTag("animal_card_$savedId").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_edit_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("Bim Rescued")
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Bim Rescued", repo.currentAnimals().single().name)
        composeTestRule.onAllNodesWithText("Bim Rescued").onFirst().assertIsDisplayed()

        // 7. Change status to IN_SHELTER via Detail status dropdown + ShelterNameDialog
        composeTestRule.onNodeWithTag("detail_status_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_option_in_shelter").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("shelter_name_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dialog_shelter_name_input").performTextInput("Sirius Shelter")
        composeTestRule.onNodeWithTag("dialog_shelter_save_btn").performClick()
        composeTestRule.waitForIdle()

        assertEquals(AnimalStatus.IN_SHELTER.name, repo.currentAnimals().single().status)
        assertEquals("Sirius Shelter", repo.currentAnimals().single().shelterName)
        composeTestRule.onNodeWithText("${EnStrings.shelterLabelPrefix}: Sirius Shelter")
            .performScrollTo()
            .assertIsDisplayed()

        // 8. Verify urgent-adoption share intent payload (including shelterName, urgent header, reason, map URL)
        composeTestRule.onNodeWithTag("detail_share_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, capturedShareIntents.size)
        val shareIntent = capturedShareIntents.single()
        assertEquals(Intent.ACTION_SEND, shareIntent.action)
        assertEquals("text/plain", shareIntent.type)
        assertEquals("${EnStrings.appName}: Bim Rescued", shareIntent.getStringExtra(Intent.EXTRA_SUBJECT))
        val body = shareIntent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        assertTrue(body.contains(EnStrings.shareTemplateHeader))
        assertTrue(body.contains("Bim Rescued"))
        assertTrue(body.contains("Sirius Shelter"))
        assertTrue(body.contains("Needs warm foster before frost"))
        assertTrue(body.contains("https://maps.google.com/?q="))

        // Verify failure feedback path when share handler returns false
        shareShouldSucceed = false
        composeTestRule.onNodeWithTag("detail_share_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, capturedShareIntents.size)

        // Change status away from IN_SHELTER -> opens FosterInfoDialog, saves foster contact, and clears shelterName
        composeTestRule.onNodeWithTag("detail_status_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_option_in_foster").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("foster_info_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dialog_foster_name_input").performTextInput("Iryna Melnyk")
        composeTestRule.onNodeWithTag("dialog_foster_phone_input").performTextInput("+380509876543")
        composeTestRule.onNodeWithTag("dialog_foster_save_btn").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AnimalStatus.IN_FOSTER.name, repo.currentAnimals().single().status)
        assertEquals("", repo.currentAnimals().single().shelterName)
        assertEquals("Iryna Melnyk", repo.currentAnimals().single().fosterName)
        assertEquals("+380509876543", repo.currentAnimals().single().fosterPhone)

        // 9. Physical delete is admin-only; volunteer soft-archives via overflow menu and card leaves Detail, List, and Map
        composeTestRule.onNodeWithTag("detail_delete_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("detail_more_menu_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_mark_duplicate_action").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_duplicate_confirm_btn").performClick()
        composeTestRule.waitForIdle()

        assertTrue("Animal must be soft-archived in repository", repo.currentAnimals().single().isArchived)
        assertEquals(PawGuardSubScreen.None, vm.subScreen.value)
        composeTestRule.onNodeWithTag("animal_card_$savedId").assertDoesNotExist()

        composeTestRule.onNodeWithTag("nav_tab_map").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_pin_$savedId", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `unauthenticated launch preserves deep link until sign-in and resolves once animals load`() {
        val targetAnimal = AnimalRecord(
            id = "anm_deeplink_77",
            name = "Sharik",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.ON_STREET.name,
            age = "2 years",
            sex = AnimalSex.MALE.name,
            locationLabel = "Kharkiv Center",
            latitude = 49.9935,
            longitude = 36.2304,
            createdByUid = "vol_dl",
            createdByName = "Olena"
        )
        val repo = FakePawGuardRepository(
            actorUid = "vol_dl",
            initialProfile = UserProfile(
                id = "vol_dl",
                uid = "vol_dl",
                displayName = "Olena",
                email = "olena@example.com",
                role = UserRole.VOLUNTEER.wireValue
            ),
            initialAnimals = null // Start loading after sign-in
        )
        val langPrefs = FakeLanguagePreferences(AppLanguage.EN)
        val vm = buildTestViewModel(repo, languagePrefs = langPrefs, uid = "vol_dl")

        val launchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("pawguard://animal/anm_deeplink_77"))
        var currentUserId by mutableStateOf<String?>(null)
        var pendingDeepLink by mutableStateOf(DeepLinkParser.extractAnimalId(launchIntent))

        composeTestRule.setContent {
            PawGuardTheme {
                PawGuardSessionGate(
                    currentUserId = currentUserId,
                    language = AppLanguage.EN,
                    languagePreferences = langPrefs,
                    deepLinkAnimalId = pendingDeepLink,
                    onDeepLinkConsumed = { pendingDeepLink = null },
                    onLanguageChange = {},
                    onAuthSuccess = { currentUserId = "vol_dl" },
                    authContentOverride = {
                        Button(
                            onClick = { currentUserId = "vol_dl" },
                            modifier = Modifier.testTag("test_auth_sign_in_btn")
                        ) {
                            Text("Sign in")
                        }
                    },
                    viewModelProvider = { vm }
                )
            }
        }

        composeTestRule.waitForIdle()
        // Before sign-in: auth gate shown and deep link is NOT consumed yet
        composeTestRule.onNodeWithTag("test_auth_sign_in_btn").assertIsDisplayed()
        assertEquals("anm_deeplink_77", pendingDeepLink)

        // User signs in -> shell mounts, consumes deep link into ViewModel pending state while loading
        composeTestRule.onNodeWithTag("test_auth_sign_in_btn").performClick()
        composeTestRule.waitForIdle()
        assertNull("Deep link should be handed off to ViewModel after sign-in", pendingDeepLink)
        assertEquals("anm_deeplink_77", vm.pendingDeepLinkAnimalId.value)

        // Animals arrive -> automatically navigates to Detail screen for Sharik
        repo.emitAnimals(listOf(targetAnimal))
        composeTestRule.waitForIdle()

        assertNull(vm.pendingDeepLinkAnimalId.value)
        assertEquals(PawGuardSubScreen.Detail("anm_deeplink_77"), vm.subScreen.value)
        composeTestRule.onAllNodesWithText("Sharik").onFirst().assertIsDisplayed()
        composeTestRule.onNodeWithText("Kharkiv Center").performScrollTo().assertIsDisplayed()
    }
}
