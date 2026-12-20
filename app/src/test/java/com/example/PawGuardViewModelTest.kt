package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserIdentity
import com.example.data.DeepLinkParser
import com.example.data.LegacyMigrationReport
import com.example.data.NotificationHelper
import com.example.fakes.FakeAuthIdentityProvider
import com.example.fakes.FakeConnectivitySource
import com.example.fakes.FakeLanguagePreferences
import com.example.fakes.FakeMedicalCardAiService
import com.example.fakes.FakePawGuardRepository
import com.example.fakes.FakeReportExportContract
import com.example.localization.AppLanguage
import com.example.localization.EnStrings
import com.example.localization.UkStrings
import com.example.model.ActivityAction
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.BOOTSTRAPPED_ADMIN_EMAIL
import com.example.model.MediaType
import com.example.model.PendingMediaDraft
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.viewmodel.PawGuardSubScreen
import com.example.viewmodel.PawGuardViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PawGuardViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val storesToClear = mutableListOf<ViewModelStore>()

    private val ownStreetAnimal = AnimalRecord(
        id = "anm_own_1",
        name = "Patron",
        species = AnimalSpecies.DOG.name,
        status = AnimalStatus.ON_STREET.name,
        age = "2 years",
        sex = AnimalSex.MALE.name,
        tagNumber = "UA-1001",
        healthNotes = "Friendly, healthy",
        locationLabel = "Kyiv Central Park",
        latitude = 50.4501,
        longitude = 30.5234,
        createdByUid = "vol_1",
        createdByName = "Olena Volunteer"
    )

    private val otherVolunteerAnimal = AnimalRecord(
        id = "anm_other_2",
        name = "Barsik",
        species = AnimalSpecies.CAT.name,
        status = AnimalStatus.IN_FOSTER.name,
        age = "1 year",
        sex = AnimalSex.MALE.name,
        locationLabel = "Lviv",
        latitude = 49.8397,
        longitude = 24.0297,
        createdByUid = "vol_2",
        createdByName = "Taras Volunteer"
    )

    private val placedAnimal = AnimalRecord(
        id = "anm_placed_3",
        name = "Luna",
        species = AnimalSpecies.CAT.name,
        status = AnimalStatus.PLACED.name,
        age = "3 years",
        sex = AnimalSex.FEMALE.name,
        locationLabel = "Odesa",
        latitude = 46.4825,
        longitude = 30.7233,
        createdByUid = "vol_1",
        createdByName = "Olena Volunteer"
    )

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
        repo: FakePawGuardRepository,
        connectivity: FakeConnectivitySource = FakeConnectivitySource(true),
        languagePrefs: FakeLanguagePreferences = FakeLanguagePreferences(AppLanguage.EN),
        ai: FakeMedicalCardAiService = FakeMedicalCardAiService(),
        authProvider: FakeAuthIdentityProvider = FakeAuthIdentityProvider(),
        exporter: FakeReportExportContract = FakeReportExportContract(),
        uid: String = "vol_1"
    ): PawGuardViewModel {
        val store = ViewModelStore()
        storesToClear.add(store)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return PawGuardViewModel(
                    repository = repo,
                    aiService = ai,
                    connectivityMonitor = connectivity,
                    languagePreferences = languagePrefs,
                    currentUserId = uid,
                    appContext = context,
                    authIdentityProvider = authProvider,
                    reportExporter = exporter
                ) as T
            }
        }
        return ViewModelProvider(store, factory)[PawGuardViewModel::class.java]
    }

    private fun TestScope.activateViewModelStreams(
        vm: PawGuardViewModel,
        snackbars: MutableList<String>
    ) {
        val unconfined = UnconfinedTestDispatcher(testScheduler)
        backgroundScope.launch(unconfined) { vm.animalsState.collect {} }
        backgroundScope.launch(unconfined) { vm.currentUserRole.collect {} }
        backgroundScope.launch(unconfined) { vm.userProfile.collect {} }
        backgroundScope.launch(unconfined) { vm.language.collect {} }
        backgroundScope.launch(unconfined) { vm.syncBadgeState.collect {} }
        backgroundScope.launch(unconfined) { vm.snackbarMessages.collect { snackbars.add(it) } }
        advanceUntilIdle()
    }

    @Test
    fun `loading transitions from Loading to Error on failure and recovers on retry`() = runTest(testDispatcher) {
        val repo = FakePawGuardRepository(initialAnimals = null)
        repo.animalsLoadError = IllegalStateException("Firestore unavailable")
        val vm = createViewModel(repo)
        val snackbars = mutableListOf<String>()

        activateViewModelStreams(vm, snackbars)

        val errState = vm.animalsState.value as? UiState.Error
        assertNotNull("Expected UiState.Error when repository load fails", errState)
        assertEquals("Firestore unavailable", errState?.message)

        // Clear failure, emit real animals, and trigger retryLoadAnimals()
        repo.animalsLoadError = null
        repo.emitAnimals(listOf(ownStreetAnimal, placedAnimal))
        vm.retryLoadAnimals()
        advanceUntilIdle()

        val successState = vm.animalsState.value as? UiState.Success
        assertNotNull("Expected UiState.Success after retry", successState)
        assertEquals(listOf("anm_own_1", "anm_placed_3"), successState?.data?.map { it.id })
        assertTrue("retryLoadAnimals should ensure user profile", repo.ensureUserProfileCalls >= 2)
    }

    @Test
    fun `CRUD lifecycle create, update, status transition with shelter, delete, and failure handling`() = runTest(testDispatcher) {
        val repo = FakePawGuardRepository(initialAnimals = listOf(ownStreetAnimal))
        val vm = createViewModel(repo)
        val snackbars = mutableListOf<String>()
        activateViewModelStreams(vm, snackbars)

        // 1. Create animal with draft photos (cap enforced to 3 max)
        var createdId: String? = null
        val fourDrafts = (1..4).map { idx ->
            PendingMediaDraft(
                id = "d_p_$idx",
                mediaType = MediaType.PHOTO,
                fileName = "p$idx.jpg",
                mimeType = "image/jpeg",
                dataBase64 = "abc"
            )
        }
        vm.saveAnimal(
            existingAnimal = null,
            updatedRecord = AnimalRecord(
                name = "Reya",
                species = AnimalSpecies.DOG.name,
                status = AnimalStatus.ON_STREET.name,
                age = "4 years",
                sex = AnimalSex.FEMALE.name,
                healthNotes = "Limping",
                urgentAdoption = true,
                urgentReason = "Needs clinic visit",
                latitude = 50.45,
                longitude = 30.52,
                locationLabel = "Podil"
            ),
            newMediaDrafts = fourDrafts,
            existingPhotoCount = 0,
            existingVideoCount = 0
        ) { savedId -> createdId = savedId }
        advanceUntilIdle()

        assertNotNull("Create callback should return new ID", createdId)
        assertEquals(EnStrings.savedSyncedMessage, snackbars.last())
        val created = (vm.animalsState.value as UiState.Success).data.first { it.id == createdId }
        assertEquals("Reya", created.name)
        assertEquals("Photo cap must limit saved photos to 3", 3, created.photoCount)

        // 2. Update fields
        var updatedCallbackId: String? = null
        vm.saveAnimal(
            existingAnimal = created,
            updatedRecord = created.copy(name = "Reya Updated", healthNotes = "Treated at vet"),
            newMediaDrafts = emptyList(),
            existingPhotoCount = 3,
            existingVideoCount = 0
        ) { id -> updatedCallbackId = id }
        advanceUntilIdle()
        assertEquals(createdId, updatedCallbackId)
        assertEquals("Reya Updated", repo.currentAnimals().first { it.id == createdId }.name)

        // 3. Status transition to IN_SHELTER with shelter name, then IN_FOSTER clearing shelter name
        val updatedRec = repo.currentAnimals().first { it.id == createdId }
        vm.updateStatus(updatedRec, AnimalStatus.IN_SHELTER, shelterName = "Sirius Shelter")
        advanceUntilIdle()
        val inShelter = repo.currentAnimals().first { it.id == createdId }
        assertEquals(AnimalStatus.IN_SHELTER.name, inShelter.status)
        assertEquals("Sirius Shelter", inShelter.shelterName)
        assertTrue(snackbars.last().contains("Sirius Shelter"))

        vm.updateStatus(inShelter, AnimalStatus.IN_FOSTER, shelterName = null)
        advanceUntilIdle()
        val inFoster = repo.currentAnimals().first { it.id == createdId }
        assertEquals(AnimalStatus.IN_FOSTER.name, inFoster.status)
        assertEquals("", inFoster.shelterName)

        // 4. Write failure surfaces snackbar and does NOT invoke callback
        repo.nextUpdateFailure = IllegalStateException("Backend rejected write")
        var failedCallbackFired = false
        vm.saveAnimal(
            existingAnimal = inFoster,
            updatedRecord = inFoster.copy(name = "Should Not Save"),
            newMediaDrafts = emptyList(),
            existingPhotoCount = 3,
            existingVideoCount = 0
        ) { failedCallbackFired = true }
        advanceUntilIdle()
        assertFalse("onComplete must not fire on write failure", failedCallbackFired)
        assertFalse("isSaving must reset after failure", vm.isSaving.value)
        assertEquals("Backend rejected write", snackbars.last())

        // 5. Volunteer cannot physically delete own animal (admin-only per v1 rules), and soft-archives instead
        var deletedFired = false
        vm.deleteAnimal(inFoster) { deletedFired = true }
        advanceUntilIdle()
        assertFalse("Physical delete must be blocked for non-admin volunteers", deletedFired)
        assertTrue(repo.currentAnimals().any { it.id == createdId })

        var archivedFired = false
        vm.markAnimalAsDuplicate(inFoster) { archivedFired = true }
        advanceUntilIdle()
        assertTrue("onArchived should fire for volunteer soft-archive", archivedFired)
        assertTrue(repo.currentAnimals().first { it.id == createdId }.isArchived)
    }

    @Test
    fun `RBAC permissions enforce Viewer read-only, Volunteer ownership and PLACED lock, and Admin overrides`() = runTest(testDispatcher) {
        val viewerProfile = UserProfile(uid = "viewer_1", displayName = "Viewer", role = UserRole.VIEWER.wireValue)
        val volunteerProfile = UserProfile(uid = "vol_1", displayName = "Olena", role = UserRole.VOLUNTEER.wireValue)
        val adminProfile = UserProfile(uid = "admin_1", displayName = "Admin", role = UserRole.ADMIN.wireValue)

        // --- VIEWER ---
        val viewerRepo = FakePawGuardRepository(
            actorUid = "viewer_1",
            initialProfile = viewerProfile,
            initialAnimals = listOf(ownStreetAnimal, placedAnimal),
            initialUsers = listOf(viewerProfile, volunteerProfile)
        )
        val viewerVm = createViewModel(viewerRepo, uid = "viewer_1")
        val viewerSnackbars = mutableListOf<String>()
        activateViewModelStreams(viewerVm, viewerSnackbars)

        assertEquals(UserRole.VIEWER, viewerVm.currentUserRole.value)
        var viewerCreated = false
        viewerVm.saveAnimal(null, ownStreetAnimal, emptyList(), 0, 0) { viewerCreated = true }
        viewerVm.updateStatus(ownStreetAnimal, AnimalStatus.IN_FOSTER)
        var viewerDeleted = false
        viewerVm.deleteAnimal(ownStreetAnimal) { viewerDeleted = true }
        viewerVm.updateUserRole(volunteerProfile, UserRole.ADMIN)
        advanceUntilIdle()

        assertFalse(viewerCreated)
        assertFalse(viewerDeleted)
        assertEquals(AnimalStatus.ON_STREET.name, viewerRepo.currentAnimals().first { it.id == ownStreetAnimal.id }.status)
        assertEquals(UserRole.VOLUNTEER.wireValue, viewerRepo.observeUserProfile("vol_1").let { volunteerProfile.role })
        assertEquals(3, viewerSnackbars.size)
        assertTrue(viewerSnackbars.all { it == EnStrings.viewerReadOnlyNotice })
        assertTrue(viewerRepo.recordedActions.isEmpty())

        // --- VOLUNTEER ---
        val volRepo = FakePawGuardRepository(
            actorUid = "vol_1",
            initialProfile = volunteerProfile,
            initialAnimals = listOf(ownStreetAnimal, otherVolunteerAnimal, placedAnimal),
            initialUsers = listOf(volunteerProfile, viewerProfile)
        )
        val volVm = createViewModel(volRepo, uid = "vol_1")
        val volSnackbars = mutableListOf<String>()
        activateViewModelStreams(volVm, volSnackbars)

        // Volunteer cannot edit or change status of terminal PLACED record
        var placedSaveFired = false
        volVm.saveAnimal(placedAnimal, placedAnimal.copy(name = "Tampered"), emptyList(), 0, 0) { placedSaveFired = true }
        volVm.updateStatus(placedAnimal, AnimalStatus.ON_STREET)
        advanceUntilIdle()
        assertFalse("Volunteer must be blocked from editing PLACED animal", placedSaveFired)
        assertEquals(AnimalStatus.PLACED.name, volRepo.currentAnimals().first { it.id == placedAnimal.id }.status)
        assertEquals(2, volSnackbars.count { it == EnStrings.placedLockNotice })

        // Volunteer cannot delete another volunteer's animal
        var otherDeleted = false
        volVm.deleteAnimal(otherVolunteerAnimal) { otherDeleted = true }
        advanceUntilIdle()
        assertFalse("Volunteer must not delete another volunteer's animal", otherDeleted)
        assertTrue(volRepo.currentAnimals().any { it.id == otherVolunteerAnimal.id })
        assertEquals(EnStrings.viewerReadOnlyNotice, volSnackbars.last())

        // Volunteer cannot change roles
        volVm.updateUserRole(viewerProfile, UserRole.ADMIN)
        advanceUntilIdle()
        assertFalse(volRepo.recordedActions.contains(ActivityAction.ROLE_UPDATED))

        // --- ADMIN ---
        val adminRepo = FakePawGuardRepository(
            actorUid = "admin_1",
            initialProfile = adminProfile,
            initialAnimals = listOf(otherVolunteerAnimal, placedAnimal),
            initialUsers = listOf(adminProfile, viewerProfile, volunteerProfile)
        )
        val adminVm = createViewModel(adminRepo, uid = "admin_1")
        val adminSnackbars = mutableListOf<String>()
        activateViewModelStreams(adminVm, adminSnackbars)

        // Admin can override terminal PLACED record via status and full edit
        adminVm.updateStatus(placedAnimal, AnimalStatus.IN_FOSTER)
        advanceUntilIdle()
        assertEquals(AnimalStatus.IN_FOSTER.name, adminRepo.currentAnimals().first { it.id == placedAnimal.id }.status)

        // Admin can delete another volunteer's animal
        var adminDeleted = false
        adminVm.deleteAnimal(otherVolunteerAnimal) { adminDeleted = true }
        advanceUntilIdle()
        assertTrue("Admin must be able to delete any animal", adminDeleted)
        assertFalse(adminRepo.currentAnimals().any { it.id == otherVolunteerAnimal.id })

        // Admin can update team member roles
        adminVm.updateUserRole(viewerProfile, UserRole.VOLUNTEER)
        advanceUntilIdle()
        assertTrue(adminRepo.recordedActions.contains(ActivityAction.ROLE_UPDATED))
        assertTrue(adminSnackbars.last().contains(EnStrings.roleVolunteer))
    }

    @Test
    fun `bootstrapped admin role requires verified email when profile not yet loaded`() = runTest(testDispatcher) {
        val unverifiedRepo = FakePawGuardRepository(initialProfile = null, initialUsers = emptyList())
        val unverifiedVm = createViewModel(
            repo = unverifiedRepo,
            authProvider = FakeAuthIdentityProvider(
                AuthUserIdentity(
                    uid = "spoof_1",
                    email = BOOTSTRAPPED_ADMIN_EMAIL,
                    isEmailVerified = false
                )
            ),
            uid = "spoof_1"
        )
        assertEquals(UserRole.VIEWER, unverifiedVm.currentUserRole.value)

        val verifiedRepo = FakePawGuardRepository(initialProfile = null, initialUsers = emptyList())
        val verifiedVm = createViewModel(
            repo = verifiedRepo,
            authProvider = FakeAuthIdentityProvider(
                AuthUserIdentity(
                    uid = "boot_admin",
                    email = BOOTSTRAPPED_ADMIN_EMAIL,
                    isEmailVerified = true
                )
            ),
            uid = "boot_admin"
        )
        assertEquals(UserRole.ADMIN, verifiedVm.currentUserRole.value)
    }

    @Test
    fun `deep link parser validates URIs and notification extras and rejects malformed or unrelated links`() {
        val validUri = Intent(Intent.ACTION_VIEW, Uri.parse("pawguard://animal/anm_42"))
        assertEquals("anm_42", DeepLinkParser.extractAnimalId(validUri))
        assertEquals("anm_42", MainActivity.extractDeepLinkAnimalId(validUri))

        val validExtra = Intent().putExtra(NotificationHelper.EXTRA_ANIMAL_ID, "anm_notif_99")
        assertEquals("anm_notif_99", DeepLinkParser.extractAnimalId(validExtra))

        // Malformed / path-traversal / multi-segment / unrelated links must return null
        assertNull(DeepLinkParser.extractAnimalId(Intent(Intent.ACTION_VIEW, Uri.parse("pawguard://animal/"))))
        assertNull(DeepLinkParser.extractAnimalId(Intent(Intent.ACTION_VIEW, Uri.parse("pawguard://animal/a/b"))))
        assertNull(DeepLinkParser.extractAnimalId(Intent(Intent.ACTION_VIEW, Uri.parse("pawguard://animal/%20"))))
        assertNull(DeepLinkParser.extractAnimalId(Intent(Intent.ACTION_VIEW, Uri.parse("pawguard://other/anm_42"))))
        assertNull(DeepLinkParser.extractAnimalId(Intent(Intent.ACTION_VIEW, Uri.parse("https://evil.com/animal/anm_42"))))
        assertNull(DeepLinkParser.extractAnimalId(Intent().putExtra(NotificationHelper.EXTRA_ANIMAL_ID, "../secret")))
        assertNull(DeepLinkParser.extractAnimalId(null))
    }

    @Test
    fun `deep link arriving before animals load resolves after snapshot arrives`() = runTest(testDispatcher) {
        val repo = FakePawGuardRepository(initialAnimals = null) // Starts in UiState.Loading
        val vm = createViewModel(repo)
        val snackbars = mutableListOf<String>()
        activateViewModelStreams(vm, snackbars)

        assertTrue(vm.animalsState.value is UiState.Loading)

        // Deep link arrives before animal list loads
        vm.handleDeepLinkAnimalId("anm_own_1")
        assertEquals("anm_own_1", vm.pendingDeepLinkAnimalId.value)
        assertEquals(PawGuardSubScreen.None, vm.subScreen.value)

        // Animals snapshot arrives -> automatically resolves to Detail screen
        repo.emitAnimals(listOf(ownStreetAnimal, placedAnimal))
        advanceUntilIdle()

        assertNull("Pending deep link must clear once resolved", vm.pendingDeepLinkAnimalId.value)
        assertEquals(PawGuardSubScreen.Detail("anm_own_1"), vm.subScreen.value)
        assertTrue("No error snackbar should be emitted for found animal", snackbars.isEmpty())
    }

    @Test
    fun `unknown or deleted deep link emits localized user-facing message and never remains pending`() = runTest(testDispatcher) {
        val repo = FakePawGuardRepository(initialAnimals = null)
        val langPrefs = FakeLanguagePreferences(AppLanguage.UK)
        val vm = createViewModel(repo, languagePrefs = langPrefs)
        val snackbars = mutableListOf<String>()
        activateViewModelStreams(vm, snackbars)

        // 1. Unknown ID arrives while loading -> once animals load, clears pending and shows UK message
        vm.handleDeepLinkAnimalId("anm_deleted_404")
        assertEquals("anm_deleted_404", vm.pendingDeepLinkAnimalId.value)

        repo.emitAnimals(listOf(ownStreetAnimal))
        advanceUntilIdle()

        assertNull("Pending deep link must not stay indefinitely pending", vm.pendingDeepLinkAnimalId.value)
        assertEquals(PawGuardSubScreen.None, vm.subScreen.value)
        assertEquals(UkStrings.deepLinkAnimalNotFound, snackbars.last())

        // 2. Switch to EN and send another unknown ID while already loaded -> immediate EN snackbar
        langPrefs.setLanguage(AppLanguage.EN)
        advanceUntilIdle()
        vm.handleDeepLinkAnimalId("anm_missing_999")
        advanceUntilIdle()

        assertNull(vm.pendingDeepLinkAnimalId.value)
        assertEquals(PawGuardSubScreen.None, vm.subScreen.value)
        assertEquals(EnStrings.deepLinkAnimalNotFound, snackbars.last())
    }

    @Test
    fun `onCleared unregisters connectivity monitor cleanly`() = runTest(testDispatcher) {
        val connectivity = FakeConnectivitySource(true)
        val repo = FakePawGuardRepository()
        createViewModel(repo, connectivity = connectivity)

        assertFalse(connectivity.unregistered)
        storesToClear.forEach { it.clear() }
        storesToClear.clear()
        assertTrue("Connectivity monitor must be unregistered on ViewModel clear", connectivity.unregistered)
    }

    @Test
    fun `saveAnimal permission denied failure preserves previous record, surfaces error, and clears on back`() = runTest(testDispatcher) {
        val repo = FakePawGuardRepository(initialAnimals = listOf(ownStreetAnimal))
        val vm = createViewModel(repo)
        val snackbars = mutableListOf<String>()
        activateViewModelStreams(vm, snackbars)

        vm.openEditor(ownStreetAnimal.id)
        advanceUntilIdle()

        repo.nextUpdateFailure = IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
        var completedId: String? = null
        val editedCopy = ownStreetAnimal.copy(name = "Should Not Persist")

        vm.saveAnimal(
            existingAnimal = ownStreetAnimal,
            updatedRecord = editedCopy,
            newMediaDrafts = emptyList(),
            existingPhotoCount = 0,
            existingVideoCount = 0,
            removedMediaIds = emptyList(),
            onComplete = { completedId = it }
        )
        advanceUntilIdle()

        assertNull("Failed save must not invoke onComplete", completedId)
        assertEquals(EnStrings.savePermissionDeniedError, vm.editorSaveError.value)
        assertEquals(EnStrings.savePermissionDeniedError, snackbars.last())
        assertEquals(
            "Previous animal state must remain unmodified after failed save",
            "Patron",
            repo.currentAnimals().first().name
        )

        // Going back clears editorSaveError cleanly
        vm.closeSubScreen()
        assertNull("Closing editor after error must clear editorSaveError", vm.editorSaveError.value)
    }

    @Test
    fun `legacy v0 animal migration runs once for active admin, refreshes catalog, and never runs for non-admins`() = runTest(testDispatcher) {
        val prefs = context.getSharedPreferences(PawGuardViewModel.MIGRATION_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        // 1. Non-admin approved volunteer must NEVER trigger legacy migration
        val volRepo = FakePawGuardRepository(initialAnimals = emptyList())
        val volVm = createViewModel(volRepo)
        val volSnackbars = mutableListOf<String>()
        activateViewModelStreams(volVm, volSnackbars)
        assertEquals(0, volRepo.legacyMigrationCalls)
        assertFalse(prefs.getBoolean(PawGuardViewModel.KEY_V1_LEGACY_ANIMALS_MIGRATED, false))

        // 2. Active Admin automatically runs migration once and reveals migrated animals
        val adminProfile = UserProfile(
            id = "admin_1",
            uid = "admin_1",
            displayName = "Admin Lead",
            email = BOOTSTRAPPED_ADMIN_EMAIL,
            role = UserRole.ADMIN.wireValue,
            preferredLanguage = "en"
        )
        val adminRepo = FakePawGuardRepository(
            actorUid = "admin_1",
            actorName = "Admin Lead",
            initialProfile = adminProfile,
            initialAnimals = emptyList()
        )
        adminRepo.legacyMigrationHandler = {
            adminRepo.emitAnimals(listOf(ownStreetAnimal, otherVolunteerAnimal))
            Result.success(LegacyMigrationReport(scannedCount = 2, migratedCount = 2, failedCount = 0))
        }
        val adminAuth = FakeAuthIdentityProvider(
            AuthUserIdentity(
                uid = "admin_1",
                email = BOOTSTRAPPED_ADMIN_EMAIL,
                isEmailVerified = true
            )
        )
        val adminVm = createViewModel(adminRepo, authProvider = adminAuth, uid = "admin_1")
        val adminSnackbars = mutableListOf<String>()
        activateViewModelStreams(adminVm, adminSnackbars)

        assertEquals(1, adminRepo.legacyMigrationCalls)
        assertTrue(prefs.getBoolean(PawGuardViewModel.KEY_V1_LEGACY_ANIMALS_MIGRATED, false))
        val success = adminVm.animalsState.value as? UiState.Success
        assertNotNull(success)
        assertEquals(listOf("anm_own_1", "anm_other_2"), success?.data?.map { it.id })

        // 3. Subsequent app launch as Admin skips migration (0 extra reads) because prefs flag is persisted
        val secondRepo = FakePawGuardRepository(
            actorUid = "admin_1",
            actorName = "Admin Lead",
            initialProfile = adminProfile,
            initialAnimals = listOf(ownStreetAnimal, otherVolunteerAnimal)
        )
        val secondVm = createViewModel(secondRepo, authProvider = adminAuth, uid = "admin_1")
        activateViewModelStreams(secondVm, mutableListOf())
        assertEquals(0, secondRepo.legacyMigrationCalls)
    }

    @Test
    fun `createTeam normalizes Ukrainian and hyphenated IDs, surfaces validation errors, and updates teamsList`() = runTest(testDispatcher) {
        val adminProfile = UserProfile(
            id = "admin_1",
            uid = "admin_1",
            displayName = "Admin Lead",
            email = BOOTSTRAPPED_ADMIN_EMAIL,
            role = UserRole.ADMIN.wireValue,
            preferredLanguage = "en"
        )
        val repo = FakePawGuardRepository(
            actorUid = "admin_1",
            actorName = "Admin Lead",
            initialProfile = adminProfile,
            initialAnimals = emptyList()
        )
        val adminAuth = FakeAuthIdentityProvider(
            AuthUserIdentity(
                uid = "admin_1",
                email = BOOTSTRAPPED_ADMIN_EMAIL,
                isEmailVerified = true
            )
        )
        val vm = createViewModel(repo, authProvider = adminAuth, uid = "admin_1")
        val snackbars = mutableListOf<String>()
        activateViewModelStreams(vm, snackbars)

        // 1. Short name fails with explicit snackbar (never silent)
        var shortResult: Boolean? = null
        vm.createTeam("kyiv_north", "A") { shortResult = it }
        assertEquals(false, shortResult)
        assertEquals(EnStrings.adminTeamNameInvalidError, snackbars.last())

        // 2. Invalid 1-char ID fails with explicit snackbar
        var badIdResult: Boolean? = null
        vm.createTeam("x", "Kyiv North") { badIdResult = it }
        assertEquals(false, badIdResult)
        assertEquals(EnStrings.adminTeamIdInvalidError, snackbars.last())

        // 3. Ukrainian name with blank ID auto-transliterates and creates team cleanly
        var createdOk: Boolean? = null
        vm.createTeam("", "Івано-Франківськ") { createdOk = it }
        advanceUntilIdle()
        assertEquals(true, createdOk)
        assertEquals(EnStrings.savedSyncedMessage, snackbars.last())
        assertTrue(vm.teamsMap.value.containsKey("ivano_frankivsk"))
        assertEquals("Івано-Франківськ", vm.teamsMap.value["ivano_frankivsk"]?.name)

        // 4. Duplicate team ID fails with explicit duplicate snackbar
        var dupResult: Boolean? = null
        vm.createTeam("ivano-frankivsk", "Duplicate Team") { dupResult = it }
        assertEquals(false, dupResult)
        assertEquals(EnStrings.adminTeamAlreadyExistsError, snackbars.last())
    }
}
