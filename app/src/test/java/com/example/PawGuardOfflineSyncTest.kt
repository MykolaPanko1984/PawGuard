package com.example
import org.junit.Assert.assertNotEquals

import android.content.Context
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
import com.example.model.AccountAccessState
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.SyncBadgeState
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.UserStatus
import com.example.viewmodel.PawGuardViewModel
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PawGuardOfflineSyncTest {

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
        repo: FakePawGuardRepository,
        connectivity: FakeConnectivitySource
    ): PawGuardViewModel {
        val store = ViewModelStore()
        storesToClear.add(store)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return PawGuardViewModel(
                    repository = repo,
                    aiService = FakeMedicalCardAiService(),
                    connectivityMonitor = connectivity,
                    languagePreferences = FakeLanguagePreferences(AppLanguage.EN),
                    currentUserId = "vol_offline",
                    appContext = context,
                    authIdentityProvider = FakeAuthIdentityProvider(),
                    reportExporter = FakeReportExportContract()
                ) as T
            }
        }
        return ViewModelProvider(store, factory)[PawGuardViewModel::class.java]
    }

    @Test
    fun `offline create and update stay visible locally and transition sync badge from OFFLINE_QUEUED to SYNCING_PENDING to ONLINE_SYNCED on reconnect`() =
        runTest(testDispatcher) {
            val connectivity = FakeConnectivitySource(initialOnline = false)
            val repo = FakePawGuardRepository(
                actorUid = "vol_offline",
                initialProfile = UserProfile(
                    id = "vol_offline",
                    uid = "vol_offline",
                    displayName = "Field Volunteer",
                    email = "field@example.com",
                    role = UserRole.VOLUNTEER.wireValue
                ),
                initialAnimals = emptyList()
            )
            val vm = createViewModel(repo, connectivity)
            val snackbars = mutableListOf<String>()
            val syncHistory = mutableListOf<SyncBadgeState>()

            val unconfined = UnconfinedTestDispatcher(testScheduler)
            backgroundScope.launch(unconfined) { vm.animalsState.collect {} }
            backgroundScope.launch(unconfined) { vm.currentUserRole.collect {} }
            backgroundScope.launch(unconfined) { vm.language.collect {} }
            backgroundScope.launch(unconfined) { vm.syncBadgeState.collect { syncHistory.add(it) } }
            backgroundScope.launch(unconfined) { vm.snackbarMessages.collect { snackbars.add(it) } }
            advanceUntilIdle()

            assertFalse(vm.isOnline.value)
            assertEquals(SyncBadgeState.OFFLINE_QUEUED, vm.syncBadgeState.value)

            // 1. Offline create -> locally visible immediately with QUEUED_OFFLINE snackbar
            var createdId: String? = null
            vm.saveAnimal(
                existingAnimal = null,
                updatedRecord = AnimalRecord(
                    name = "Offline Scout",
                    species = AnimalSpecies.DOG.name,
                    status = AnimalStatus.ON_STREET.name,
                    age = "2 years",
                    sex = AnimalSex.MALE.name,
                    locationLabel = "Field Checkpoint",
                    latitude = 50.45,
                    longitude = 30.52
                ),
                newMediaDrafts = emptyList(),
                existingPhotoCount = 0,
                existingVideoCount = 0
            ) { createdId = it }
            advanceUntilIdle()

            assertNotNull(createdId)
            assertEquals(EnStrings.savedOfflineMessage, snackbars.last())
            assertEquals(SyncBadgeState.OFFLINE_QUEUED, vm.syncBadgeState.value)
            assertEquals(1, repo.pendingMutationCount())
            val localList = (vm.animalsState.value as UiState.Success).data
            assertEquals(listOf("Offline Scout"), localList.map { it.name })

            // 2. Offline update while still disconnected -> locally visible updated status + shelter
            val queuedAnimal = localList.single()
            vm.updateStatus(queuedAnimal, AnimalStatus.IN_SHELTER, shelterName = "Field Shelter")
            advanceUntilIdle()

            assertEquals(EnStrings.savedOfflineMessage, snackbars.last())
            val updatedLocal = (vm.animalsState.value as UiState.Success).data.single()
            assertEquals(AnimalStatus.IN_SHELTER.name, updatedLocal.status)
            assertEquals("Field Shelter", updatedLocal.shelterName)
            assertEquals(SyncBadgeState.OFFLINE_QUEUED, vm.syncBadgeState.value)

            // 3. Reconnect -> badge moves from OFFLINE_QUEUED to SYNCING_PENDING while writes are pending
            connectivity.setOnline(true)
            advanceUntilIdle()

            assertTrue(vm.isOnline.value)
            assertEquals(SyncBadgeState.SYNCING_PENDING, vm.syncBadgeState.value)

            // 4. Server acknowledges pending writes -> badge transitions to ONLINE_SYNCED
            repo.flushPendingOfflineWrites()
            advanceUntilIdle()

            assertEquals(0, repo.pendingMutationCount())
            assertEquals(SyncBadgeState.ONLINE_SYNCED, vm.syncBadgeState.value)

            // Verify exact ordered progression occurred
            val offlineIdx = syncHistory.indexOf(SyncBadgeState.OFFLINE_QUEUED)
            val syncingIdx = syncHistory.withIndex().firstOrNull { it.index > offlineIdx && it.value == SyncBadgeState.SYNCING_PENDING }?.index ?: -1
            val syncedAfterPendingIdx = syncHistory.indexOfLast { it == SyncBadgeState.ONLINE_SYNCED }
            assertTrue("Expected OFFLINE_QUEUED state, history=$syncHistory", offlineIdx >= 0)
            assertTrue("Expected SYNCING_PENDING after reconnect, history=$syncHistory", syncingIdx > offlineIdx)
            assertTrue("Expected ONLINE_SYNCED after flush, history=$syncHistory", syncedAfterPendingIdx > syncingIdx)
        }

    @Test
    fun `online cache backed snapshot remains syncing until server acknowledges it`() =
        runTest(testDispatcher) {
            val connectivity = FakeConnectivitySource(initialOnline = true)
            val repo = FakePawGuardRepository(
                actorUid = "vol_offline",
                initialProfile = UserProfile(
                    id = "vol_offline",
                    uid = "vol_offline",
                    displayName = "Field Volunteer",
                    email = "field@example.com",
                    role = UserRole.VOLUNTEER.wireValue
                ),
                initialAnimals = listOf(
                    AnimalRecord(
                        id = "anm_cache",
                        name = "Cached Animal",
                        species = AnimalSpecies.DOG.name,
                        status = AnimalStatus.ON_STREET.name
                    )
                )
            )
            val vm = createViewModel(repo, connectivity)

            val unconfined = UnconfinedTestDispatcher(testScheduler)
            backgroundScope.launch(unconfined) { vm.animalsState.collect {} }
            backgroundScope.launch(unconfined) { vm.accountStatus.collect {} }
            backgroundScope.launch(unconfined) { vm.syncBadgeState.collect {} }
            advanceUntilIdle()

            repo.emitAnimals(
                animals = listOf(
                    AnimalRecord(
                        id = "anm_cache",
                        name = "Cached Animal",
                        species = AnimalSpecies.DOG.name,
                        status = AnimalStatus.ON_STREET.name
                    )
                ),
                isFromCache = true,
                hasPendingWrites = false
            )
            advanceUntilIdle()

            assertTrue(connectivity.isOnline.value)
            assertEquals(SyncBadgeState.SYNCING_PENDING, vm.syncBadgeState.value)

            repo.flushPendingOfflineWrites()
            advanceUntilIdle()

            assertEquals(SyncBadgeState.ONLINE_SYNCED, vm.syncBadgeState.value)
        }

    @Test
    fun `initial loading and unapproved accounts never report synced`() =
        runTest(testDispatcher) {
            val connectivity = FakeConnectivitySource(initialOnline = true)

            val loadingRepo = FakePawGuardRepository(
                initialProfile = null,
                initialAnimals = null
            )
            val loadingVm = createViewModel(loadingRepo, connectivity)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                loadingVm.syncBadgeState.collect {}
            }
            advanceUntilIdle()

            assertEquals(AccountAccessState.LOADING, loadingVm.accountStatus.value)
            assertEquals(SyncBadgeState.SYNCING_PENDING, loadingVm.syncBadgeState.value)

            listOf(UserStatus.PENDING, UserStatus.BLOCKED).forEach { status ->
                val profile = UserProfile(
                    id = "user_${status.wireValue}",
                    uid = "user_${status.wireValue}",
                    displayName = "Restricted User",
                    email = "restricted@example.com",
                    role = UserRole.VOLUNTEER.wireValue,
                    status = status.wireValue
                )
                val repo = FakePawGuardRepository(
                    actorUid = profile.uid,
                    initialProfile = profile,
                    initialAnimals = emptyList(),
                    initialUsers = listOf(profile)
                )
                val vm = createViewModel(repo, connectivity)
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    vm.animalsState.collect {}
                    vm.syncBadgeState.collect {}
                }
                advanceUntilIdle()

                assertNotEquals(SyncBadgeState.ONLINE_SYNCED, vm.syncBadgeState.value)
            }
        }

    @Test
    fun `failed write error is never presented as successful sync or offline queue success`() =
        runTest(testDispatcher) {
            val connectivity = FakeConnectivitySource(initialOnline = false)
            val repo = FakePawGuardRepository(
                actorUid = "vol_offline",
                initialProfile = UserProfile(
                    id = "vol_offline",
                    uid = "vol_offline",
                    displayName = "Field Volunteer",
                    email = "field@example.com",
                    role = UserRole.VOLUNTEER.wireValue
                ),
                initialAnimals = listOf(
                    AnimalRecord(
                        id = "anm_1",
                        name = "Milo",
                        species = AnimalSpecies.CAT.name,
                        status = AnimalStatus.ON_STREET.name,
                        createdByUid = "vol_offline"
                    )
                )
            )
            val vm = createViewModel(repo, connectivity)
            val snackbars = mutableListOf<String>()

            val unconfined = UnconfinedTestDispatcher(testScheduler)
            backgroundScope.launch(unconfined) { vm.animalsState.collect {} }
            backgroundScope.launch(unconfined) { vm.currentUserRole.collect {} }
            backgroundScope.launch(unconfined) { vm.language.collect {} }
            backgroundScope.launch(unconfined) { vm.syncBadgeState.collect {} }
            backgroundScope.launch(unconfined) { vm.snackbarMessages.collect { snackbars.add(it) } }
            advanceUntilIdle()

            // Inject write failure on offline create
            repo.nextCreateFailure = IllegalStateException("Local persistence disk full")
            var createCallbackCalled = false
            vm.saveAnimal(
                existingAnimal = null,
                updatedRecord = AnimalRecord(name = "Lost Record"),
                newMediaDrafts = emptyList(),
                existingPhotoCount = 0,
                existingVideoCount = 0
            ) { createCallbackCalled = true }
            advanceUntilIdle()

            assertFalse("Callback must not fire on failed create", createCallbackCalled)
            assertEquals("snackbars=$snackbars role=${vm.currentUserRole.value} isSaving=${vm.isSaving.value}", "Local persistence disk full", snackbars.lastOrNull())
            assertFalse("Failed write must never emit savedSyncedMessage", snackbars.contains(EnStrings.savedSyncedMessage))
            assertFalse("Failed write must never emit savedOfflineMessage", snackbars.contains(EnStrings.savedOfflineMessage))
            assertEquals(1, (vm.animalsState.value as UiState.Success).data.size)

            // Reconnect and inject status update error -> error surfaced, status unchanged
            connectivity.setOnline(true)
            advanceUntilIdle()
            repo.nextStatusFailure = IllegalStateException("PERMISSION_DENIED")
            val milo = (vm.animalsState.value as UiState.Success).data.single()
            vm.updateStatus(milo, AnimalStatus.PLACED)
            advanceUntilIdle()

            assertEquals("PERMISSION_DENIED", snackbars.last())
            assertEquals(AnimalStatus.ON_STREET.name, (vm.animalsState.value as UiState.Success).data.single().status)
        }
}
