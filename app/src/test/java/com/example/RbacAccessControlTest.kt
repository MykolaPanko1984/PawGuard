package com.example

import android.content.Context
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
import com.example.model.AccountAccessState
import com.example.model.ActivityAction
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.PERMANENT_ADMIN_EMAIL
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.UserStatus
import com.example.model.isBootstrappedAdminEmail
import com.example.model.isPermanentAdminEmail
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RbacAccessControlTest {

    private val testDispatcher = StandardTestDispatcher()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val storesToClear = mutableListOf<ViewModelStore>()

    private val verifiedAnimal = AnimalRecord(
        id = "anm_verified_1",
        name = "Patron",
        species = AnimalSpecies.DOG.name,
        status = AnimalStatus.ON_STREET.name,
        age = "2 years",
        sex = AnimalSex.MALE.name,
        locationLabel = "Kyiv",
        createdByApprovedUser = true,
        createdByUid = "vol_approved",
        createdByName = "Approved Rescuer"
    )

    private val unverifiedAnimal = AnimalRecord(
        id = "anm_unverified_2",
        name = "Murchyk",
        species = AnimalSpecies.CAT.name,
        status = AnimalStatus.ON_STREET.name,
        age = "1 year",
        sex = AnimalSex.MALE.name,
        locationLabel = "Lviv",
        createdByApprovedUser = false,
        createdByUid = "vol_pending",
        createdByName = "Pending Rescuer"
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
        uid: String,
        authIdentity: AuthUserIdentity? = null
    ): PawGuardViewModel {
        val store = ViewModelStore()
        storesToClear.add(store)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return PawGuardViewModel(
                    repository = repo,
                    aiService = FakeMedicalCardAiService(),
                    connectivityMonitor = FakeConnectivitySource(true),
                    languagePreferences = FakeLanguagePreferences(AppLanguage.EN),
                    currentUserId = uid,
                    appContext = context,
                    authIdentityProvider = FakeAuthIdentityProvider(authIdentity),
                    reportExporter = FakeReportExportContract()
                ) as T
            }
        }
        return ViewModelProvider(store, factory)[PawGuardViewModel::class.java]
    }

    private fun TestScope.activateStreams(
        vm: PawGuardViewModel,
        snackbars: MutableList<String>
    ) {
        val unconfined = UnconfinedTestDispatcher(testScheduler)
        backgroundScope.launch(unconfined) { vm.userProfile.collect {} }
        backgroundScope.launch(unconfined) { vm.currentUserRole.collect {} }
        backgroundScope.launch(unconfined) { vm.accountStatus.collect {} }
        backgroundScope.launch(unconfined) { vm.isActiveAdmin.collect {} }
        backgroundScope.launch(unconfined) { vm.animalsState.collect {} }
        backgroundScope.launch(unconfined) { vm.filteredAnimals.collect {} }
        backgroundScope.launch(unconfined) { vm.teamUsers.collect {} }
        backgroundScope.launch(unconfined) { vm.snackbarMessages.collect { snackbars.add(it) } }
        advanceUntilIdle()
    }

    @Test
    fun `permanent and bootstrapped admin emails and legacy user status grandfathering`() {
        assertTrue(isPermanentAdminEmail(PERMANENT_ADMIN_EMAIL))
        assertTrue(isPermanentAdminEmail("  PUNKFRANUK@GMAIL.COM "))
        assertFalse(isPermanentAdminEmail("testtraveler23@gmail.com"))

        assertTrue(isBootstrappedAdminEmail("punkfranuk@gmail.com"))
        assertTrue(isBootstrappedAdminEmail("testtraveler23@gmail.com"))
        assertFalse(isBootstrappedAdminEmail("volunteer@example.com"))

        // Permanent admin always resolves to ADMIN + APPROVED even if stale Firestore doc says otherwise
        val stalePermanent = UserProfile(
            uid = "perm_1",
            email = "punkfranuk@gmail.com",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.BLOCKED.wireValue
        )
        assertEquals(UserRole.ADMIN, stalePermanent.resolvedRole())
        assertEquals(UserStatus.APPROVED, stalePermanent.resolvedStatus())
        assertTrue(stalePermanent.isProtectedAdmin())

        val protectedDefault = UserProfile(
            uid = "boot_2",
            email = "testtraveler23@gmail.com",
            role = UserRole.ADMIN.wireValue,
            status = UserStatus.PENDING.wireValue
        )
        assertEquals(UserStatus.APPROVED, protectedDefault.resolvedStatus())
        assertTrue(protectedDefault.isProtectedAdmin())

        // Legacy /users/{uid} doc with blank status grandfathers to APPROVED
        val legacyUser = UserProfile(
            uid = "legacy_1",
            email = "legacy@example.com",
            role = UserRole.VOLUNTEER.wireValue,
            status = ""
        )
        assertEquals(UserStatus.APPROVED, legacyUser.resolvedStatus())
        assertEquals(UserStatus.APPROVED, UserStatus.fromRaw(null))
        assertEquals(UserStatus.APPROVED, UserStatus.fromRaw(""))
    }

    @Test
    fun `pending volunteer has zero catalog reads, blind-drop creates unverified pet, and cannot edit or delete`() = runTest(testDispatcher) {
        val pendingProfile = UserProfile(
            uid = "vol_pending",
            displayName = "New Rescuer",
            email = "new@example.com",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.PENDING.wireValue
        )
        val repo = FakePawGuardRepository(
            actorUid = "vol_pending",
            actorName = "New Rescuer",
            initialProfile = pendingProfile,
            initialAnimals = listOf(verifiedAnimal),
            initialUsers = listOf(pendingProfile)
        )
        val vm = createViewModel(
            repo = repo,
            uid = "vol_pending",
            authIdentity = AuthUserIdentity("vol_pending", "new@example.com", isEmailVerified = true)
        )
        val snackbars = mutableListOf<String>()
        activateStreams(vm, snackbars)

        assertEquals(AccountAccessState.PENDING, vm.accountStatus.value)
        assertEquals("Pending users must never subscribe to /animals", 0, repo.observeAnimalsSubscriptions)
        val listState = vm.animalsState.value as? UiState.Success
        assertNotNull(listState)
        assertTrue("Pending user catalog must remain empty", listState!!.data.isEmpty())

        // Blind-drop create succeeds with createdByApprovedUser == false and toast notice
        var createdId: String? = null
        vm.saveAnimal(
            existingAnimal = null,
            updatedRecord = AnimalRecord(
                name = "Stray Puppy",
                species = AnimalSpecies.DOG.name,
                status = AnimalStatus.ON_STREET.name,
                locationLabel = "Train Station"
            ),
            newMediaDrafts = emptyList(),
            existingPhotoCount = 0,
            existingVideoCount = 0
        ) { id -> createdId = id }
        advanceUntilIdle()

        assertNotNull("Pending user should be able to create a new pet record", createdId)
        val saved = repo.currentAnimals().first { it.id == createdId }
        assertFalse("Pet created by pending user must be flagged unverified", saved.createdByApprovedUser)
        assertEquals(EnStrings.pendingDropSavedMessage, snackbars.last())

        // Pending user cannot edit, change status, or delete existing animals
        var editFired = false
        vm.saveAnimal(saved, saved.copy(name = "Edited"), emptyList(), 0, 0) { editFired = true }
        vm.updateStatus(saved, AnimalStatus.IN_FOSTER)
        var deleteFired = false
        vm.deleteAnimal(saved) { deleteFired = true }
        advanceUntilIdle()

        assertFalse(editFired)
        assertFalse(deleteFired)
        assertEquals("Stray Puppy", repo.currentAnimals().first { it.id == createdId }.name)
    }

    @Test
    fun `blocked user loses live catalog access, clears session state, and cannot write`() = runTest(testDispatcher) {
        val volunteerProfile = UserProfile(
            uid = "vol_live",
            displayName = "Active Volunteer",
            email = "active@example.com",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.APPROVED.wireValue
        )
        val repo = FakePawGuardRepository(
            actorUid = "vol_live",
            actorName = "Active Volunteer",
            initialProfile = volunteerProfile,
            initialAnimals = listOf(verifiedAnimal),
            initialUsers = listOf(volunteerProfile)
        )
        val vm = createViewModel(
            repo = repo,
            uid = "vol_live",
            authIdentity = AuthUserIdentity("vol_live", "active@example.com", isEmailVerified = true)
        )
        val snackbars = mutableListOf<String>()
        activateStreams(vm, snackbars)

        assertEquals(AccountAccessState.APPROVED, vm.accountStatus.value)
        assertEquals(1, (vm.animalsState.value as UiState.Success).data.size)

        vm.openDetail(verifiedAnimal.id)
        assertEquals(PawGuardSubScreen.Detail(verifiedAnimal.id), vm.subScreen.value)

        // Admin blocks this volunteer in real time
        repo.setUserProfile(
            volunteerProfile.copy(
                status = UserStatus.BLOCKED.wireValue,
                blockReason = "Spam submissions"
            )
        )
        advanceUntilIdle()

        assertEquals(AccountAccessState.BLOCKED, vm.accountStatus.value)
        assertEquals(PawGuardSubScreen.None, vm.subScreen.value)
        assertTrue((vm.animalsState.value as UiState.Success).data.isEmpty())

        // Blocked user cannot create new pets
        var createdWhileBlocked = false
        vm.saveAnimal(null, verifiedAnimal.copy(id = "", name = "Blocked Pet"), emptyList(), 0, 0) {
            createdWhileBlocked = true
        }
        advanceUntilIdle()
        assertFalse(createdWhileBlocked)
        assertEquals(EnStrings.blockedAccountTitle, snackbars.last())
    }

    @Test
    fun `admin moderation approves, blocks with reason, unblocks, promotes, and enforces self and protected admin guards`() = runTest(testDispatcher) {
        val adminProfile = UserProfile(
            uid = "admin_perm",
            displayName = "Primary Admin",
            email = "punkfranuk@gmail.com",
            role = UserRole.ADMIN.wireValue,
            status = UserStatus.APPROVED.wireValue
        )
        val secondDefaultAdmin = UserProfile(
            uid = "admin_boot",
            displayName = "Default Admin",
            email = "testtraveler23@gmail.com",
            role = UserRole.ADMIN.wireValue,
            status = UserStatus.APPROVED.wireValue
        )
        val pendingVol = UserProfile(
            uid = "vol_p",
            displayName = "Pending Vol",
            email = "pending@example.com",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.PENDING.wireValue
        )
        val approvedVol = UserProfile(
            uid = "vol_a",
            displayName = "Approved Vol",
            email = "approved@example.com",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.APPROVED.wireValue
        )
        val regularAdmin = UserProfile(
            uid = "admin_reg",
            displayName = "Promoted Admin",
            email = "promoted@example.com",
            role = UserRole.ADMIN.wireValue,
            status = UserStatus.APPROVED.wireValue
        )

        val repo = FakePawGuardRepository(
            actorUid = "admin_perm",
            actorName = "Primary Admin",
            initialProfile = adminProfile,
            initialAnimals = listOf(verifiedAnimal, unverifiedAnimal),
            initialUsers = listOf(adminProfile, secondDefaultAdmin, pendingVol, approvedVol, regularAdmin)
        )
        val vm = createViewModel(
            repo = repo,
            uid = "admin_perm",
            authIdentity = AuthUserIdentity("admin_perm", "punkfranuk@gmail.com", isEmailVerified = true)
        )
        val snackbars = mutableListOf<String>()
        activateStreams(vm, snackbars)

        assertTrue(vm.isActiveAdmin.value)

        // 1. Self-lockout prevented
        vm.blockUser(adminProfile, "Self")
        advanceUntilIdle()
        assertEquals(EnStrings.selfLockoutBlockedMessage, snackbars.last())

        // 2. Protected default admin cannot be demoted or blocked
        vm.updateUserRole(secondDefaultAdmin, UserRole.VOLUNTEER)
        advanceUntilIdle()
        assertEquals(EnStrings.protectedAdminLockedMessage, snackbars.last())

        vm.blockUser(secondDefaultAdmin, "Attempt")
        advanceUntilIdle()
        assertEquals(EnStrings.protectedAdminLockedMessage, snackbars.last())

        // 3. Cannot promote pending volunteer before approval
        vm.updateUserRole(pendingVol, UserRole.ADMIN)
        advanceUntilIdle()
        assertEquals(EnStrings.approveBeforePromoteMessage, snackbars.last())

        // 4. Approve pending volunteer
        vm.approveUser(pendingVol)
        advanceUntilIdle()
        assertTrue(repo.recordedActions.contains(ActivityAction.USER_APPROVED))
        assertEquals(UserStatus.APPROVED.wireValue, vm.teamUsers.value.first { it.uid == "vol_p" }.status)

        // 5. Block approved volunteer with reason, then unblock
        vm.blockUser(approvedVol, "Duplicate reports")
        advanceUntilIdle()
        assertTrue(repo.recordedActions.contains(ActivityAction.USER_BLOCKED))
        val blockedTarget = vm.teamUsers.value.first { it.uid == "vol_a" }
        assertEquals(UserStatus.BLOCKED.wireValue, blockedTarget.status)
        assertEquals("Duplicate reports", blockedTarget.blockReason)

        vm.unblockUser(blockedTarget)
        advanceUntilIdle()
        assertTrue(repo.recordedActions.contains(ActivityAction.USER_UNBLOCKED))
        assertEquals(UserStatus.APPROVED.wireValue, vm.teamUsers.value.first { it.uid == "vol_a" }.status)

        // 6. Promote approved volunteer to ADMIN & demote non-protected admin to VOLUNTEER
        val unblockedVol = vm.teamUsers.value.first { it.uid == "vol_a" }
        vm.updateUserRole(unblockedVol, UserRole.ADMIN)
        advanceUntilIdle()
        assertEquals(UserRole.ADMIN.wireValue, vm.teamUsers.value.first { it.uid == "vol_a" }.role)

        vm.updateUserRole(regularAdmin, UserRole.VOLUNTEER)
        advanceUntilIdle()
        assertEquals(UserRole.VOLUNTEER.wireValue, vm.teamUsers.value.first { it.uid == "admin_reg" }.role)

        // 7. Unverified filter chip returns only createdByApprovedUser == false records
        assertEquals(2, vm.filteredAnimals.value.size)
        vm.toggleUnverifiedOnly()
        advanceUntilIdle()
        assertEquals(listOf("anm_unverified_2"), vm.filteredAnimals.value.map { it.id })
    }

    @Test
    fun `pending user submitted pet is visible in animalsState and filteredAnimals for approved volunteers, viewers, and admins`() = runTest(testDispatcher) {
        val rolesToVerify = listOf(
            Triple("vol_confirmed", UserRole.VOLUNTEER, "confirmed.vol@example.com"),
            Triple("viewer_confirmed", UserRole.VIEWER, "confirmed.viewer@example.com"),
            Triple("admin_confirmed", UserRole.ADMIN, "punkfranuk@gmail.com")
        )

        for ((uid, role, email) in rolesToVerify) {
            val profile = UserProfile(
                uid = uid,
                displayName = "Confirmed ${role.name}",
                email = email,
                role = role.wireValue,
                status = UserStatus.APPROVED.wireValue
            )
            val repo = FakePawGuardRepository(
                actorUid = uid,
                actorName = profile.displayName,
                initialProfile = profile,
                initialAnimals = listOf(verifiedAnimal, unverifiedAnimal),
                initialUsers = listOf(profile)
            )
            val vm = createViewModel(
                repo = repo,
                uid = uid,
                authIdentity = AuthUserIdentity(uid, profile.displayName, email, isEmailVerified = true)
            )
            activateStreams(vm, mutableListOf())

            assertEquals(AccountAccessState.APPROVED, vm.accountStatus.value)
            val loadedIds = (vm.animalsState.value as UiState.Success).data.map { it.id }
            assertTrue("${role.name} must load unverified pending-user pet", unverifiedAnimal.id in loadedIds)
            assertTrue("${role.name} default filtered map/list must include pending-user pet", unverifiedAnimal.id in vm.filteredAnimals.value.map { it.id })

            vm.toggleUnverifiedOnly()
            advanceUntilIdle()
            assertEquals(
                listOf(unverifiedAnimal.id),
                vm.filteredAnimals.value.map { it.id }
            )
        }
    }

    @Test
    fun `openEditor without explicit coordinates uses persisted map center instead of default Kyiv`() = runTest(testDispatcher) {
        val prefs = context.getSharedPreferences("map_center_preferences", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("last_latitude", "49.8397")
            .putString("last_longitude", "24.0297")
            .commit()

        try {
            val pendingProfile = UserProfile(
                uid = "vol_pending_lviv",
                displayName = "Pending Lviv Rescuer",
                email = "lviv.pending@example.com",
                role = UserRole.VOLUNTEER.wireValue,
                status = UserStatus.PENDING.wireValue
            )
            val repo = FakePawGuardRepository(
                actorUid = "vol_pending_lviv",
                actorName = "Pending Lviv Rescuer",
                initialProfile = pendingProfile,
                initialAnimals = emptyList()
            )
            val vm = createViewModel(
                repo = repo,
                uid = "vol_pending_lviv",
                authIdentity = AuthUserIdentity("vol_pending_lviv", "Pending Lviv Rescuer", "lviv.pending@example.com", isEmailVerified = true)
            )
            activateStreams(vm, mutableListOf())

            vm.openEditor(animalId = null)
            val editorScreen = vm.subScreen.value as PawGuardSubScreen.Editor
            assertEquals(49.8397, editorScreen.lat, 0.0001)
            assertEquals(24.0297, editorScreen.lon, 0.0001)

            // Explicit map update takes precedence over persisted prefs
            vm.updateLastMapCenter(46.4825, 30.7233)
            vm.openEditor(animalId = null)
            val updatedEditor = vm.subScreen.value as PawGuardSubScreen.Editor
            assertEquals(46.4825, updatedEditor.lat, 0.0001)
            assertEquals(30.7233, updatedEditor.lon, 0.0001)
        } finally {
            prefs.edit().clear().commit()
        }
    }
}
