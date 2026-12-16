package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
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
import com.example.firebase.FirebaseEmulatorConfig
import com.example.localization.AppLanguage
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.PERMANENT_ADMIN_EMAIL
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.UserStatus
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AnimalsListScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BlockedAccountScreen
import com.example.ui.screens.RescueMapScreen
import com.example.ui.theme.PawGuardTheme
import com.example.viewmodel.AnimalFilters
import com.example.viewmodel.PawGuardViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fast, isolated Robolectric Compose UI test suite covering RBAC & Moderation screens,
 * pending blind-drop UI, unverified pet badge/filter, blocked account lockout screen,
 * Admin User Directory moderation & self/protected-admin guards, Email/Password Auth form,
 * and top-right Logout + live session lockout in [PawGuardAuthenticatedShell].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RbacUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val storesToClear = mutableListOf<ViewModelStore>()

    @After
    fun tearDown() {
        storesToClear.forEach { it.clear() }
        storesToClear.clear()
        FirebaseEmulatorConfig.resetForTest()
    }

    private fun createViewModel(
        repo: FakePawGuardRepository,
        uid: String,
        email: String,
        displayName: String = "Test User",
        emailVerified: Boolean = true,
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
                            isEmailVerified = emailVerified
                        )
                    )
                ) as T
            }
        }
        return ViewModelProvider(store, factory)[PawGuardViewModel::class.java]
    }

    @Test
    fun pendingUser_animalsList_enforcesBlindDropEmptyStateAndSubmitCta() {
        var addAnimalClicked = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalsListScreen(
                        animals = emptyList(),
                        totalAnimalsCount = 0,
                        filters = AnimalFilters(),
                        userRole = UserRole.VOLUNTEER,
                        isExporting = false,
                        onSearchChange = {},
                        onStatusFilterChange = {},
                        onSpeciesFilterChange = {},
                        onToggleUrgentOnly = {},
                        onUpdateAnimalStatus = { _, _ -> },
                        onOpenAnimalDetail = {},
                        onAddAnimal = { addAnimalClicked = true },
                        onExportCsv = {},
                        onExportPdf = {},
                        isPendingUser = true
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pending_animals_empty_state").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pending_approval_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("animals_search_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("unverified_filter_chip").assertDoesNotExist()

        composeTestRule.onNodeWithTag("pending_submit_pet_cta")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        assertTrue("Pending blind-drop CTA must open the pet editor", addAnimalClicked)
    }

    @Test
    fun pendingUser_rescueMap_showsPendingBannerAndHidesCatalogSearch() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    RescueMapScreen(
                        animals = emptyList(),
                        filters = AnimalFilters(),
                        userRole = UserRole.VOLUNTEER,
                        onStatusFilterChange = {},
                        onToggleUrgentOnly = {},
                        onUpdateAnimalStatus = { _, _ -> },
                        onOpenAnimalDetail = {},
                        onAddAnimalAtLocation = { _, _ -> },
                        onShowMessage = {},
                        isPendingUser = true
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pending_approval_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("map_search_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("map_add_animal_fab").assertIsDisplayed()
    }

    @Test
    fun approvedUser_animalsList_displaysUnverifiedBadgeAndTogglesUnverifiedFilter() {
        var toggleCount = 0
        val unverifiedDog = AnimalRecord(
            id = "anm_unverified",
            name = "Bim",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.ON_STREET.name,
            age = "1 year",
            sex = AnimalSex.MALE.name,
            locationLabel = "Kyiv",
            createdByApprovedUser = false
        )
        val verifiedCat = AnimalRecord(
            id = "anm_verified",
            name = "Luna",
            species = AnimalSpecies.CAT.name,
            status = AnimalStatus.IN_SHELTER.name,
            age = "2 years",
            sex = AnimalSex.FEMALE.name,
            locationLabel = "Lviv",
            createdByApprovedUser = true
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalsListScreen(
                        animals = listOf(unverifiedDog, verifiedCat),
                        totalAnimalsCount = 2,
                        filters = AnimalFilters(),
                        userRole = UserRole.ADMIN,
                        isExporting = false,
                        onSearchChange = {},
                        onStatusFilterChange = {},
                        onSpeciesFilterChange = {},
                        onToggleUrgentOnly = {},
                        onUpdateAnimalStatus = { _, _ -> },
                        onOpenAnimalDetail = {},
                        onAddAnimal = {},
                        onExportCsv = {},
                        onExportPdf = {},
                        isPendingUser = false,
                        onToggleUnverifiedOnly = { toggleCount++ }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("animals_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pending_animals_empty_state").assertDoesNotExist()
        composeTestRule.onNodeWithTag("animals_lazy_list")
            .performScrollToNode(hasTestTag("animal_card_anm_unverified"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("unverified_submission_badge", useUnmergedTree = true)
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("unverified_filter_chip")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, toggleCount)
    }

    @Test
    fun blockedAccountScreen_displaysReasonAndTriggersSignOut() {
        var signedOut = false
        var profile by mutableStateOf(
            UserProfile(
                uid = "blocked_1",
                displayName = "Blocked Volunteer",
                email = "blocked.vol@pawguard.test",
                role = UserRole.VOLUNTEER.wireValue,
                status = UserStatus.BLOCKED.wireValue,
                blockReason = "Unverified duplicate reports"
            )
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    BlockedAccountScreen(
                        userProfile = profile,
                        currentLanguage = AppLanguage.EN,
                        onLanguageChange = {},
                        onSignOut = { signedOut = true }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("blocked_account_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("blocked.vol@pawguard.test").assertIsDisplayed()
        composeTestRule.onNodeWithTag("blocked_reason_box").assertIsDisplayed()
        composeTestRule.onNodeWithText("Unverified duplicate reports").assertIsDisplayed()

        composeTestRule.onNodeWithTag("blocked_logout_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        assertTrue("Blocked logout button must invoke onSignOut", signedOut)

        // Blank blockReason hides reason box cleanly
        profile = profile.copy(blockReason = "")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("blocked_reason_box").assertDoesNotExist()
    }

    @Test
    fun adminDashboardScreen_userDirectoryEnforcesGuardsAndExecutesModerationActions() {
        val selfAdmin = UserProfile(
            uid = "admin_self",
            displayName = "Current Coordinator",
            email = "coord@pawguard.test",
            role = UserRole.ADMIN.wireValue,
            status = UserStatus.APPROVED.wireValue
        )
        val protectedAdmin = UserProfile(
            uid = "admin_protected",
            displayName = "PawGuard Founder",
            email = PERMANENT_ADMIN_EMAIL,
            role = UserRole.ADMIN.wireValue,
            status = UserStatus.APPROVED.wireValue
        )
        val pendingVol = UserProfile(
            uid = "vol_pending",
            displayName = "New Applicant",
            email = "pending@pawguard.test",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.PENDING.wireValue
        )
        val approvedVol = UserProfile(
            uid = "vol_approved",
            displayName = "Active Rescuer",
            email = "approved@pawguard.test",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.APPROVED.wireValue
        )
        val blockedVol = UserProfile(
            uid = "vol_blocked",
            displayName = "Suspended User",
            email = "blocked@pawguard.test",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.BLOCKED.wireValue,
            blockReason = "Spam"
        )

        var approvedTarget: UserProfile? = null
        var blockedTarget: Pair<UserProfile, String>? = null
        var unblockedTarget: UserProfile? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AdminDashboardScreen(
                        animals = emptyList(),
                        users = listOf(selfAdmin, protectedAdmin, pendingVol, approvedVol, blockedVol),
                        activityLogs = emptyList(),
                        currentUserRole = UserRole.ADMIN,
                        currentUserId = selfAdmin.uid,
                        isExporting = false,
                        onUpdateUserRole = { _, _ -> },
                        onExportPdf = {},
                        onExportCsv = {},
                        onApproveUser = { approvedTarget = it },
                        onBlockUser = { user, reason -> blockedTarget = user to reason },
                        onUnblockUser = { unblockedTarget = it }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // Scroll LazyColumn down to User Directory section
        composeTestRule.onNodeWithTag("admin_dashboard_screen")
            .performScrollToNode(hasTestTag("admin_user_directory_section"))
        composeTestRule.waitForIdle()

        // 1. Self-lockout & protected admin guards: no block button, disabled role selector
        composeTestRule.onNodeWithTag("admin_user_search_input").performTextInput("coord@pawguard.test")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_user_card_admin_self").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_block_user_admin_self").assertDoesNotExist()
        composeTestRule.onNodeWithTag("user_role_dropdown_admin_self").assertIsNotEnabled()

        composeTestRule.onNodeWithTag("admin_user_search_input").performTextClearance()
        composeTestRule.onNodeWithTag("admin_user_search_input").performTextInput(PERMANENT_ADMIN_EMAIL)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_user_card_admin_protected").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_block_user_admin_protected").assertDoesNotExist()
        composeTestRule.onNodeWithTag("user_role_dropdown_admin_protected").assertIsNotEnabled()

        // 2. Pending filter -> Approve pending user
        composeTestRule.onNodeWithTag("admin_user_search_input").performTextClearance()
        composeTestRule.onNodeWithTag("admin_user_filter_pending").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_user_card_vol_pending").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_user_card_vol_approved").assertDoesNotExist()
        composeTestRule.onNodeWithTag("admin_approve_user_vol_pending").performClick()
        composeTestRule.waitForIdle()
        assertEquals(pendingVol.uid, approvedTarget?.uid)

        // 3. Approved filter -> Block approved volunteer via Block Reason dialog
        composeTestRule.onNodeWithTag("admin_user_filter_approved").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_user_search_input").performTextInput("approved@pawguard.test")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("user_role_dropdown_vol_approved").assertIsEnabled()
        composeTestRule.onNodeWithTag("admin_block_user_vol_approved").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("block_reason_input")
            .assertIsDisplayed()
            .performTextInput("  Off-topic spam  ")
        composeTestRule.onNodeWithTag("confirm_block_user_btn").performClick()
        composeTestRule.waitForIdle()
        assertEquals(approvedVol.uid, blockedTarget?.first?.uid)
        assertEquals("Off-topic spam", blockedTarget?.second)

        // 4. Blocked filter -> Unblock blocked volunteer
        composeTestRule.onNodeWithTag("admin_user_search_input").performTextClearance()
        composeTestRule.onNodeWithTag("admin_user_filter_blocked").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_user_card_vol_blocked").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_unblock_user_vol_blocked").performClick()
        composeTestRule.waitForIdle()
        assertEquals(blockedVol.uid, unblockedTarget?.uid)
    }

    @Test
    fun authScreen_emailPasswordTabsAndMismatchValidationWork() {
        // Prevent auto Credential Manager launch in Robolectric JVM
        FirebaseEmulatorConfig.configureEmulatorConnections(connectAuth = {}, connectFirestore = {})

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AuthScreen(
                        currentLanguage = AppLanguage.EN,
                        onLanguageChange = {},
                        onAuthSuccess = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // Sign-In mode default fields
        composeTestRule.onNodeWithTag("auth_tab_sign_in").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("email_auth_email_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("email_auth_password_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("email_sign_in_submit_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("forgot_password_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("email_auth_name_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("email_auth_confirm_password_input").assertDoesNotExist()

        // Switch to Sign-Up tab -> name & confirm password appear, forgot password hides
        composeTestRule.onNodeWithTag("auth_tab_sign_up").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("email_auth_name_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("email_auth_confirm_password_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("forgot_password_button").assertDoesNotExist()

        // Mismatched passwords show inline error without calling Firebase Auth
        composeTestRule.onNodeWithTag("email_auth_name_input").performScrollTo().performTextInput("Olena")
        composeTestRule.onNodeWithTag("email_auth_email_input").performScrollTo().performTextInput("olena@pawguard.test")
        composeTestRule.onNodeWithTag("email_auth_password_input").performScrollTo().performTextInput("Password123!")
        composeTestRule.onNodeWithTag("email_auth_confirm_password_input").performScrollTo().performTextInput("Different123!")
        composeTestRule.onNodeWithTag("email_sign_up_submit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(EnStrings.authPasswordMismatchError)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun authenticatedShell_topBarLogoutAndLiveBlockedLockoutTransition() {
        val repo = FakePawGuardRepository()
        val volunteerUid = "vol_live_shell"
        repo.setUserProfile(
            UserProfile(
                uid = volunteerUid,
                displayName = "Live Volunteer",
                email = "live.vol@pawguard.test",
                role = UserRole.VOLUNTEER.wireValue,
                status = UserStatus.PENDING.wireValue
            )
        )
        val languagePrefs = FakeLanguagePreferences(AppLanguage.EN)
        val viewModel = createViewModel(
            repo = repo,
            uid = volunteerUid,
            email = "live.vol@pawguard.test",
            displayName = "Live Volunteer",
            languagePrefs = languagePrefs
        )
        var signOutTriggered = 0

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    PawGuardAuthenticatedShell(
                        currentUserId = volunteerUid,
                        languagePreferences = languagePrefs,
                        deepLinkAnimalId = null,
                        onDeepLinkConsumed = {},
                        viewModelOverride = viewModel,
                        onSignOutOverride = { signOutTriggered++ }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // 1. Pending state: topbar_logout_button visible, Admin tab hidden, blind-drop empty state shown
        composeTestRule.onNodeWithTag("topbar_logout_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_admin").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nav_tab_animals").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pending_animals_empty_state").assertIsDisplayed()

        // Clicking top-right Logout button triggers sign-out callback
        composeTestRule.onNodeWithTag("topbar_logout_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, signOutTriggered)

        // 2. Live admin block immediately kicks session to BlockedAccountScreen with reason
        repo.setUserProfile(
            UserProfile(
                uid = volunteerUid,
                displayName = "Live Volunteer",
                email = "live.vol@pawguard.test",
                role = UserRole.VOLUNTEER.wireValue,
                status = UserStatus.BLOCKED.wireValue,
                blockReason = "Abuse of blind-drop form"
            )
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("blocked_account_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("blocked_reason_box").assertIsDisplayed()
        composeTestRule.onNodeWithText("Abuse of blind-drop form").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_animals").assertDoesNotExist()
        composeTestRule.onNodeWithTag("topbar_logout_button").assertDoesNotExist()

        // Clicking Blocked screen Logout button triggers sign-out callback
        composeTestRule.onNodeWithTag("blocked_logout_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, signOutTriggered)
    }

    @Test
    fun rescueMapScreen_showsPendingUserPetPinAndUnverifiedBadgeForConfirmedVolunteerViewerAndAdmin() {
        val pendingPet = AnimalRecord(
            id = "anm_pending_map",
            name = "Bim",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.ON_STREET.name,
            age = "1 year",
            sex = AnimalSex.MALE.name,
            latitude = 50.4501,
            longitude = 30.5234,
            locationLabel = "Kyiv Podil",
            createdByUid = "pending_uid",
            createdByName = "Pending User",
            createdByApprovedUser = false
        )
        var currentRole by mutableStateOf(UserRole.VOLUNTEER)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    RescueMapScreen(
                        animals = listOf(pendingPet),
                        filters = AnimalFilters(),
                        userRole = currentRole,
                        onStatusFilterChange = {},
                        onToggleUrgentOnly = {},
                        onUpdateAnimalStatus = { _, _ -> },
                        onOpenAnimalDetail = {},
                        onAddAnimalAtLocation = { _, _ -> },
                        onShowMessage = {},
                        isPendingUser = false
                    )
                }
            }
        }

        for (role in listOf(UserRole.VOLUNTEER, UserRole.VIEWER, UserRole.ADMIN)) {
            currentRole = role
            composeTestRule.waitForIdle()

            // Pending user's pet pin and unverified indicator badge are displayed on the map
            composeTestRule.onNodeWithTag("map_pin_anm_pending_map").assertIsDisplayed()
            composeTestRule.onNodeWithTag("map_pin_unverified_anm_pending_map", useUnmergedTree = true)
                .assertIsDisplayed()

            // Map results sheet lists the pending pet with the Unverified submission badge
            composeTestRule.onNodeWithTag("map_results_sheet_toggle").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("map_result_item_anm_pending_map").assertIsDisplayed()
            composeTestRule.onNodeWithTag("unverified_submission_badge", useUnmergedTree = true)
                .assertIsDisplayed()

            // Clicking the result item opens the map preview card with the Unverified submission badge
            composeTestRule.onNodeWithTag("map_result_item_anm_pending_map").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("map_preview_card").assertIsDisplayed()
            composeTestRule.onNodeWithTag("unverified_submission_badge", useUnmergedTree = true)
                .assertIsDisplayed()

            // Close preview card before verifying the next confirmed role
            composeTestRule.onNodeWithTag("map_preview_close").performClick()
            composeTestRule.waitForIdle()
        }
    }
}
