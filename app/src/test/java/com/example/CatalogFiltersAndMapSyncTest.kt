package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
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
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.RescueMapScreen
import com.example.ui.theme.PawGuardTheme
import com.example.viewmodel.AnimalFilters
import com.example.viewmodel.PawGuardTab
import com.example.viewmodel.PawGuardViewModel
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Comprehensive Android Compose UI Robolectric suite implementing the PawGuard QA Specification:
 * - VOL-01..VOL-05: Composite Name (email), homonym disambiguation, missing-name/legacy fallback,
 *   case-insensitive partial domain search (@ukr.net), and My Pets toggle.
 * - SRT-01..SRT-03: Alphabetical volunteer A-Z / Z-A sorting, combined sterilization + sort,
 *   and Map results sheet immediate reorder.
 * - STR-01..STR-03: All/Sterilized/Not Sterilized/Unknown modes, unknown exclusion, and live edit
 *   transition from Not Sterilized -> Sterilized.
 * - SYN-01..SYN-05: Bidirectional List <-> Map sync, zero-match empty state & reset, and
 *   ViewModel state retention across recomposition/configuration changes.
 * - SEC-FILT-01, PND-05, ADM-04, BLK-03: Pending blind-drop zero subscription/leak, live admin
 *   approval catalog unlock, direct pending-to-blocked transition, and blocked deep-link guard.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CatalogFiltersAndMapSyncTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val storesToClear = mutableListOf<ViewModelStore>()

    @After
    fun tearDown() {
        storesToClear.forEach { it.clear() }
        storesToClear.clear()
    }

    private val volunteerIvan1 = UserProfile(
        id = "vol-ivan-1",
        uid = "vol-ivan-1",
        email = "ivan.koval@gmail.com",
        displayName = "Ivan Petrenko",
        role = UserRole.VOLUNTEER.wireValue,
        status = UserStatus.APPROVED.wireValue
    )

    private val volunteerIvan2 = UserProfile(
        id = "vol-ivan-2",
        uid = "vol-ivan-2",
        email = "ivan.second@ukr.net",
        displayName = "Ivan Petrenko",
        role = UserRole.VOLUNTEER.wireValue,
        status = UserStatus.APPROVED.wireValue
    )

    private val volunteerNoName = UserProfile(
        id = "vol-noname-3",
        uid = "vol-noname-3",
        email = "noname.vol@gmail.com",
        displayName = "",
        role = UserRole.VOLUNTEER.wireValue,
        status = UserStatus.APPROVED.wireValue
    )

    private val volunteerAnna = UserProfile(
        id = "vol-anna-4",
        uid = "vol-anna-4",
        email = "anna.b@gmail.com",
        displayName = "Anna Boyko",
        role = UserRole.VOLUNTEER.wireValue,
        status = UserStatus.APPROVED.wireValue
    )

    private fun seedQaSpecDataset(): List<AnimalRecord> = listOf(
        AnimalRecord(
            id = "pet_ivan1",
            name = "Homonym Rex",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.ON_STREET.name,
            sex = AnimalSex.MALE.name,
            sterilizationStatus = SterilizationStatus.STERILIZED.wireValue,
            tags = listOf("sterilized", "friendly"),
            latitude = 50.4510,
            longitude = 30.5210,
            locationLabel = "Podil Square",
            createdByUid = volunteerIvan1.uid,
            createdByName = volunteerIvan1.displayName,
            createdByEmail = volunteerIvan1.email,
            createdAt = Timestamp(1_760_000_500L, 0),
            updatedAt = Timestamp(1_760_000_500L, 0)
        ),
        AnimalRecord(
            id = "pet_ivan2",
            name = "Homonym Bim",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.IN_SHELTER.name,
            sex = AnimalSex.MALE.name,
            sterilizationStatus = SterilizationStatus.NOT_STERILIZED.wireValue,
            tags = listOf("collar"),
            latitude = 50.4560,
            longitude = 30.5290,
            locationLabel = "Obolon Park",
            createdByUid = volunteerIvan2.uid,
            createdByName = volunteerIvan2.displayName,
            createdByEmail = volunteerIvan2.email,
            createdAt = Timestamp(1_760_000_400L, 0),
            updatedAt = Timestamp(1_760_000_400L, 0)
        ),
        AnimalRecord(
            id = "pet_noname",
            name = "NoName Murchyk",
            species = AnimalSpecies.CAT.name,
            status = AnimalStatus.IN_FOSTER.name,
            sex = AnimalSex.FEMALE.name,
            sterilizationStatus = SterilizationStatus.STERILIZED.wireValue,
            tags = listOf("sterilized"),
            latitude = 50.4430,
            longitude = 30.5150,
            locationLabel = "Pechersk Yard",
            createdByUid = volunteerNoName.uid,
            createdByName = "",
            createdByEmail = volunteerNoName.email,
            createdAt = Timestamp(1_760_000_300L, 0),
            updatedAt = Timestamp(1_760_000_300L, 0)
        ),
        AnimalRecord(
            id = "pet_anna",
            name = "Anna Bella",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.ON_STREET.name,
            sex = AnimalSex.FEMALE.name,
            sterilizationStatus = SterilizationStatus.STERILIZED.wireValue,
            tags = listOf("sterilized"),
            latitude = 50.4610,
            longitude = 30.5330,
            locationLabel = "Lukianivka St",
            createdByUid = volunteerAnna.uid,
            createdByName = volunteerAnna.displayName,
            createdByEmail = volunteerAnna.email,
            createdAt = Timestamp(1_760_000_200L, 0),
            updatedAt = Timestamp(1_760_000_200L, 0)
        ),
        // Legacy pet lacking sterilizationStatus and lacking both author name & email
        AnimalRecord(
            id = "pet_legacy_unknown",
            name = "Legacy Stray",
            species = AnimalSpecies.CAT.name,
            status = AnimalStatus.ON_STREET.name,
            sex = AnimalSex.UNKNOWN.name,
            sterilizationStatus = null,
            tags = listOf("shy"),
            latitude = 50.4390,
            longitude = 30.5110,
            locationLabel = "Old Courtyard",
            createdByUid = "legacy_uid",
            createdByName = "",
            createdByEmail = "",
            createdAt = Timestamp(1_760_000_100L, 0),
            updatedAt = Timestamp(1_760_000_100L, 0)
        )
    )

    private fun createViewModel(
        repo: FakePawGuardRepository,
        user: UserProfile,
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
                    currentUserId = user.uid,
                    appContext = context,
                    reportExporter = FakeReportExportContract(),
                    authIdentityProvider = FakeAuthIdentityProvider(
                        AuthUserIdentity(
                            uid = user.uid,
                            displayName = user.displayName,
                            email = user.email,
                            isEmailVerified = true
                        )
                    )
                ) as T
            }
        }
        return ViewModelProvider(store, factory)[PawGuardViewModel::class.java]
    }

    @Test
    fun vol01_to_vol05_homonymsFallbackPartialSearchAndMyPetsSyncAcrossListAndMap() {
        val repo = FakePawGuardRepository(
            actorUid = volunteerIvan1.uid,
            actorName = volunteerIvan1.displayName,
            initialProfile = volunteerIvan1,
            initialAnimals = seedQaSpecDataset()
        )
        val languagePrefs = FakeLanguagePreferences(AppLanguage.EN)
        val viewModel = createViewModel(repo, volunteerIvan1, languagePrefs)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    PawGuardAuthenticatedShell(
                        currentUserId = volunteerIvan1.uid,
                        languagePreferences = languagePrefs,
                        deepLinkAnimalId = null,
                        onDeepLinkConsumed = {},
                        viewModelOverride = viewModel
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_animals").performClick()
        composeTestRule.waitForIdle()

        // VOL-01: Composite Name (email) on card
        composeTestRule.onNodeWithTag("filter_results_count").assertTextContains("Showing 5 of 5")
        composeTestRule.onNodeWithTag("animal_card_volunteer_pet_ivan1", useUnmergedTree = true)
            .assertTextContains("Ivan Petrenko (ivan.koval@gmail.com)", substring = true)

        // VOL-03: Missing displayName displays email only; legacy missing metadata displays fallback cleanly
        composeTestRule.onNodeWithTag("animals_lazy_list")
            .performScrollToNode(hasTestTag("animal_card_pet_noname"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("animal_card_volunteer_pet_noname", useUnmergedTree = true)
            .assertTextContains("noname.vol@gmail.com", substring = true)

        composeTestRule.onNodeWithTag("animals_lazy_list")
            .performScrollToNode(hasTestTag("animal_card_pet_legacy_unknown"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("animal_card_pet_legacy_unknown").assertIsDisplayed()

        // VOL-02: Homonym disambiguation — two distinct "Ivan Petrenko" entries distinguished by uid & email
        composeTestRule.onNodeWithTag("volunteer_filter_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("volunteer_search_input").performTextInput("ivan petrenko")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("volunteer_option_vol-ivan-1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("volunteer_option_vol-ivan-2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("volunteer_option_vol-ivan-1").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("pet_ivan1"), viewModel.filteredAnimals.value.map { it.id })
        composeTestRule.onNodeWithTag("animal_card_pet_ivan1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("animal_card_pet_ivan2").assertDoesNotExist()

        // VOL-04: Case-insensitive partial email domain search ("@UKR.NET" -> matches only vol-ivan-2)
        composeTestRule.onNodeWithTag("volunteer_filter_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("volunteer_search_input").performTextClearance()
        composeTestRule.onNodeWithTag("volunteer_search_input").performTextInput("@UKR.NET")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("volunteer_option_vol-ivan-2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("volunteer_option_vol-ivan-1").assertDoesNotExist()
        composeTestRule.onNodeWithTag("volunteer_option_vol-ivan-2").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("pet_ivan2"), viewModel.filteredAnimals.value.map { it.id })

        // VOL-05: Quick "My Pets" toggle filters both List & Map down to current user's uid (vol-ivan-1)
        composeTestRule.onNodeWithTag("my_pets_filter_chip").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("pet_ivan1"), viewModel.filteredAnimals.value.map { it.id })

        composeTestRule.onNodeWithTag("nav_tab_map").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("filter_results_count").assertTextContains("Showing 1 of 5")
        composeTestRule.onNodeWithTag("map_results_sheet_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_result_item_pet_ivan1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("map_result_item_pet_ivan2").assertDoesNotExist()
    }

    @Test
    fun srt01_to_srt03_alphabeticalVolunteerSortCombinedWithSterilizationAndMapSheetReorder() {
        val repo = FakePawGuardRepository(
            actorUid = volunteerIvan1.uid,
            actorName = volunteerIvan1.displayName,
            initialProfile = volunteerIvan1,
            initialAnimals = seedQaSpecDataset()
        )
        val languagePrefs = FakeLanguagePreferences(AppLanguage.EN)
        val viewModel = createViewModel(repo, volunteerIvan1, languagePrefs)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    PawGuardAuthenticatedShell(
                        currentUserId = volunteerIvan1.uid,
                        languagePreferences = languagePrefs,
                        deepLinkAnimalId = null,
                        onDeepLinkConsumed = {},
                        viewModelOverride = viewModel
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_animals").performClick()
        composeTestRule.waitForIdle()

        // SRT-01 & SRT-02: Activate Sterilized filter + switch Volunteer A-Z / Z-A
        composeTestRule.onNodeWithTag("sterilization_filter_sterilized").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sort_dropdown_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sort_option_volunteer_asc").performClick()
        composeTestRule.waitForIdle()

        // Only the 3 sterilized pets remain, sorted A-Z: Anna Boyko -> Ivan Petrenko -> noname.vol@gmail.com
        assertEquals(
            listOf("pet_anna", "pet_ivan1", "pet_noname"),
            viewModel.filteredAnimals.value.map { it.id }
        )

        composeTestRule.onNodeWithTag("sort_dropdown_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sort_option_volunteer_desc").performClick()
        composeTestRule.waitForIdle()
        assertEquals(
            listOf("pet_noname", "pet_ivan1", "pet_anna"),
            viewModel.filteredAnimals.value.map { it.id }
        )

        // SRT-03: In Map view, change volunteer sort order -> synchronized map results sheet updates immediately
        composeTestRule.onNodeWithTag("nav_tab_map").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_results_sheet_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_result_item_pet_noname").assertIsDisplayed()
        // Collapse sheet so top filter strip is unobstructed on compact viewport, switch sort, then re-expand
        composeTestRule.onNodeWithTag("map_results_sheet_toggle").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("sort_dropdown_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sort_option_volunteer_asc").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("map_results_sheet_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_result_item_pet_anna").assertIsDisplayed()

        assertEquals(
            listOf("pet_anna", "pet_ivan1", "pet_noname"),
            viewModel.filteredAnimals.value.map { it.id }
        )
        assertEquals(SterilizationStatus.STERILIZED, viewModel.filters.value.sterilizationStatus)
    }

    @Test
    fun str01_to_str03_sterilizationFiltersLegacyUnknownAndLiveEditUpdate() {
        // Sign in as volunteerIvan2 so they have permission to edit pet_ivan2
        val repo = FakePawGuardRepository(
            actorUid = volunteerIvan2.uid,
            actorName = volunteerIvan2.displayName,
            initialProfile = volunteerIvan2,
            initialAnimals = seedQaSpecDataset()
        )
        val languagePrefs = FakeLanguagePreferences(AppLanguage.EN)
        val viewModel = createViewModel(repo, volunteerIvan2, languagePrefs)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    PawGuardAuthenticatedShell(
                        currentUserId = volunteerIvan2.uid,
                        languagePreferences = languagePrefs,
                        deepLinkAnimalId = null,
                        onDeepLinkConsumed = {},
                        viewModelOverride = viewModel
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_animals").performClick()
        composeTestRule.waitForIdle()

        // STR-01 & STR-02: All (5) -> Sterilized (3, excludes unknown) -> Not Sterilized (1, excludes unknown) -> Unknown (1)
        assertEquals(5, viewModel.filteredAnimals.value.size)

        composeTestRule.onNodeWithTag("sterilization_filter_sterilized").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(3, viewModel.filteredAnimals.value.size)
        assertFalse(viewModel.filteredAnimals.value.any { it.id == "pet_legacy_unknown" })

        composeTestRule.onNodeWithTag("sterilization_filter_unknown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("pet_legacy_unknown"), viewModel.filteredAnimals.value.map { it.id })

        composeTestRule.onNodeWithTag("sterilization_filter_not_sterilized").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("pet_ivan2"), viewModel.filteredAnimals.value.map { it.id })

        // STR-03: With "Not Sterilized" active, edit pet_ivan2 to "Sterilized" and save -> disappears immediately from Not Sterilized
        composeTestRule.onNodeWithTag("animal_card_pet_ivan2").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_edit_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_sterilization_sterilized").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Navigate back from detail view to Animals List
        composeTestRule.onNodeWithTag("detail_back_button").performClick()
        composeTestRule.waitForIdle()

        // pet_ivan2 is gone from "Not Sterilized" -> empty state shown
        assertTrue(viewModel.filteredAnimals.value.isEmpty())
        composeTestRule.onNodeWithTag("animals_empty_state").assertIsDisplayed()

        // Switch to "Sterilized" -> pet_ivan2 now appears immediately!
        composeTestRule.onNodeWithTag("sterilization_filter_sterilized").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(viewModel.filteredAnimals.value.any { it.id == "pet_ivan2" })
    }

    @Test
    fun syn01_to_syn05_zeroMatchResetAndStatePersistenceAcrossRecomposition() {
        val repo = FakePawGuardRepository(
            actorUid = volunteerIvan1.uid,
            actorName = volunteerIvan1.displayName,
            initialProfile = volunteerIvan1,
            initialAnimals = seedQaSpecDataset()
        )
        val languagePrefs = FakeLanguagePreferences(AppLanguage.EN)
        val viewModel = createViewModel(repo, volunteerIvan1, languagePrefs)
        var orientationEpoch by mutableIntStateOf(0)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    // Keyed recomposition simulates Activity recreation / rotation while retaining ViewModel
                    androidx.compose.runtime.key(orientationEpoch) {
                        PawGuardAuthenticatedShell(
                            currentUserId = volunteerIvan1.uid,
                            languagePreferences = languagePrefs,
                            deepLinkAnimalId = null,
                            onDeepLinkConsumed = {},
                            viewModelOverride = viewModel
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_animals").performClick()
        composeTestRule.waitForIdle()

        // Activate volunteer + sterilization + sort filters, then switch to Map (SYN-01)
        viewModel.setSterilizationFilter(SterilizationStatus.STERILIZED)
        viewModel.setSortOption(AnimalSortOption.VOLUNTEER_DESC)
        composeTestRule.onNodeWithTag("nav_tab_map").performClick()
        composeTestRule.waitForIdle()

        // SYN-05: Trigger full shell recomposition (simulating screen rotation) -> filters, sort, and Map tab persist
        orientationEpoch++
        composeTestRule.waitForIdle()
        assertEquals(PawGuardTab.MAP, viewModel.currentTab.value)
        assertEquals(SterilizationStatus.STERILIZED, viewModel.filters.value.sterilizationStatus)
        assertEquals(AnimalSortOption.VOLUNTEER_DESC, viewModel.filters.value.sortBy)
        composeTestRule.onNodeWithTag("filter_results_count").assertTextContains("Showing 3 of 5")

        // SYN-04: Zero-match filter on both Map & List -> Reset restores all 5 records
        composeTestRule.onNodeWithTag("map_search_input").performTextInput("ZeroMatchPet999")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_empty_filter_banner").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_animals").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("animals_empty_state").assertIsDisplayed()
        composeTestRule.onNodeWithTag("clear_filters_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("filter_results_count").assertTextContains("Showing 5 of 5")
    }

    @Test
    fun secFilt01_pnd05_blk03_adm04_pendingUnlockBlockedDeepLinkAndDirectPendingBlock() {
        val pendingProfile = UserProfile(
            id = "vol-pending-qa",
            uid = "vol-pending-qa",
            email = "pending.qa@pawguard.test",
            displayName = "Pending QA Volunteer",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.PENDING.wireValue
        )
        val repo = FakePawGuardRepository(
            actorUid = pendingProfile.uid,
            actorName = pendingProfile.displayName,
            initialProfile = pendingProfile,
            initialAnimals = seedQaSpecDataset()
        )
        val languagePrefs = FakeLanguagePreferences(AppLanguage.EN)
        val viewModel = createViewModel(repo, pendingProfile, languagePrefs)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    PawGuardAuthenticatedShell(
                        currentUserId = pendingProfile.uid,
                        languagePreferences = languagePrefs,
                        deepLinkAnimalId = "pet_ivan1",
                        onDeepLinkConsumed = {},
                        viewModelOverride = viewModel
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // SEC-FILT-01 & PND-02: Pending user never subscribes to /animals and gets empty volunteers
        assertEquals(0, repo.observeAnimalsSubscriptions)
        assertTrue(viewModel.availableVolunteers.value.isEmpty())
        composeTestRule.onNodeWithTag("volunteer_filter_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("map_results_sheet").assertDoesNotExist()

        // PND-05: Admin approves volunteer live -> pending banner disappears and all 5 pets unlock
        repo.setUserProfile(pendingProfile.copy(status = UserStatus.APPROVED.wireValue))
        composeTestRule.waitForIdle()
        assertTrue(repo.observeAnimalsSubscriptions >= 1)
        assertEquals(5, viewModel.filteredAnimals.value.size)

        // BLK-02 & BLK-03: Live block revokes session & blocks deep-link access to pet_ivan1
        repo.setUserProfile(
            pendingProfile.copy(
                status = UserStatus.BLOCKED.wireValue,
                blockReason = "Blocked during QA audit"
            )
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("blocked_account_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("animal_detail_screen").assertDoesNotExist()

        // ADM-04: Direct pending -> blocked transition via repository moderation API (without passing through approved)
        val pendingSpammer = UserProfile(
            id = "vol-spam-pending",
            uid = "vol-spam-pending",
            email = "spam.pending@pawguard.test",
            displayName = "Pending Spammer",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.PENDING.wireValue
        )
        repo.setUserProfile(pendingSpammer)
        runBlocking {
            val blockResult = repo.blockUser(
                targetUser = pendingSpammer,
                reason = "Direct pending block",
                actorRole = UserRole.ADMIN,
                isOnline = true
            )
            assertTrue(blockResult.isSuccess)
        }
        val updatedSpammer = runBlocking {
            repo.observeUserProfile(pendingSpammer.uid).first()
        }
        assertEquals(UserStatus.BLOCKED.wireValue, updatedSpammer?.status)
    }

    @Test
    fun adm04_adminDashboardDirectBlockOnPendingVolunteerCard() {
        val admin = UserProfile(
            id = "uid_admin",
            uid = "uid_admin",
            email = "punkfranuk@gmail.com",
            displayName = "Founder Admin",
            role = UserRole.ADMIN.wireValue,
            status = UserStatus.APPROVED.wireValue
        )
        val pendingTarget = UserProfile(
            id = "uid_pending_direct",
            uid = "uid_pending_direct",
            email = "pending.direct@pawguard.test",
            displayName = "Direct Block Target",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.PENDING.wireValue
        )
        var blockedUid: String? = null
        var blockedReason: String? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AdminDashboardScreen(
                        animals = emptyList(),
                        users = listOf(admin, pendingTarget),
                        activityLogs = emptyList(),
                        currentUserRole = UserRole.ADMIN,
                        currentUserId = admin.uid,
                        isExporting = false,
                        onUpdateUserRole = { _, _ -> },
                        onExportPdf = {},
                        onExportCsv = {},
                        onApproveUser = {},
                        onBlockUser = { user, reason ->
                            blockedUid = user.uid
                            blockedReason = reason
                        },
                        onUnblockUser = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_dashboard_screen")
            .performScrollToNode(hasTestTag("admin_user_directory_section"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_user_filter_pending").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_block_user_uid_pending_direct").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("block_reason_input").performTextInput("Direct pending spam")
        composeTestRule.onNodeWithTag("confirm_block_user_btn").performClick()
        composeTestRule.waitForIdle()

        assertEquals("uid_pending_direct", blockedUid)
        assertEquals("Direct pending spam", blockedReason)
    }

    @Test
    fun mapOverlay_noOverlapWithZoomControlsAndCollapsibleFilterTray() {
        val animals = seedQaSpecDataset()

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    Box(modifier = Modifier.size(width = 412.dp, height = 700.dp)) {
                        RescueMapScreen(
                            animals = animals,
                            filters = AnimalFilters(),
                            userRole = UserRole.VOLUNTEER,
                            onStatusFilterChange = {},
                            onToggleUrgentOnly = {},
                            onUpdateAnimalStatus = { _, _ -> },
                            onOpenAnimalDetail = {},
                            onAddAnimalAtLocation = { _, _ -> },
                            onShowMessage = {},
                            totalAnimalsCount = animals.size
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        val expandedOverlayBounds = composeTestRule.onNodeWithTag("map_search_overlay").getUnclippedBoundsInRoot()
        val zoomInBounds = composeTestRule.onNodeWithTag("map_zoom_in").getUnclippedBoundsInRoot()
        val myLocationBounds = composeTestRule.onNodeWithTag("map_my_location").getUnclippedBoundsInRoot()
        val addFabBounds = composeTestRule.onNodeWithTag("map_add_animal_fab").getUnclippedBoundsInRoot()

        // Search overlay stays strictly above zoom controls with generous breathing room
        assertTrue(
            "Expected map_search_overlay bottom (${expandedOverlayBounds.bottom}) <= map_zoom_in top (${zoomInBounds.top})",
            expandedOverlayBounds.bottom <= zoomInBounds.top
        )
        // GPS control stays strictly above the Add-Pet FAB
        assertTrue(
            "Expected map_my_location bottom (${myLocationBounds.bottom}) <= map_add_animal_fab top (${addFabBounds.top})",
            myLocationBounds.bottom <= addFabBounds.top
        )

        // Collapse filter tray via 1-tap toggle -> overlay height shrinks substantially
        val expandedHeight = expandedOverlayBounds.bottom - expandedOverlayBounds.top
        composeTestRule.onNodeWithTag("map_filters_toggle_btn").performClick()
        composeTestRule.waitForIdle()

        val collapsedOverlayBounds = composeTestRule.onNodeWithTag("map_search_overlay").getUnclippedBoundsInRoot()
        val collapsedHeight = collapsedOverlayBounds.bottom - collapsedOverlayBounds.top
        assertTrue(
            "Expected collapsed search modal height ($collapsedHeight) < expanded height ($expandedHeight)",
            collapsedHeight < expandedHeight
        )
    }
}
