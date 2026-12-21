package com.example

import android.content.Context
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserIdentity
import com.example.data.PawGuardRepositoryContract
import com.example.data.TeamBadgeInfo
import com.example.fakes.FakeAuthIdentityProvider
import com.example.fakes.FakeConnectivitySource
import com.example.fakes.FakeLanguagePreferences
import com.example.fakes.FakeMedicalCardAiService
import com.example.fakes.FakePawGuardRepository
import com.example.fakes.FakeReportExportContract
import com.example.localization.AppLanguage
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.model.AccountAccessState
import com.example.model.AnimalRecord
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.UserStatus
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AnimalEditorScreen
import com.example.ui.theme.PawGuardTheme
import com.example.model.UiState
import com.example.viewmodel.AiParseState
import com.example.viewmodel.PawGuardTab
import com.example.viewmodel.PawGuardViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminTeamsLifecycleE2ETest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val storesToClear = mutableListOf<ViewModelStore>()

    @After
    fun tearDown() {
        storesToClear.forEach { it.clear() }
        storesToClear.clear()
    }

    private fun buildTestViewModel(
        repo: PawGuardRepositoryContract,
        uid: String,
        email: String,
        languagePrefs: FakeLanguagePreferences = FakeLanguagePreferences(AppLanguage.EN),
        store: ViewModelStore = ViewModelStore().also { storesToClear.add(it) }
    ): PawGuardViewModel {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return PawGuardViewModel(
                    repository = repo,
                    aiService = FakeMedicalCardAiService(),
                    connectivityMonitor = FakeConnectivitySource(true),
                    languagePreferences = languagePrefs,
                    currentUserId = uid,
                    appContext = context,
                    authIdentityProvider = FakeAuthIdentityProvider(
                        AuthUserIdentity(uid = uid, email = email, isEmailVerified = true)
                    ),
                    reportExporter = FakeReportExportContract()
                ) as T
            }
        }
        return ViewModelProvider(store, factory)[PawGuardViewModel::class.java]
    }

    @Test
    fun adminTeamsLifecycle_createEditAssignRenameWhileAssignedMultiAssignUnassignDeactivate() {
        val adminProfile = UserProfile(
            id = "admin_e2e",
            uid = "admin_e2e",
            displayName = "Admin Coordinator",
            email = "admin@pawguard.test",
            role = UserRole.ADMIN.wireValue,
            status = UserStatus.APPROVED.wireValue
        )
        val volunteerProfile = UserProfile(
            id = "vol_e2e",
            uid = "vol_e2e",
            displayName = "Olena Volunteer",
            email = "olena@pawguard.test",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.APPROVED.wireValue,
            teamIds = emptyList()
        )
        val repo = FakePawGuardRepository(
            actorUid = adminProfile.uid,
            actorName = adminProfile.displayName,
            initialProfile = adminProfile,
            initialUsers = listOf(adminProfile, volunteerProfile),
            initialAnimals = emptyList()
        )
        val langPrefs = FakeLanguagePreferences(AppLanguage.EN)
        val vm = buildTestViewModel(
            repo = repo,
            uid = adminProfile.uid,
            email = adminProfile.email,
            languagePrefs = langPrefs
        )

        composeTestRule.setContent {
            val teamsList by vm.teamsList.collectAsStateWithLifecycle()
            val teamUsers by vm.teamUsers.collectAsStateWithLifecycle()
            val userRole by vm.currentUserRole.collectAsStateWithLifecycle()
            val accountStatus by vm.accountStatus.collectAsStateWithLifecycle()
            // Keep accountStatus subscribed just like PawGuardAuthenticatedShell
            val _status = accountStatus
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AdminDashboardScreen(
                        animals = emptyList(),
                        users = teamUsers,
                        activityLogs = emptyList(),
                        currentUserRole = userRole,
                        currentUserId = adminProfile.uid,
                        isExporting = false,
                        onUpdateUserRole = { _, _ -> },
                        onExportPdf = {},
                        onExportCsv = {},
                        teams = teamsList,
                        onCreateTeamWithResult = { id, name, onResult ->
                            vm.createTeam(id, name, onResult)
                        },
                        onUpdateTeam = { id, name, active ->
                            vm.updateTeam(id, name, active)
                        },
                        onUpdateUserTeams = { target, teamIds ->
                            vm.updateUserTeams(target, teamIds)
                        }
                    )
                }
            }
        }

        vm.selectTab(PawGuardTab.ADMIN)
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            vm.accountStatus.value == AccountAccessState.APPROVED &&
                vm.teamUsers.value.any { it.uid == volunteerProfile.uid }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_dashboard_screen").assertIsDisplayed()

        // 1. Create Team A & Team B (verifying auto-generated Team ID slug)
        composeTestRule.onNodeWithTag("admin_dashboard_screen")
            .performScrollToNode(hasTestTag("admin_teams_section"))
        composeTestRule.onNodeWithTag("admin_new_team_name_input").performTextInput("Alpha Rescue")
        composeTestRule.onNodeWithTag("admin_create_team_btn").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            vm.teamsMap.value.containsKey("alpha_rescue")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_team_name_alpha_rescue")
            .assertExists()
            .assertTextContains("Alpha Rescue")

        composeTestRule.onNodeWithTag("admin_new_team_name_input").performTextInput("Beta Patrol")
        composeTestRule.onNodeWithTag("admin_create_team_btn").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            vm.teamsMap.value.containsKey("beta_patrol")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_team_name_beta_patrol")
            .assertExists()
            .assertTextContains("Beta Patrol")

        // 2. Edit (rename) Team A
        composeTestRule.onNodeWithTag("admin_rename_team_alpha_rescue").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_rename_team_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_rename_team_input").performTextReplacement("Alpha Squad")
        composeTestRule.onNodeWithTag("admin_rename_team_save_btn").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            vm.teamsMap.value["alpha_rescue"]?.name == "Alpha Squad"
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_team_name_alpha_rescue")
            .assertTextContains("Alpha Squad")

        // 3. Assign Team A to volunteer
        composeTestRule.onNodeWithTag("admin_dashboard_screen")
            .performScrollToNode(hasTestTag("admin_user_directory_section"))
        composeTestRule.onNodeWithTag("admin_user_search_input").performTextInput("olena@pawguard.test")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_edit_teams_btn_vol_e2e").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_edit_teams_modal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_team_checkbox_alpha_rescue").performClick()
        composeTestRule.onNodeWithTag("admin_save_user_teams_btn").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            vm.teamUsers.value.firstOrNull { it.uid == "vol_e2e" }?.teamIds == listOf("alpha_rescue")
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("admin_user_team_badge_vol_e2e_alpha_rescue", useUnmergedTree = true)
            .assertExists()
        assertEquals(listOf("alpha_rescue"), vm.teamUsers.value.first { it.uid == "vol_e2e" }.teamIds)

        // 4. Edit (rename) Team A WHILE already assigned -> assignment stays valid with updated name
        composeTestRule.onNodeWithTag("admin_dashboard_screen")
            .performScrollToNode(hasTestTag("admin_teams_section"))
        composeTestRule.onNodeWithTag("admin_rename_team_alpha_rescue").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_rename_team_input").performTextReplacement("Alpha Prime")
        composeTestRule.onNodeWithTag("admin_rename_team_save_btn").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            vm.teamsMap.value["alpha_rescue"]?.name == "Alpha Prime"
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("admin_dashboard_screen")
            .performScrollToNode(hasTestTag("admin_user_directory_section"))
        composeTestRule.onNodeWithTag("admin_user_team_badge_vol_e2e_alpha_rescue", useUnmergedTree = true)
            .assertExists()
            .assertTextContains("Alpha Prime", substring = true)
        assertEquals(listOf("alpha_rescue"), vm.teamUsers.value.first { it.uid == "vol_e2e" }.teamIds)

        // 5. Multi-assign: keep Team A (renamed) and add Team B simultaneously
        composeTestRule.onNodeWithTag("admin_edit_teams_btn_vol_e2e").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_team_checkbox_beta_patrol").performClick()
        composeTestRule.onNodeWithTag("admin_save_user_teams_btn").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            vm.teamUsers.value.firstOrNull { it.uid == "vol_e2e" }?.teamIds?.sorted() == listOf("alpha_rescue", "beta_patrol")
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("admin_user_team_badge_vol_e2e_alpha_rescue", useUnmergedTree = true)
            .assertExists()
            .assertTextContains("Alpha Prime", substring = true)
        composeTestRule.onNodeWithTag("admin_user_team_badge_vol_e2e_beta_patrol", useUnmergedTree = true)
            .assertExists()
            .assertTextContains("Beta Patrol", substring = true)
        assertEquals(
            listOf("alpha_rescue", "beta_patrol"),
            vm.teamUsers.value.first { it.uid == "vol_e2e" }.teamIds.sorted()
        )

        // 6. Unassign Team A (Team B remains), then unassign Team B (empty)
        composeTestRule.onNodeWithTag("admin_edit_teams_btn_vol_e2e").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_team_checkbox_alpha_rescue").performClick()
        composeTestRule.onNodeWithTag("admin_save_user_teams_btn").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("admin_user_team_badge_vol_e2e_alpha_rescue", useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule.onNodeWithTag("admin_user_team_badge_vol_e2e_beta_patrol", useUnmergedTree = true)
            .assertIsDisplayed()
        assertEquals(listOf("beta_patrol"), vm.teamUsers.value.first { it.uid == "vol_e2e" }.teamIds)

        composeTestRule.onNodeWithTag("admin_edit_teams_btn_vol_e2e").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_team_checkbox_beta_patrol").performClick()
        composeTestRule.onNodeWithTag("admin_save_user_teams_btn").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("admin_user_team_badge_vol_e2e_beta_patrol", useUnmergedTree = true)
            .assertDoesNotExist()
        assertEquals(emptyList<String>(), vm.teamUsers.value.first { it.uid == "vol_e2e" }.teamIds)

        // 7. Soft-delete (deactivate) Team B per v1 rules -> Inactive badge appears -> reactivate
        composeTestRule.onNodeWithTag("admin_dashboard_screen")
            .performScrollToNode(hasTestTag("admin_teams_section"))
        composeTestRule.onNodeWithTag("admin_toggle_team_beta_patrol").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_team_inactive_badge_beta_patrol").assertIsDisplayed()

        composeTestRule.onNodeWithTag("admin_toggle_team_beta_patrol").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_team_inactive_badge_beta_patrol").assertDoesNotExist()
    }

    @Test
    fun sessionStoreViewModel_preservesStoreOnSameUid_andCreatesFreshStoreAfterSignOut() {
        val holder = SessionStoreViewModel()
        val firstOwner = holder.storeOwnerFor("same_uid_1")
        val sameOwnerOnRecompose = holder.storeOwnerFor("same_uid_1")
        assertSame(
            "Same authenticated session (e.g. rotation) should reuse its ViewModelStore",
            firstOwner.viewModelStore,
            sameOwnerOnRecompose.viewModelStore
        )

        // Simulate sign-out -> immediate re-login with the exact same UID
        holder.clearSession()
        val secondOwner = holder.storeOwnerFor("same_uid_1")
        assertNotSame(
            "Re-login after sign-out with the same UID must allocate a fresh ViewModelStore",
            firstOwner.viewModelStore,
            secondOwner.viewModelStore
        )
        holder.clearSession()
    }

    @Test
    fun signOutAndImmediateReloginSameUid_recoversCleanlyWithoutEternalSpinner() {
        val profile = UserProfile(
            id = "vol_relogin",
            uid = "vol_relogin",
            displayName = "Returning Volunteer",
            email = "returning@pawguard.test",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.APPROVED.wireValue
        )
        var failFirstProfileObserve = false
        val baseRepo = FakePawGuardRepository(
            actorUid = profile.uid,
            actorName = profile.displayName,
            initialProfile = profile,
            initialAnimals = emptyList()
        )
        val repo = object : PawGuardRepositoryContract by baseRepo {
            override fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
                if (failFirstProfileObserve) {
                    failFirstProfileObserve = false
                    throw IllegalStateException("Transient PERMISSION_DENIED during auth handoff")
                }
                baseRepo.observeUserProfile(uid).collect { emit(it) }
            }
        }
        val langPrefs = FakeLanguagePreferences(AppLanguage.EN)
        val createdVms = mutableListOf<PawGuardViewModel>()
        var currentUserId by mutableStateOf<String?>(profile.uid)

        composeTestRule.setContent {
            PawGuardTheme {
                PawGuardSessionGate(
                    currentUserId = currentUserId,
                    language = AppLanguage.EN,
                    languagePreferences = langPrefs,
                    deepLinkAnimalId = null,
                    onDeepLinkConsumed = {},
                    onLanguageChange = {},
                    onAuthSuccess = { currentUserId = profile.uid },
                    authContentOverride = {
                        Button(
                            onClick = { currentUserId = profile.uid },
                            modifier = Modifier.testTag("test_relogin_button")
                        ) {
                            Text("Re-login")
                        }
                    },
                    viewModelProvider = { uid ->
                        buildTestViewModel(repo = repo, uid = uid, email = profile.email, languagePrefs = langPrefs)
                            .also { createdVms.add(it) }
                    },
                    onSignOutOverride = {
                        currentUserId = null
                    }
                )
            }
        }

        // First authenticated session loads cleanly
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            createdVms.isNotEmpty() && createdVms.last().accountStatus.value == AccountAccessState.APPROVED
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_animals").assertIsDisplayed()
        composeTestRule.onNodeWithTag("account_loading_state").assertDoesNotExist()
        assertEquals(AccountAccessState.APPROVED, createdVms.last().accountStatus.value)

        // Exit (sign out)
        composeTestRule.onNodeWithTag("topbar_logout_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("test_relogin_button").assertIsDisplayed()

        // First login immediately after exit (even with a transient Firestore error on initial subscribe!)
        failFirstProfileObserve = true
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNodeWithTag("test_relogin_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(100L)
        ShadowLooper.idleMainLooper(500L, TimeUnit.MILLISECONDS)
        composeTestRule.mainClock.advanceTimeBy(500L)
        ShadowLooper.idleMainLooper(500L, TimeUnit.MILLISECONDS)
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            ShadowLooper.idleMainLooper(200L, TimeUnit.MILLISECONDS)
            createdVms.size == 2 && createdVms[1].accountStatus.value == AccountAccessState.APPROVED
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("nav_tab_animals").assertIsDisplayed()
        composeTestRule.onNodeWithTag("account_loading_state").assertDoesNotExist()
        assertEquals(2, createdVms.size)
        assertNotSame(createdVms[0], createdVms[1])
    }

    @Test
    fun externalTeamCreatedAndAssigned_reloadsTeamsDirectoryAndShowsTeamSelectorInEditor() {
        val initialProfile = UserProfile(
            id = "admin_sync",
            uid = "admin_sync",
            displayName = "Admin",
            email = "admin@pawguard.test",
            role = UserRole.ADMIN.wireValue,
            status = UserStatus.APPROVED.wireValue,
            teamIds = emptyList()
        )
        val existingAnimal = AnimalRecord(
            id = "animal_1231213",
            name = "1231213",
            age = "5",
            teamId = null,
            isPrivate = false
        )
        val repo = FakePawGuardRepository(
            actorUid = initialProfile.uid,
            actorName = initialProfile.displayName,
            initialProfile = initialProfile,
            initialUsers = listOf(initialProfile),
            initialAnimals = listOf(existingAnimal)
        )
        val vm = buildTestViewModel(repo = repo, uid = initialProfile.uid, email = initialProfile.email)

        composeTestRule.setContent {
            val teamsMap by vm.teamsMap.collectAsStateWithLifecycle()
            val userTeamIds by vm.userTeamIds.collectAsStateWithLifecycle()
            val accountStatus by vm.accountStatus.collectAsStateWithLifecycle()
            val _keepAlive = accountStatus
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = existingAnimal,
                        existingMedia = emptyList(),
                        initialLat = 48.9226,
                        initialLon = 24.7111,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { _, _, _, _ -> },
                        onBack = {},
                        userTeamIds = userTeamIds,
                        teamsMap = teamsMap
                    )
                }
            }
        }

        // Initially user has 0 teams -> Team selector is hidden
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            vm.accountStatus.value == AccountAccessState.APPROVED
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_team_selector").assertDoesNotExist()

        // Simulate creating "Рудий Пес" on Web and assigning it to this user
        repo.setTeams(listOf(TeamBadgeInfo(id = "rudyi_pes", name = "Рудий Пес", isActive = true)))
        repo.setUserProfile(initialProfile.copy(teamIds = listOf("rudyi_pes")))

        // ViewModel automatically reloads teams directory when userTeamIds updates
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            vm.teamsMap.value["rudyi_pes"]?.name == "Рудий Пес"
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("editor_team_selector")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("editor_team_option_rudyi_pes")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Рудий Пес")
    }

    @Test
    fun adminSeesAllAnimalsIncludingOtherTeamPrivateCards_whileNonAdminDoesNot() {
        val adminProfile = UserProfile(
            id = "admin_all",
            uid = "admin_all",
            displayName = "Admin User",
            email = "admin@pawguard.test",
            role = UserRole.ADMIN.wireValue,
            status = UserStatus.APPROVED.wireValue,
            teamIds = emptyList()
        )
        val volunteerProfile = UserProfile(
            id = "vol_other",
            uid = "vol_other",
            displayName = "Volunteer",
            email = "vol@pawguard.test",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.APPROVED.wireValue,
            teamIds = listOf("team_alpha")
        )
        val publicUnassigned = AnimalRecord(
            id = "animal_public_none",
            name = "Stray No Team",
            teamId = null,
            isPrivate = false
        )
        val publicTeamA = AnimalRecord(
            id = "animal_public_a",
            name = "Alpha Public",
            teamId = "team_alpha",
            isPrivate = false
        )
        val privateTeamB = AnimalRecord(
            id = "animal_private_b",
            name = "Beta Private Secret",
            teamId = "team_beta",
            isPrivate = true
        )
        val teams = listOf(
            TeamBadgeInfo(id = "team_alpha", name = "Alpha Rescue", isActive = true),
            TeamBadgeInfo(id = "team_beta", name = "Beta Rescue", isActive = true)
        )

        val adminRepo = FakePawGuardRepository(
            actorUid = adminProfile.uid,
            actorName = adminProfile.displayName,
            initialProfile = adminProfile,
            initialUsers = listOf(adminProfile, volunteerProfile),
            initialAnimals = listOf(publicUnassigned, publicTeamA, privateTeamB)
        ).also { it.setTeams(teams) }
        val adminVm = buildTestViewModel(repo = adminRepo, uid = adminProfile.uid, email = adminProfile.email)

        val volRepo = FakePawGuardRepository(
            actorUid = volunteerProfile.uid,
            actorName = volunteerProfile.displayName,
            initialProfile = volunteerProfile,
            initialUsers = listOf(adminProfile, volunteerProfile),
            initialAnimals = listOf(publicUnassigned, publicTeamA, privateTeamB)
        ).also { it.setTeams(teams) }
        val volVm = buildTestViewModel(repo = volRepo, uid = volunteerProfile.uid, email = volunteerProfile.email)

        composeTestRule.setContent {
            val adminAnimals by adminVm.animalsState.collectAsStateWithLifecycle()
            val volAnimals by volVm.animalsState.collectAsStateWithLifecycle()
            val adminTeams by adminVm.teamsMap.collectAsStateWithLifecycle()
            val adminTeamIds by adminVm.userTeamIds.collectAsStateWithLifecycle()
            val _keepAlive = Pair(adminAnimals, volAnimals)
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = privateTeamB,
                        existingMedia = emptyList(),
                        initialLat = 48.9226,
                        initialLon = 24.7111,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { _, _, _, _ -> },
                        onBack = {},
                        userRole = UserRole.ADMIN,
                        userTeamIds = adminTeamIds,
                        teamsMap = adminTeams
                    )
                }
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            val adminReady = (adminVm.animalsState.value as? UiState.Success)?.data?.size == 3
            val volReady = (volVm.animalsState.value as? UiState.Success)?.data?.size == 2
            adminReady && volReady && adminVm.teamsMap.value.size == 2
        }
        composeTestRule.waitForIdle()

        val adminIds = (adminVm.animalsState.value as UiState.Success).data.map { it.id }.toSet()
        val volIds = (volVm.animalsState.value as UiState.Success).data.map { it.id }.toSet()
        assertEquals(setOf("animal_public_none", "animal_public_a", "animal_private_b"), adminIds)
        assertEquals(setOf("animal_public_none", "animal_public_a"), volIds)

        // Admin with userTeamIds = [] still sees No team + BOTH active teams in Add/Edit Animal
        composeTestRule.onNodeWithTag("editor_team_selector")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("editor_team_option_none")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("editor_team_option_team_alpha")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Alpha Rescue")
        composeTestRule.onNodeWithTag("editor_team_option_team_beta")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Beta Rescue")
    }
}
