package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserIdentity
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
import com.example.model.AnimalSortOption
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.SterilizationStatus
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.UserStatus
import com.example.model.formatVolunteerDisplay
import com.example.model.resolveSterilizationStatus
import com.example.model.syncSterilizationTags
import com.example.ui.theme.PawGuardTheme
import com.example.viewmodel.AnimalFilters
import com.example.viewmodel.PawGuardViewModel
import com.google.firebase.Timestamp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VolunteerSterilizationFilterTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val storesToClear = mutableListOf<ViewModelStore>()

    @After
    fun tearDown() {
        storesToClear.forEach { it.clear() }
        storesToClear.clear()
    }

    private fun createViewModel(
        repo: FakePawGuardRepository,
        uid: String,
        email: String,
        displayName: String,
        languagePrefs: FakeLanguagePreferences = FakeLanguagePreferences(AppLanguage.EN)
    ): PawGuardViewModel {
        val store = ViewModelStore()
        storesToClear += store
        val context: Context = ApplicationProvider.getApplicationContext()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return PawGuardViewModel(
                    repository = repo,
                    aiService = FakeMedicalCardAiService(),
                    connectivityMonitor = FakeConnectivitySource(initialOnline = true),
                    languagePreferences = languagePrefs,
                    currentUserId = uid,
                    appContext = context,
                    reportExporter = FakeReportExportContract(),
                    authIdentityProvider = FakeAuthIdentityProvider(
                        AuthUserIdentity(
                            uid = uid,
                            displayName = displayName,
                            email = email,
                            isEmailVerified = true
                        )
                    )
                ) as T
            }
        }
        return ViewModelProvider(store, factory)[PawGuardViewModel::class.java]
    }

    private fun seedMultiVolunteerDataset(): List<AnimalRecord> = listOf(
        // Legacy record: sterilizationStatus is null, but tags contains "sterilized" -> inferred STERILIZED
        AnimalRecord(
            id = "pet_alice_legacy",
            name = "Astra",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.ON_STREET.name,
            sex = AnimalSex.FEMALE.name,
            sterilizationStatus = null,
            tags = listOf("sterilized", "friendly"),
            latitude = 50.4501,
            longitude = 30.5234,
            locationLabel = "Podil Square",
            createdByUid = "uid_alice",
            createdByName = "Alice Rescuer",
            createdByEmail = "alice@pawguard.test",
            createdAt = Timestamp(1_760_000_100L, 0),
            updatedAt = Timestamp(1_760_000_100L, 0)
        ),
        AnimalRecord(
            id = "pet_alice_unknown",
            name = "Murchyk",
            species = AnimalSpecies.CAT.name,
            status = AnimalStatus.IN_FOSTER.name,
            sex = AnimalSex.MALE.name,
            sterilizationStatus = SterilizationStatus.UNKNOWN.wireValue,
            tags = listOf("shy"),
            latitude = 50.4540,
            longitude = 30.5280,
            locationLabel = "Obolon Ave",
            createdByUid = "uid_alice",
            createdByName = "Alice Rescuer",
            createdByEmail = "alice@pawguard.test",
            createdAt = Timestamp(1_760_000_200L, 0),
            updatedAt = Timestamp(1_760_000_200L, 0)
        ),
        AnimalRecord(
            id = "pet_zoe_not_steril",
            name = "Bim",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.IN_SHELTER.name,
            sex = AnimalSex.MALE.name,
            sterilizationStatus = SterilizationStatus.NOT_STERILIZED.wireValue,
            tags = listOf("collar"),
            latitude = 50.4450,
            longitude = 30.5180,
            locationLabel = "Pechersk Hill",
            createdByUid = "uid_zoe",
            createdByName = "Zoe Helper",
            createdByEmail = "zoe@pawguard.test",
            createdAt = Timestamp(1_760_000_300L, 0),
            updatedAt = Timestamp(1_760_000_300L, 0)
        )
    )

    @Test
    fun sterilizationInference_volunteerFormatting_andCombinedFilterSortEngineWork() {
        assertEquals(
            SterilizationStatus.STERILIZED,
            resolveSterilizationStatus(null, listOf("friendly", "Sterilized"))
        )
        assertEquals(
            SterilizationStatus.UNKNOWN,
            resolveSterilizationStatus(null, listOf("friendly"))
        )
        assertEquals(
            listOf("friendly"),
            syncSterilizationTags(listOf("friendly", "sterilized"), SterilizationStatus.NOT_STERILIZED)
        )

        assertEquals("Alice (alice@pawguard.test)", formatVolunteerDisplay("Alice", "alice@pawguard.test"))
        assertEquals("only@pawguard.test", formatVolunteerDisplay("", "only@pawguard.test"))
        assertEquals("Legacy Name", formatVolunteerDisplay("Legacy Name", ""))
        assertEquals("Rescuer", formatVolunteerDisplay("", ""))

        val pets = seedMultiVolunteerDataset()
        val options = PawGuardViewModel.extractVolunteerOptions(pets)
        assertEquals(listOf("uid_alice", "uid_zoe"), options.map { it.uid })
        assertEquals("Alice Rescuer (alice@pawguard.test)", options[0].formattedLabel)
        assertEquals(2, options[0].petCount)
        assertEquals(1, options[1].petCount)

        // Filter by sterilization = STERILIZED matches legacy tag record
        val sterilized = PawGuardViewModel.filterAndSortAnimals(
            pets,
            AnimalFilters(sterilizationStatus = SterilizationStatus.STERILIZED),
            currentUserId = "uid_alice"
        )
        assertEquals(listOf("pet_alice_legacy"), sterilized.map { it.id })

        // Combined: My Pets + Unknown sterilization
        val myUnknown = PawGuardViewModel.filterAndSortAnimals(
            pets,
            AnimalFilters(myPetsOnly = true, sterilizationStatus = SterilizationStatus.UNKNOWN),
            currentUserId = "uid_alice"
        )
        assertEquals(listOf("pet_alice_unknown"), myUnknown.map { it.id })

        // Partial email search
        val byEmail = PawGuardViewModel.filterAndSortAnimals(
            pets,
            AnimalFilters(volunteerQuery = "zoe@pawguard"),
            currentUserId = "uid_alice"
        )
        assertEquals(listOf("pet_zoe_not_steril"), byEmail.map { it.id })

        // Deterministic sort: Volunteer A-Z vs Z-A
        val asc = PawGuardViewModel.filterAndSortAnimals(
            pets,
            AnimalFilters(sortBy = AnimalSortOption.VOLUNTEER_ASC),
            currentUserId = "uid_alice"
        )
        assertEquals(listOf("pet_alice_unknown", "pet_alice_legacy", "pet_zoe_not_steril"), asc.map { it.id })

        val desc = PawGuardViewModel.filterAndSortAnimals(
            pets,
            AnimalFilters(sortBy = AnimalSortOption.VOLUNTEER_DESC),
            currentUserId = "uid_alice"
        )
        assertEquals(listOf("pet_zoe_not_steril", "pet_alice_unknown", "pet_alice_legacy"), desc.map { it.id })
    }

    @Test
    fun authenticatedShell_syncsVolunteerSterilizationSortAcrossListAndMapSheet() {
        val pets = seedMultiVolunteerDataset()
        val aliceProfile = UserProfile(
            id = "uid_alice",
            uid = "uid_alice",
            displayName = "Alice Rescuer",
            email = "alice@pawguard.test",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.APPROVED.wireValue
        )
        val repo = FakePawGuardRepository(
            actorUid = "uid_alice",
            actorName = "Alice Rescuer",
            initialProfile = aliceProfile,
            initialAnimals = pets
        )
        val languagePrefs = FakeLanguagePreferences(AppLanguage.EN)
        val viewModel = createViewModel(
            repo = repo,
            uid = "uid_alice",
            email = "alice@pawguard.test",
            displayName = "Alice Rescuer",
            languagePrefs = languagePrefs
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    PawGuardAuthenticatedShell(
                        currentUserId = "uid_alice",
                        languagePreferences = languagePrefs,
                        deepLinkAnimalId = null,
                        onDeepLinkConsumed = {},
                        viewModelOverride = viewModel
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // 1. Switch to Animals List -> verify volunteer Name (email) attribution & Showing 3 of 3
        composeTestRule.onNodeWithTag("nav_tab_animals").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("filter_results_count").assertTextContains("Showing 3 of 3")
        composeTestRule.onNodeWithTag("animals_lazy_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("animal_card_pet_alice_legacy"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("animal_card_volunteer_pet_alice_legacy", useUnmergedTree = true)
            .assertTextContains("Alice Rescuer (alice@pawguard.test)", substring = true)

        // 2. Open Volunteer Filter Sheet, search partial email for Zoe, and select Zoe
        composeTestRule.onNodeWithTag("volunteer_filter_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("volunteer_search_input").performTextInput("zoe@pawguard")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("volunteer_option_uid_zoe").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("filter_results_count").assertTextContains("Showing 1 of 3")
        composeTestRule.onNodeWithTag("animal_card_pet_zoe_not_steril").assertIsDisplayed()
        composeTestRule.onNodeWithTag("animal_card_pet_alice_legacy").assertDoesNotExist()

        // 3. Switch to Map tab -> exact filter persists & Collapsible Sorted Results Sheet shows only Bim
        composeTestRule.onNodeWithTag("nav_tab_map").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("filter_results_count").assertTextContains("Showing 1 of 3")
        composeTestRule.onNodeWithTag("map_results_sheet_toggle").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_result_item_pet_zoe_not_steril").assertIsDisplayed()
        composeTestRule.onNodeWithTag("map_result_item_pet_alice_legacy").assertDoesNotExist()

        // Tap sorted result item -> opens map_preview_card with sterilization badge
        composeTestRule.onNodeWithTag("map_result_item_pet_zoe_not_steril").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_preview_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("map_preview_close").performClick()
        composeTestRule.waitForIdle()

        // 4. Toggle My Pets + Sterilized directly on Map -> matches Alice's legacy sterilized pet
        composeTestRule.onNodeWithTag("my_pets_filter_chip").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sterilization_filter_sterilized").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("filter_results_count").assertTextContains("Showing 1 of 3")

        // Switch back to Animals List -> same single legacy sterilized pet is shown
        composeTestRule.onNodeWithTag("nav_tab_animals").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("animal_card_pet_alice_legacy").assertIsDisplayed()
        composeTestRule.onNodeWithTag("animal_card_pet_alice_unknown").assertDoesNotExist()
        composeTestRule.onNodeWithTag("animal_card_pet_zoe_not_steril").assertDoesNotExist()

        // 5. Clear filters and sort Volunteer Z-A -> Zoe's pet moves to index 0 in ViewModel state
        composeTestRule.onNodeWithTag("clear_filters_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sort_dropdown_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sort_option_volunteer_desc").performClick()
        composeTestRule.waitForIdle()
        assertEquals("pet_zoe_not_steril", viewModel.filteredAnimals.value.first().id)

        // 6. Trigger empty filter on Map and reset via banner clear_filters_button
        composeTestRule.onNodeWithTag("nav_tab_map").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_search_input").performTextInput("NoMatchingPetXYZ")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_empty_filter_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("clear_filters_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("filter_results_count").assertTextContains("Showing 3 of 3")
    }

    @Test
    fun pendingUser_hidesVolunteerSterilizationSortControlsAndExposesEmptyAvailableVolunteers() {
        val pendingProfile = UserProfile(
            id = "uid_pending",
            uid = "uid_pending",
            displayName = "Pending Applicant",
            email = "pending@pawguard.test",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.PENDING.wireValue
        )
        val repo = FakePawGuardRepository(
            actorUid = "uid_pending",
            actorName = "Pending Applicant",
            initialProfile = pendingProfile,
            initialAnimals = seedMultiVolunteerDataset()
        )
        val languagePrefs = FakeLanguagePreferences(AppLanguage.EN)
        val viewModel = createViewModel(
            repo = repo,
            uid = "uid_pending",
            email = "pending@pawguard.test",
            displayName = "Pending Applicant",
            languagePrefs = languagePrefs
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    PawGuardAuthenticatedShell(
                        currentUserId = "uid_pending",
                        languagePreferences = languagePrefs,
                        deepLinkAnimalId = null,
                        onDeepLinkConsumed = {},
                        viewModelOverride = viewModel
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        assertTrue(
            "Pending user must never receive other volunteers in availableVolunteers",
            viewModel.availableVolunteers.value.isEmpty()
        )
        composeTestRule.onNodeWithTag("volunteer_filter_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sterilization_filter_sterilized").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sort_dropdown_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("map_results_sheet").assertDoesNotExist()

        composeTestRule.onNodeWithTag("nav_tab_animals").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pending_animals_empty_state").assertIsDisplayed()
        composeTestRule.onNodeWithTag("volunteer_filter_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("my_pets_filter_chip").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sterilization_filter_sterilized").assertDoesNotExist()
    }

    @Test
    fun volunteerDirectory_includesApprovedVolunteersAndAdminsWithZeroPetsAndAdminHoldsVolunteerRole() {
        assertTrue("Admin role must also hold volunteer role", UserRole.ADMIN.hasVolunteerRole())
        assertTrue("Volunteer role holds volunteer role", UserRole.VOLUNTEER.hasVolunteerRole())
        assertTrue("Viewer role does not hold volunteer role", !UserRole.VIEWER.hasVolunteerRole())

        val admin1 = UserProfile(
            id = "u_admin_1",
            uid = "u_admin_1",
            displayName = "Nick Panko",
            email = "punkfranuk@gmail.com",
            role = UserRole.ADMIN.wireValue,
            status = UserStatus.APPROVED.wireValue
        )
        val admin2 = UserProfile(
            id = "u_admin_2",
            uid = "u_admin_2",
            displayName = "Nick Panko",
            email = "testtraveler23@gmail.com",
            role = UserRole.ADMIN.wireValue,
            status = UserStatus.APPROVED.wireValue
        )
        val olehVolunteer = UserProfile(
            id = "u_oleh",
            uid = "u_oleh",
            displayName = "Oleh Brylkovsky",
            email = "olehbr29@gmail.com",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.APPROVED.wireValue
        )
        val pendingUser = UserProfile(
            id = "u_pending",
            uid = "u_pending",
            displayName = "Pending Applicant",
            email = "pending@pawguard.test",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.PENDING.wireValue
        )
        val blockedUser = UserProfile(
            id = "u_blocked",
            uid = "u_blocked",
            displayName = "Blocked User",
            email = "blocked@pawguard.test",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.BLOCKED.wireValue
        )
        val viewerUser = UserProfile(
            id = "u_viewer",
            uid = "u_viewer",
            displayName = "Viewer Only",
            email = "viewer@pawguard.test",
            role = UserRole.VIEWER.wireValue,
            status = UserStatus.APPROVED.wireValue
        )

        val legacyAdminPet = AnimalRecord(
            id = "pet_legacy_admin",
            name = "Patron",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.ON_STREET.name,
            createdByUid = "u_admin_1",
            createdByName = "Nick Panko",
            createdByEmail = "",
            createdAt = Timestamp(1_760_000_500L, 0),
            updatedAt = Timestamp(1_760_000_500L, 0)
        )

        // Pure extractor: includes both admins & Oleh (0 pets), excludes pending/blocked/viewer
        val extracted = PawGuardViewModel.extractVolunteerOptions(
            allAnimals = listOf(legacyAdminPet),
            currentProfile = admin1,
            directoryUsers = listOf(admin1, admin2, olehVolunteer, pendingUser, blockedUser, viewerUser)
        )
        assertEquals(listOf("u_admin_1", "u_admin_2", "u_oleh"), extracted.map { it.uid })
        assertEquals("Nick Panko (punkfranuk@gmail.com)", extracted[0].formattedLabel)
        assertEquals(1, extracted[0].petCount)
        assertEquals("Nick Panko (testtraveler23@gmail.com)", extracted[1].formattedLabel)
        assertEquals(0, extracted[1].petCount)
        assertEquals("Oleh Brylkovsky (olehbr29@gmail.com)", extracted[2].formattedLabel)
        assertEquals(0, extracted[2].petCount)

        // ViewModel + Compose integration: searching "oleh" in Volunteer dropdown finds 0-pet volunteer Oleh
        val repo = FakePawGuardRepository(
            actorUid = "u_admin_1",
            actorName = "Nick Panko",
            initialProfile = admin1,
            initialAnimals = listOf(legacyAdminPet),
            initialUsers = listOf(admin1, admin2, olehVolunteer, pendingUser, blockedUser, viewerUser)
        )
        val languagePrefs = FakeLanguagePreferences(AppLanguage.EN)
        val viewModel = createViewModel(
            repo = repo,
            uid = "u_admin_1",
            email = "punkfranuk@gmail.com",
            displayName = "Nick Panko",
            languagePrefs = languagePrefs
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    PawGuardAuthenticatedShell(
                        currentUserId = "u_admin_1",
                        languagePreferences = languagePrefs,
                        deepLinkAnimalId = null,
                        onDeepLinkConsumed = {},
                        viewModelOverride = viewModel
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Navigate to Animals and open Volunteer filter sheet
        composeTestRule.onNodeWithTag("nav_tab_animals").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("volunteer_filter_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("volunteer_search_input").performTextInput("oleh")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("volunteer_option_u_oleh").assertIsDisplayed()

        // Dismiss sheet and verify Admin tab shows + Volunteer badge on Admin accounts
        composeTestRule.onNodeWithTag("volunteer_option_u_oleh").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_admin").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_dashboard_screen")
            .performScrollToNode(hasAnyDescendant(hasTestTag("admin_also_volunteer_badge_u_admin_1")))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_also_volunteer_badge_u_admin_1")
            .performScrollTo()
            .assertIsDisplayed()
    }
}

