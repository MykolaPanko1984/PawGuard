package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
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
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.MAX_ANIMAL_TAGS
import com.example.model.MAX_TAG_LENGTH
import com.example.model.MAX_UPDATE_HISTORY_ENTRIES
import com.example.model.RECORD_HISTORY_ACTION_CREATED
import com.example.model.RECORD_HISTORY_ACTION_STATUS_CHANGED
import com.example.model.RECORD_HISTORY_ACTION_UPDATED
import com.example.model.RecordDateEntry
import com.example.model.RecordTimelineKind
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.buildNextUpdateHistory
import com.example.model.buildRecordTimeline
import com.example.model.normalizeSingleTag
import com.example.model.parseTagInputBatch
import com.example.model.sanitizeAnimalTags
import com.example.ui.screens.AnimalDetailScreen
import com.example.ui.theme.PawGuardTheme
import com.example.viewmodel.PawGuardSubScreen
import com.example.viewmodel.PawGuardTab
import com.example.viewmodel.PawGuardViewModel
import com.example.viewmodel.SearchScope
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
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
class PawGuardTagsSearchHistoryTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val storesToClear = mutableListOf<ViewModelStore>()

    @After
    fun tearDown() {
        storesToClear.forEach { it.clear() }
        storesToClear.clear()
    }

    private fun buildViewModel(
        repo: FakePawGuardRepository,
        connectivity: FakeConnectivitySource = FakeConnectivitySource(true),
        languagePrefs: FakeLanguagePreferences = FakeLanguagePreferences(AppLanguage.EN),
        uid: String = "vol_tsh"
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

    private fun volunteerProfile(uid: String = "vol_tsh", name: String = "Olena K.") = UserProfile(
        id = uid,
        uid = uid,
        displayName = name,
        email = "$uid@example.com",
        role = UserRole.VOLUNTEER.wireValue,
        preferredLanguage = "en"
    )

    // =========================================================================
    // 1. Pure Model Unit Tests: Tags, Update History, and Timeline Builder
    // =========================================================================

    @Test
    fun `tag sanitization trims, strips hash, deduplicates case-insensitively, and enforces caps`() {
        assertEquals("Friendly", normalizeSingleTag("  ##Friendly   "))
        assertEquals("", normalizeSingleTag("  ###  "))
        assertEquals(MAX_TAG_LENGTH, normalizeSingleTag("A".repeat(60)).length)

        assertEquals(
            listOf("Friendly", "needsVet", "Sterilized"),
            sanitizeAnimalTags(parseTagInputBatch("#Friendly, needsVet; , #Sterilized, FRIENDLY"))
        )

        val twentyTags = (1..20).map { "Tag$it" }
        val sanitized = sanitizeAnimalTags(twentyTags)
        assertEquals(MAX_ANIMAL_TAGS, sanitized.size)
        assertEquals("Tag1", sanitized.first())
        assertEquals("Tag15", sanitized.last())
    }

    @Test
    fun `buildNextUpdateHistory archives createdAt on first edit and prior updatedAt on subsequent edits`() {
        val t1 = Timestamp(1_770_000_000L, 0)
        val t2 = Timestamp(1_770_003_600L, 0)
        val t3 = Timestamp(1_770_007_200L, 0)

        val created = AnimalRecord(
            id = "anm_h1",
            name = "Patron",
            createdByUid = "vol_1",
            createdByName = "Olena",
            createdAt = t1,
            updatedAt = t1
        )

        // First edit archives creation timestamp as CREATED
        val historyAfterEdit1 = buildNextUpdateHistory(
            existing = created,
            fallbackActorUid = "vol_1",
            fallbackActorName = "Olena"
        )
        assertEquals(1, historyAfterEdit1.size)
        assertEquals(t1, historyAfterEdit1.single().timestamp)
        assertEquals("Olena", historyAfterEdit1.single().updatedByName)
        assertEquals(RECORD_HISTORY_ACTION_CREATED, historyAfterEdit1.single().action)

        // Second edit archives t2 as UPDATED
        val afterEdit1 = created.copy(
            updatedByUid = "vol_2",
            updatedByName = "Taras",
            updatedAt = t2,
            updateHistory = historyAfterEdit1
        )
        val historyAfterEdit2 = buildNextUpdateHistory(
            existing = afterEdit1,
            fallbackActorUid = "vol_2",
            fallbackActorName = "Taras"
        )
        assertEquals(2, historyAfterEdit2.size)
        assertEquals(t1, historyAfterEdit2[0].timestamp)
        assertEquals(t2, historyAfterEdit2[1].timestamp)
        assertEquals("Taras", historyAfterEdit2[1].updatedByName)
        assertEquals(RECORD_HISTORY_ACTION_UPDATED, historyAfterEdit2[1].action)

        // Third edit archives t3 while preserving all prior dates
        val afterEdit2 = afterEdit1.copy(
            updatedByUid = "adm_1",
            updatedByName = "Admin Maryna",
            updatedAt = t3,
            updateHistory = historyAfterEdit2
        )
        val historyAfterEdit3 = buildNextUpdateHistory(
            existing = afterEdit2,
            fallbackActorUid = "adm_1",
            fallbackActorName = "Admin Maryna"
        )
        assertEquals(3, historyAfterEdit3.size)
        assertEquals(listOf(t1, t2, t3), historyAfterEdit3.map { it.timestamp })
    }

    @Test
    fun `buildNextUpdateHistory caps archived entries at MAX_UPDATE_HISTORY_ENTRIES`() {
        val existingEntries = (1..MAX_UPDATE_HISTORY_ENTRIES).map { idx ->
            RecordDateEntry(
                timestamp = Timestamp(1_770_000_000L + idx * 60L, 0),
                updatedByUid = "u1",
                updatedByName = "Vol",
                action = RECORD_HISTORY_ACTION_UPDATED
            )
        }
        val animal = AnimalRecord(
            id = "anm_cap",
            name = "Max",
            createdAt = Timestamp(1_770_000_000L, 0),
            updatedAt = Timestamp(1_770_999_999L, 0),
            updatedByUid = "u2",
            updatedByName = "Admin",
            updateHistory = existingEntries
        )

        val next = buildNextUpdateHistory(
            existing = animal,
            fallbackActorUid = "u2",
            fallbackActorName = "Admin"
        )
        assertEquals(MAX_UPDATE_HISTORY_ENTRIES, next.size)
        assertEquals(Timestamp(1_770_999_999L, 0), next.last().timestamp)
    }

    @Test
    fun `buildRecordTimeline returns reverse-chronological nodes for created, updated, and legacy records`() {
        val t1 = Timestamp(1_770_000_000L, 0)
        val t2 = Timestamp(1_770_003_600L, 0)
        val t3 = Timestamp(1_770_007_200L, 0)

        // Newly created record -> single CREATED node
        val brandNew = AnimalRecord(
            id = "a1",
            name = "Luna",
            createdByName = "Olena",
            createdAt = t1,
            updatedAt = t1
        )
        val brandNewNodes = buildRecordTimeline(brandNew)
        assertEquals(1, brandNewNodes.size)
        assertEquals(RecordTimelineKind.CREATED, brandNewNodes.single().kind)
        assertEquals("Olena", brandNewNodes.single().actorName)

        // Multi-edited record -> Latest (t3) -> Previous (t2) -> Created (t1)
        val edited = brandNew.copy(
            updatedByName = "Maryna",
            updatedAt = t3,
            updateHistory = listOf(
                RecordDateEntry(t1, "u1", "Olena", RECORD_HISTORY_ACTION_CREATED),
                RecordDateEntry(t2, "u2", "Taras", RECORD_HISTORY_ACTION_UPDATED)
            )
        )
        val editedNodes = buildRecordTimeline(edited)
        assertEquals(3, editedNodes.size)
        assertEquals(RecordTimelineKind.LATEST_UPDATE, editedNodes[0].kind)
        assertEquals(t3, editedNodes[0].timestamp)
        assertEquals("Maryna", editedNodes[0].actorName)
        assertEquals(RecordTimelineKind.PREVIOUS_UPDATE, editedNodes[1].kind)
        assertEquals(t2, editedNodes[1].timestamp)
        assertEquals("Taras", editedNodes[1].actorName)
        assertEquals(RecordTimelineKind.CREATED, editedNodes[2].kind)
        assertEquals(t1, editedNodes[2].timestamp)
        assertEquals("Olena", editedNodes[2].actorName)

        // Legacy record (no updateHistory, distinct createdAt and updatedAt) -> Latest + Created
        val legacy = AnimalRecord(
            id = "a_legacy",
            name = "Barsik",
            createdByName = "Olena",
            updatedByName = "Taras",
            createdAt = t1,
            updatedAt = t2,
            updateHistory = emptyList()
        )
        val legacyNodes = buildRecordTimeline(legacy)
        assertEquals(2, legacyNodes.size)
        assertEquals(RecordTimelineKind.LATEST_UPDATE, legacyNodes[0].kind)
        assertEquals(RecordTimelineKind.CREATED, legacyNodes[1].kind)
    }

    // =========================================================================
    // 2. ViewModel Tests: Unified Search (Tag / Name / Location) & Auto Dates
    // =========================================================================

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `unified search filters by tag, microchip id, name, location, multi-token, and selectedTag`() {
        val testDispatcher = StandardTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        try {
            runTest(testDispatcher) {
                val patron = AnimalRecord(
                    id = "anm_1",
                    name = "Patron",
                    species = AnimalSpecies.DOG.name,
                    status = AnimalStatus.ON_STREET.name,
                    tagNumber = "UA-9001",
                    tags = listOf("Friendly", "Sterilized", "UrgentVet"),
                    locationLabel = "Shevchenka Ave 14, Kyiv",
                    latitude = 50.4450,
                    longitude = 30.5120,
                    createdByUid = "vol_tsh"
                )
                val murka = AnimalRecord(
                    id = "anm_2",
                    name = "Murka",
                    species = AnimalSpecies.CAT.name,
                    status = AnimalStatus.IN_SHELTER.name,
                    shelterName = "Sirius Shelter",
                    tagNumber = "CAT-442",
                    tags = listOf("Friendly", "Shy"),
                    locationLabel = "Podil Square, Kyiv",
                    latitude = 50.4640,
                    longitude = 30.5190,
                    createdByUid = "vol_tsh"
                )
                val rex = AnimalRecord(
                    id = "anm_3",
                    name = "Rex",
                    species = AnimalSpecies.DOG.name,
                    status = AnimalStatus.IN_FOSTER.name,
                    tagNumber = "DOG-777",
                    tags = listOf("Vaccinated"),
                    locationLabel = "Rynok Square, Lviv",
                    latitude = 49.8419,
                    longitude = 24.0315,
                    createdByUid = "vol_tsh"
                )

                val repo = FakePawGuardRepository(
                    actorUid = "vol_tsh",
                    initialProfile = volunteerProfile(),
                    initialAnimals = listOf(patron, murka, rex)
                )
                val vm = buildViewModel(repo)
                val unconfined = UnconfinedTestDispatcher(testScheduler)
                backgroundScope.launch(unconfined) { vm.animalsState.collect {} }
                backgroundScope.launch(unconfined) { vm.filteredAnimals.collect {} }
                backgroundScope.launch(unconfined) { vm.availableTags.collect {} }
                advanceUntilIdle()

                assertEquals(3, vm.filteredAnimals.value.size)

                // Popular tags sorted by frequency ("Friendly" appears twice)
                assertEquals("Friendly", vm.availableTags.value.first())

                // TAG scope matches custom tag with or without leading '#'
                vm.setSearchScope(SearchScope.TAG)
                vm.setSearchQuery("#urgentvet")
                advanceUntilIdle()
                assertEquals(listOf("anm_1"), vm.filteredAnimals.value.map { it.id })

                // TAG scope also matches microchip / ear tag ID
                vm.setSearchQuery("CAT-442")
                advanceUntilIdle()
                assertEquals(listOf("anm_2"), vm.filteredAnimals.value.map { it.id })

                // TAG scope does NOT match location street
                vm.setSearchQuery("Shevchenka")
                advanceUntilIdle()
                assertEquals(emptyList<String>(), vm.filteredAnimals.value.map { it.id })

                // LOCATION scope matches street, shelterName, and coordinates
                vm.setSearchScope(SearchScope.LOCATION)
                vm.setSearchQuery("Shevchenka")
                advanceUntilIdle()
                assertEquals(listOf("anm_1"), vm.filteredAnimals.value.map { it.id })

                vm.setSearchQuery("Sirius")
                advanceUntilIdle()
                assertEquals(listOf("anm_2"), vm.filteredAnimals.value.map { it.id })

                vm.setSearchQuery("49.8419")
                advanceUntilIdle()
                assertEquals(listOf("anm_3"), vm.filteredAnimals.value.map { it.id })

                // NAME scope matches only pet name
                vm.setSearchScope(SearchScope.NAME)
                vm.setSearchQuery("Murka")
                advanceUntilIdle()
                assertEquals(listOf("anm_2"), vm.filteredAnimals.value.map { it.id })
                vm.setSearchQuery("Lviv")
                advanceUntilIdle()
                assertEquals(emptyList<String>(), vm.filteredAnimals.value.map { it.id })

                // ALL scope supports multi-token cross-field queries ("Patron Shevchenka" & "Sirius #shy")
                vm.setSearchScope(SearchScope.ALL)
                vm.setSearchQuery("Patron Shevchenka")
                advanceUntilIdle()
                assertEquals(listOf("anm_1"), vm.filteredAnimals.value.map { it.id })

                vm.setSearchQuery("Sirius #shy")
                advanceUntilIdle()
                assertEquals(listOf("anm_2"), vm.filteredAnimals.value.map { it.id })

                // Selected tag chip intersects with text query
                vm.setSearchQuery("Kyiv")
                vm.setSelectedTag("Shy")
                advanceUntilIdle()
                assertEquals(listOf("anm_2"), vm.filteredAnimals.value.map { it.id })

                // clearAllFilters resets query, scope, and selectedTag
                vm.clearAllFilters()
                advanceUntilIdle()
                assertEquals(3, vm.filteredAnimals.value.size)
                assertEquals(SearchScope.ALL, vm.filters.value.searchScope)
                assertNull(vm.filters.value.selectedTag)

                // openAnimalsFilteredByTag switches tab, closes Detail, sets selectedTag
                vm.openDetail("anm_1")
                vm.openAnimalsFilteredByTag("Vaccinated")
                advanceUntilIdle()
                assertEquals(PawGuardTab.ANIMALS, vm.currentTab.value)
                assertEquals(PawGuardSubScreen.None, vm.subScreen.value)
                assertEquals("Vaccinated", vm.filters.value.selectedTag)
                assertEquals(listOf("anm_3"), vm.filteredAnimals.value.map { it.id })
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `create, edit, and quick status change preserve createdAt and archive every previous update date`() {
        val testDispatcher = StandardTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        try {
            runTest(testDispatcher) {
                var tickSeconds = 1_770_000_000L
                val repo = FakePawGuardRepository(
                    actorUid = "vol_tsh",
                    actorName = "Olena K.",
                    initialProfile = volunteerProfile(),
                    initialAnimals = emptyList()
                ).apply {
                    nowProvider = {
                        tickSeconds += 3600L
                        Timestamp(tickSeconds, 0)
                    }
                }
                val vm = buildViewModel(repo)
                val unconfined = UnconfinedTestDispatcher(testScheduler)
                backgroundScope.launch(unconfined) { vm.animalsState.collect {} }
                backgroundScope.launch(unconfined) { vm.filteredAnimals.collect {} }
                backgroundScope.launch(unconfined) { vm.currentUserRole.collect {} }
                backgroundScope.launch(unconfined) { vm.userProfile.collect {} }
                advanceUntilIdle()

                // Verify volunteer role loaded so saveAnimal/updateStatus pass RBAC
                assertEquals(UserRole.VOLUNTEER, vm.currentUserRole.value)

                // 1. Create animal with custom tags -> t1 = 1_770_003_600
                var savedId: String? = null
                vm.saveAnimal(
                    existingAnimal = null,
                    updatedRecord = AnimalRecord(
                        name = "Bim",
                        species = AnimalSpecies.DOG.name,
                        status = AnimalStatus.ON_STREET.name,
                        tags = listOf("#Friendly", "NeedsVet", "friendly"),
                        locationLabel = "Khreshchatyk 1"
                    ),
                    newMediaDrafts = emptyList(),
                    existingPhotoCount = 0,
                    existingVideoCount = 0
                ) { savedId = it }
                advanceUntilIdle()

                val created = vm.filteredAnimals.value.single()
                assertNotNull(savedId)
                val originalCreatedAt = created.createdAt
                assertNotNull(originalCreatedAt)
                assertEquals(originalCreatedAt, created.updatedAt)
                assertTrue(created.updateHistory.isEmpty())
                assertEquals(listOf("Friendly", "NeedsVet"), created.tags)

                // 2. Edit animal (even with blank audit fields on updatedRecord, ViewModel preserves existingAnimal metadata)
                vm.saveAnimal(
                    existingAnimal = created,
                    updatedRecord = AnimalRecord(
                        id = created.id,
                        name = "Bim Updated",
                        species = AnimalSpecies.DOG.name,
                        status = AnimalStatus.ON_STREET.name,
                        tags = listOf("Friendly", "Sterilized"),
                        locationLabel = "Khreshchatyk 10"
                    ),
                    newMediaDrafts = emptyList(),
                    existingPhotoCount = 0,
                    existingVideoCount = 0
                ) {}
                advanceUntilIdle()

                val afterEdit = vm.filteredAnimals.value.single()
                assertEquals("Bim Updated", afterEdit.name)
                assertEquals(originalCreatedAt, afterEdit.createdAt)
                assertTrue(afterEdit.updatedAt!!.seconds > originalCreatedAt!!.seconds)
                assertEquals(1, afterEdit.updateHistory.size)
                assertEquals(originalCreatedAt, afterEdit.updateHistory[0].timestamp)
                assertEquals(RECORD_HISTORY_ACTION_CREATED, afterEdit.updateHistory[0].action)
                assertEquals(listOf("Friendly", "Sterilized"), afterEdit.tags)

                val editTimestamp = afterEdit.updatedAt

                // 3. Quick status transition -> archives editTimestamp and advances updatedAt
                vm.updateStatus(afterEdit, AnimalStatus.IN_SHELTER, "Sirius Shelter")
                advanceUntilIdle()

                val afterStatus = vm.filteredAnimals.value.single()
                assertEquals(AnimalStatus.IN_SHELTER.name, afterStatus.status)
                assertEquals(originalCreatedAt, afterStatus.createdAt)
                assertTrue(afterStatus.updatedAt!!.seconds > editTimestamp.seconds)
                assertEquals(2, afterStatus.updateHistory.size)
                assertEquals(originalCreatedAt, afterStatus.updateHistory[0].timestamp)
                assertEquals(editTimestamp, afterStatus.updateHistory[1].timestamp)
                assertEquals(RECORD_HISTORY_ACTION_UPDATED, afterStatus.updateHistory[1].action)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    // =========================================================================
    // 3. Compose Robolectric UI Tests: Editor Tags, Map+List Search, Detail Timeline
    // =========================================================================

    @Test
    fun `compose journey adds custom and preset tags, verifies search across map and list, and displays date timeline`() {
        var clockSec = 1_770_100_000L
        val existingCat = AnimalRecord(
            id = "anm_cat_1",
            name = "Murchyk",
            species = AnimalSpecies.CAT.name,
            status = AnimalStatus.IN_SHELTER.name,
            shelterName = "Warm Paws",
            tagNumber = "CAT-01",
            tags = listOf("Shy"),
            locationLabel = "Podil Street 5",
            latitude = 50.4640,
            longitude = 30.5190,
            createdByUid = "vol_tsh",
            createdByName = "Olena K.",
            createdAt = Timestamp(1_770_050_000L, 0),
            updatedAt = Timestamp(1_770_050_000L, 0)
        )
        val repo = FakePawGuardRepository(
            actorUid = "vol_tsh",
            actorName = "Olena K.",
            initialProfile = volunteerProfile(),
            initialAnimals = listOf(existingCat)
        ).apply {
            nowProvider = {
                clockSec += 3600L
                Timestamp(clockSec, 0)
            }
        }
        val langPrefs = FakeLanguagePreferences(AppLanguage.EN)
        val vm = buildViewModel(repo, languagePrefs = langPrefs)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    PawGuardAuthenticatedShell(
                        currentUserId = "vol_tsh",
                        languagePreferences = langPrefs,
                        deepLinkAnimalId = null,
                        onDeepLinkConsumed = {},
                        viewModelOverride = vm
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // 1. Open Editor from Rescue Map and add custom + preset tags
        composeTestRule.onNodeWithTag("map_add_animal_fab").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("Patron")
        composeTestRule.onNodeWithTag("editor_location_label_input").performScrollTo().performTextInput("Shevchenka 22")

        // Add custom tag via text field + Add button
        composeTestRule.onNodeWithTag("editor_custom_tag_input").performScrollTo().performTextInput("HeroDog")
        composeTestRule.onNodeWithTag("editor_add_tag_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_tag_chip_herodog").performScrollTo().assertIsDisplayed()

        // Duplicate tag shows inline error
        composeTestRule.onNodeWithTag("editor_custom_tag_input").performScrollTo().performTextInput("herodog")
        composeTestRule.onNodeWithTag("editor_add_tag_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_tag_error").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("editor_custom_tag_input").performScrollTo().performTextClearance()

        // Tap a preset quick-add tag chip ("Friendly")
        composeTestRule.onNodeWithTag("editor_preset_tag_friendly").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_tag_chip_friendly").performScrollTo().assertIsDisplayed()

        // Save new animal
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val createdPatron = repo.currentAnimals().first { it.name == "Patron" }
        assertEquals(listOf("HeroDog", "friendly"), createdPatron.tags)

        // 2. Detail screen renders custom tags & Created timeline node
        composeTestRule.onNodeWithTag("detail_tags_section").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_tag_chip_herodog").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_history_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_history_created").performScrollTo().assertIsDisplayed()

        // 3. Edit animal so a previous update timestamp is archived, then check Detail timeline
        composeTestRule.onNodeWithTag("detail_edit_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_health_input").performScrollTo().performTextInput("Healthy and active")
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("detail_history_latest").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_history_created").performScrollTo().assertIsDisplayed()

        // 4. Tap #HeroDog tag chip on Detail -> jumps to Animals List filtered to Patron only
        composeTestRule.onNodeWithTag("detail_tag_chip_herodog").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("animal_card_${createdPatron.id}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("animal_card_${existingCat.id}").assertDoesNotExist()
        composeTestRule.onNodeWithTag("animal_card_tags_${createdPatron.id}", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("animal_card_date_${createdPatron.id}", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

        // 5. Switch to Rescue Map -> same filter is active (Patron visible, Murchyk filtered out)
        composeTestRule.onNodeWithTag("nav_tab_map").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_pin_${createdPatron.id}", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("map_pin_${existingCat.id}", useUnmergedTree = true).assertDoesNotExist()

        // Search on Map with Location scope that matches nothing -> shows reset banner, clear restores both
        composeTestRule.onNodeWithTag("map_search_scope_location").performClick()
        composeTestRule.onNodeWithTag("map_search_input").performTextInput("NonexistentStreet999")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_empty_filter_banner").assertIsDisplayed()

        composeTestRule.onNodeWithTag("clear_filters_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_pin_${createdPatron.id}", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("map_pin_${existingCat.id}", useUnmergedTree = true).assertIsDisplayed()

        // Search by location street on Map -> filters Map and syncs to Animals List
        composeTestRule.onNodeWithTag("map_search_scope_location").performClick()
        composeTestRule.onNodeWithTag("map_search_input").performTextInput("Podil")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_pin_${existingCat.id}", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("map_pin_${createdPatron.id}", useUnmergedTree = true).assertDoesNotExist()

        composeTestRule.onNodeWithTag("nav_tab_animals").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("animal_card_${existingCat.id}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("animal_card_${createdPatron.id}").assertDoesNotExist()
    }

    @Test
    fun `detail screen record history card collapses long update timelines and expands on click`() {
        val base = 1_770_000_000L
        val animalWithManyUpdates = AnimalRecord(
            id = "anm_many_updates",
            name = "Berta",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.IN_FOSTER.name,
            locationLabel = "Kyiv Vet Clinic",
            createdByUid = "u1",
            createdByName = "Olena",
            updatedByUid = "u5",
            updatedByName = "Dr. Ihor",
            createdAt = Timestamp(base, 0),
            updatedAt = Timestamp(base + 50_000L, 0),
            updateHistory = listOf(
                RecordDateEntry(Timestamp(base, 0), "u1", "Olena", RECORD_HISTORY_ACTION_CREATED),
                RecordDateEntry(Timestamp(base + 10_000L, 0), "u2", "Taras", RECORD_HISTORY_ACTION_UPDATED),
                RecordDateEntry(Timestamp(base + 20_000L, 0), "u3", "Nina", RECORD_HISTORY_ACTION_STATUS_CHANGED),
                RecordDateEntry(Timestamp(base + 30_000L, 0), "u4", "Bohdan", RECORD_HISTORY_ACTION_UPDATED),
                RecordDateEntry(Timestamp(base + 40_000L, 0), "u5", "Kateryna", RECORD_HISTORY_ACTION_UPDATED)
            )
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalDetailScreen(
                        animal = animalWithManyUpdates,
                        mediaItems = emptyList(),
                        userRole = UserRole.VIEWER,
                        currentUserId = "viewer_1",
                        onBack = {},
                        onEdit = {},
                        onDelete = {},
                        onStatusChange = {},
                        onShareAnimal = { _, _ -> true }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // Collapsed by default: Latest (index 0) + 3 previous updates (indices 1..3) + Created, plus Expand button
        composeTestRule.onNodeWithTag("detail_history_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_history_latest").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_history_entry_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_history_entry_2").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_history_entry_3").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_history_entry_4").assertDoesNotExist()
        composeTestRule.onNodeWithTag("detail_history_created").performScrollTo().assertIsDisplayed()

        // Click expand -> 4th previous update ("Taras", index 4) appears
        composeTestRule.onNodeWithTag("detail_history_expand_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_history_entry_4").performScrollTo().assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Taras", substring = true).onFirst().assertIsDisplayed()
        composeTestRule.onNodeWithText(EnStrings.historyShowLess).performScrollTo().assertIsDisplayed()

        // Click collapse -> 4th previous update hides again
        composeTestRule.onNodeWithTag("detail_history_expand_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_history_entry_4").assertDoesNotExist()
    }
}
