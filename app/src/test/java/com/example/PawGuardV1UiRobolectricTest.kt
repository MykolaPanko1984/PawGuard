package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.data.DirectAnimalLookupResult
import com.example.data.TeamBadgeInfo
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.localization.UkStrings
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.MAX_TEAMS_LIMIT
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.components.CatalogModeTabs
import com.example.ui.components.DirectAnimalLookupStateView
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AnimalDetailScreen
import com.example.ui.screens.AnimalEditorScreen
import com.example.ui.theme.PawGuardTheme
import com.example.viewmodel.AiParseState
import com.example.viewmodel.CatalogMode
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
@Config(sdk = [36])
class PawGuardV1UiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val teamAlpha = TeamBadgeInfo(id = "alpha", name = "Alpha Rescue", isActive = true)
    private val teamBeta = TeamBadgeInfo(id = "beta", name = "Beta Patrol", isActive = true)
    private val teamOld = TeamBadgeInfo(id = "legacy", name = "Legacy Squad", isActive = false)
    private val sampleTeamsMap = mapOf(
        teamAlpha.id to teamAlpha,
        teamBeta.id to teamBeta,
        teamOld.id to teamOld
    )

    @Test
    fun editor_zeroTeams_hidesTeamSelectorAndTeamOnlyToggle_andDetailsCollapsesEarTag() {
        var savedRecord: AnimalRecord? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 48.9226,
                        initialLon = 24.7111,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { rec, _, _, _ -> savedRecord = rec },
                        onBack = {},
                        userTeamIds = emptyList(),
                        teamsMap = sampleTeamsMap
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_team_selector").assertDoesNotExist()
        composeTestRule.onNodeWithTag("editor_team_only_toggle").assertDoesNotExist()
        composeTestRule.onNodeWithTag("editor_microchip_input").assertDoesNotExist()

        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("Solo")
        composeTestRule.onNodeWithTag("editor_details_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_microchip_input")
            .performScrollTo()
            .performTextInput("  ua-4455  ")
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertNotNull(savedRecord)
        assertNull(savedRecord?.teamId)
        assertFalse(savedRecord?.isPrivate == true)
        assertEquals("UA-4455", savedRecord?.tagNumber)
    }

    @Test
    fun editor_singleActiveTeam_autoSelectsTeam_andConfirmsPrivateToPublicTransition() {
        var savedRecord: AnimalRecord? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 48.9226,
                        initialLon = 24.7111,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { rec, _, _, _ -> savedRecord = rec },
                        onBack = {},
                        userTeamIds = listOf("alpha"),
                        teamsMap = sampleTeamsMap
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // Main team selector omitted when user has 1 active team (auto-selected), toggle is visible and OFF
        composeTestRule.onNodeWithTag("editor_team_selector").assertDoesNotExist()
        composeTestRule.onNodeWithTag("editor_team_only_toggle")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsOff()
        composeTestRule.onNodeWithTag("editor_team_only_hint")
            .performScrollTo()
            .assertTextContains(EnStrings.teamOnlyHintOff)

        // Toggle ON -> hint updates to show team name
        composeTestRule.onNodeWithTag("editor_team_only_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_team_only_toggle").assertIsOn()
        composeTestRule.onNodeWithTag("editor_team_only_hint")
            .performScrollTo()
            .assertTextContains("Alpha Rescue", substring = true)

        // Attempt toggle true -> false -> confirmation dialog appears; Cancel keeps ON
        composeTestRule.onNodeWithTag("editor_team_only_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_public_confirm_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("editor_public_cancel_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_public_confirm_dialog").assertDoesNotExist()
        composeTestRule.onNodeWithTag("editor_team_only_toggle").assertIsOn()

        // Confirm true -> false -> switch becomes OFF
        composeTestRule.onNodeWithTag("editor_team_only_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_public_confirm_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_team_only_toggle").assertIsOff()

        // Turn back ON and save to verify auto-selected teamId + isPrivate persisted
        composeTestRule.onNodeWithTag("editor_team_only_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("Guarded")
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("alpha", savedRecord?.teamId)
        assertTrue(savedRecord?.isPrivate == true)
    }

    @Test
    fun editor_multiTeam_defaultsToNoTeam_andResettingToNoTeamHidesAndClearsPrivate() {
        var savedRecord: AnimalRecord? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 48.9226,
                        initialLon = 24.7111,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { rec, _, _, _ -> savedRecord = rec },
                        onBack = {},
                        userTeamIds = listOf("alpha", "beta", "legacy"),
                        teamsMap = sampleTeamsMap
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_team_selector").performScrollTo().assertIsDisplayed()
        // Inactive "legacy" team must not appear in create selector
        composeTestRule.onNodeWithTag("editor_team_option_legacy").assertDoesNotExist()
        // Toggle omitted when teamId == null
        composeTestRule.onNodeWithTag("editor_team_only_toggle").assertDoesNotExist()

        // Select Alpha -> toggle appears, turn ON
        composeTestRule.onNodeWithTag("editor_team_option_alpha").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_team_only_toggle")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_team_only_toggle").assertIsOn()

        // Switch back to No team -> toggle disappears and isPrivate resets to false
        composeTestRule.onNodeWithTag("editor_team_option_none").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_team_only_toggle").assertDoesNotExist()

        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("PublicDog")
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertNull(savedRecord?.teamId)
        assertFalse(savedRecord?.isPrivate == true)
    }

    @Test
    fun detail_showsArchivedBanner_privateBadgeTooltip_claimTeamMultiPicker_andOverflowActions() {
        var claimedTeamId: String? = null
        var releaseCalled = false
        var duplicateCalled = false

        val unownedAnimal = AnimalRecord(
            id = "anm_unowned",
            name = "Buddy",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.ON_STREET.name,
            sex = AnimalSex.MALE.name,
            teamId = null,
            isPrivate = false,
            isArchived = true
        )

        var currentAnimal by mutableStateOf(unownedAnimal)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalDetailScreen(
                        animal = currentAnimal,
                        mediaItems = emptyList(),
                        userRole = UserRole.VOLUNTEER,
                        currentUserId = "vol_1",
                        userTeamIds = listOf("alpha", "beta"),
                        teamsMap = sampleTeamsMap,
                        onBack = {},
                        onEdit = {},
                        onDelete = {},
                        onStatusChange = {},
                        onClaimToTeam = { claimedTeamId = it },
                        onReleaseFromTeam = { releaseCalled = true },
                        onMarkDuplicate = { duplicateCalled = true }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_archived_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_claim_team_btn").assertDoesNotExist()

        // Active unowned card -> Take under care CTA and ⓘ tooltip appear
        currentAnimal = unownedAnimal.copy(isArchived = false)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_claim_team_btn").performScrollTo().assertIsDisplayed()

        // Tap ⓘ icon to reveal claim team tooltip
        composeTestRule.onNodeWithTag("detail_claim_team_info").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_claim_team_tooltip").assertIsDisplayed()

        // Click Take under care with 2 teams -> opens multi-team picker dialog
        composeTestRule.onNodeWithTag("detail_claim_team_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_claim_team_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_claim_team_choice_beta").performClick()
        composeTestRule.waitForIdle()
        assertEquals("beta", claimedTeamId)

        // Switch to private team-owned card -> private badge tooltip + Release + Mark Duplicate
        currentAnimal = unownedAnimal.copy(teamId = "alpha", isPrivate = true, isArchived = false)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("detail_team_badge").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_private_badge").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_private_badge_tooltip").assertIsDisplayed()

        // Overflow menu -> Release from team
        composeTestRule.onNodeWithTag("detail_more_menu_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_release_team_action").performClick()
        composeTestRule.waitForIdle()
        assertTrue(releaseCalled)

        // Overflow menu -> Mark as duplicate -> confirm dialog
        composeTestRule.onNodeWithTag("detail_more_menu_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_mark_duplicate_action").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_duplicate_confirm_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_duplicate_confirm_btn").performClick()
        composeTestRule.waitForIdle()
        assertTrue(duplicateCalled)
    }

    @Test
    fun adminDashboard_enforces50TeamLimit_andShowsTeamsHelperTextInEditModal() {
        val fiftyTeams = (1..MAX_TEAMS_LIMIT).map { idx ->
            TeamBadgeInfo(id = "team_$idx", name = "Team $idx", isActive = true)
        }
        val users = listOf(
            UserProfile(uid = "admin_1", displayName = "Admin", email = "admin@pawguard.test", role = "admin"),
            UserProfile(uid = "vol_1", displayName = "Volunteer", email = "vol@pawguard.test", role = "volunteer", teamIds = listOf("team_1"))
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AdminDashboardScreen(
                        animals = emptyList(),
                        users = users,
                        activityLogs = emptyList(),
                        currentUserRole = UserRole.ADMIN,
                        currentUserId = "admin_1",
                        isExporting = false,
                        onUpdateUserRole = { _, _ -> },
                        onExportPdf = {},
                        onExportCsv = {},
                        teams = fiftyTeams,
                        onCreateTeam = { _, _ -> },
                        onUpdateUserTeams = { _, _ -> }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_dashboard_screen")
            .performScrollToNode(hasTestTag("admin_teams_section"))
        composeTestRule.onNodeWithTag("admin_teams_limit_warning").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_create_team_btn").assertIsNotEnabled()

        composeTestRule.onNodeWithTag("admin_dashboard_screen")
            .performScrollToNode(hasTestTag("admin_user_directory_section"))
        composeTestRule.onNodeWithTag("admin_user_search_input")
            .performTextInput("vol@pawguard.test")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_edit_teams_btn_vol_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_edit_teams_modal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_teams_helper_text").assertIsDisplayed()
    }

    @Test
    fun adminCreateTeam_autoFillsSlugFromUkrainianName_andPreservesInputOnFailure() {
        var submittedId: String? = null
        var submittedName: String? = null
        var nextSuccess = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    AdminDashboardScreen(
                        animals = emptyList(),
                        users = emptyList(),
                        activityLogs = emptyList(),
                        currentUserRole = UserRole.ADMIN,
                        currentUserId = "admin_1",
                        isExporting = false,
                        onUpdateUserRole = { _, _ -> },
                        onExportPdf = {},
                        onExportCsv = {},
                        teams = emptyList(),
                        onCreateTeamWithResult = { id, name, onResult ->
                            submittedId = id
                            submittedName = name
                            onResult(nextSuccess)
                        }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_dashboard_screen")
            .performScrollToNode(hasTestTag("admin_teams_section"))
        composeTestRule.onNodeWithTag("admin_create_team_btn").assertIsNotEnabled()

        composeTestRule.onNodeWithTag("admin_new_team_name_input")
            .performTextInput("Івано-Франківськ")
        composeTestRule.waitForIdle()

        // Button becomes enabled automatically because Team ID is auto-transliterated
        composeTestRule.onNodeWithTag("admin_create_team_btn").assertIsEnabled()

        // Failed submit keeps inputs intact
        nextSuccess = false
        composeTestRule.onNodeWithTag("admin_create_team_btn").performClick()
        composeTestRule.waitForIdle()
        assertEquals("ivano_frankivsk", submittedId)
        assertEquals("Івано-Франківськ", submittedName)
        composeTestRule.onNodeWithTag("admin_create_team_btn").assertIsEnabled()

        // Successful submit clears inputs
        nextSuccess = true
        composeTestRule.onNodeWithTag("admin_create_team_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_create_team_btn").assertIsNotEnabled()
    }

    @Test
    fun directLookupStates_andCatalogModeTabs_renderExpectedVariants() {
        var lookupResult by mutableStateOf<DirectAnimalLookupResult>(
            DirectAnimalLookupResult.PermissionDenied("Denied")
        )
        var retryClicked = false
        var backClicked = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    DirectAnimalLookupStateView(
                        result = lookupResult,
                        isLoading = false,
                        onBackToMap = { backClicked = true },
                        onRetry = { retryClicked = true }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("direct_lookup_permission_denied")
            .assertIsDisplayed()
            .assertTextContains(UkStrings.privateAccessDenied)

        lookupResult = DirectAnimalLookupResult.NotFound("Missing")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("direct_lookup_not_found")
            .assertIsDisplayed()
            .assertTextContains(UkStrings.cardNotFound)

        lookupResult = DirectAnimalLookupResult.Unavailable("Offline")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("direct_lookup_offline")
            .assertIsDisplayed()
            .assertTextContains(UkStrings.cardLoadOffline)
        composeTestRule.onNodeWithTag("direct_lookup_retry_btn").assertIsEnabled().performClick()
        composeTestRule.onNodeWithTag("direct_lookup_back_to_map_btn").performClick()
        composeTestRule.waitForIdle()
        assertTrue(retryClicked)
        assertTrue(backClicked)
    }

    @Test
    fun catalogModeTabs_omittedForIndependentVolunteers_andShownForTeamMembers() {
        var hasTeams by mutableStateOf(false)
        var selectedMode by mutableStateOf(CatalogMode.ALL)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    CatalogModeTabs(
                        visible = hasTeams,
                        catalogMode = selectedMode,
                        onSelectMode = { selectedMode = it }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("catalog_mode_tabs").assertDoesNotExist()

        hasTeams = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("catalog_mode_tabs").assertIsDisplayed()
        composeTestRule.onNodeWithTag("catalog_mode_my_team").performClick()
        composeTestRule.waitForIdle()
        assertEquals(CatalogMode.MY_TEAM, selectedMode)
        composeTestRule.onNodeWithText(UkStrings.filterMyTeam).assertIsDisplayed()
    }
}
