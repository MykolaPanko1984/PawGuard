package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.LocationFetcher
import com.example.data.NotificationHelper
import com.example.localization.AppLanguage
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.SyncBadgeState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.screens.AlertsProfileScreen
import com.example.ui.screens.AnimalEditorScreen
import com.example.ui.screens.RescueMapScreen
import com.example.ui.screens.resolveInitialMapCenter
import com.example.ui.theme.PawGuardTheme
import com.example.viewmodel.AiParseState
import com.example.viewmodel.AnimalFilters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Deterministic platform-behavior suite covering P2 mobile flows under Robolectric SDK 36:
 * - location permission grant, denial, and unavailable/failing GPS location;
 * - POST_NOTIFICATIONS permission grant and denial on Android 13+ (API 33+);
 * - configuration/Activity state restoration of editor fields via StateRestorationTester;
 * - explicit contract documenting which editor drafts are restored vs intentionally not persisted across process death.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class PawGuardPlatformBehaviorRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `map center fallback prefers saved location then animal then Kyiv`() {
        assertEquals(
            48.9226 to 24.7111,
            resolveInitialMapCenter(48.9226 to 24.7111, 50.4501 to 30.5234)
        )
        assertEquals(
            48.9226 to 24.7111,
            resolveInitialMapCenter(null, 48.9226 to 24.7111)
        )
        assertEquals(
            50.4501 to 30.5234,
            resolveInitialMapCenter(null, null)
        )
        assertEquals(
            48.9226 to 24.7111,
            resolveInitialMapCenter(91.0 to 200.0, 48.9226 to 24.7111)
        )
    }

    @Test
    fun `map restores the saved center before animal or city fallback`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        app.getSharedPreferences("map_center_preferences", Context.MODE_PRIVATE)
            .edit()
            .putString("last_latitude", "48.9226")
            .putString("last_longitude", "24.7111")
            .commit()

        var capturedAddCoords: Pair<Double, Double>? = null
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
                        onAddAnimalAtLocation = { lat, lon -> capturedAddCoords = lat to lon },
                        onShowMessage = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_add_animal_fab").performClick()
        composeTestRule.waitForIdle()

        val coords = requireNotNull(capturedAddCoords) { "Expected restored map center" }
        assertEquals(48.9226, coords.first, 0.0001)
        assertEquals(24.7111, coords.second, 0.0001)
    }

    private fun permissionResultOwner(permissionResult: Boolean): ActivityResultRegistryOwner {
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?
            ) {
                @Suppress("UNCHECKED_CAST")
                val result: Any = when (input) {
                    is Array<*> -> input.filterIsInstance<String>().associateWith { permissionResult }
                    else -> permissionResult
                }
                @Suppress("UNCHECKED_CAST")
                dispatchResult(requestCode, result as O)
            }
        }
        return object : ActivityResultRegistryOwner {
            override val activityResultRegistry: ActivityResultRegistry = registry
        }
    }

    @Test
    fun `location permission denied surfaces locationPermissionDenied without fetching GPS`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

        var fetchInvoked = false
        val messages = mutableListOf<String>()

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppStrings provides EnStrings,
                LocalActivityResultRegistryOwner provides permissionResultOwner(permissionResult = false)
            ) {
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
                        onShowMessage = { messages.add(it) },
                        locationFetcher = LocationFetcher { _, _ -> fetchInvoked = true }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_my_location").performClick()
        composeTestRule.waitForIdle()

        assertFalse("GPS fetcher must not run when permission is denied", fetchInvoked)
        assertEquals(listOf(EnStrings.locationPermissionDenied), messages)
    }

    @Test
    fun `already granted location permission centers map on startup without prompting`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        app.getSharedPreferences("map_center_preferences", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        var fetchInvoked = false
        var capturedAddCoords: Pair<Double, Double>? = null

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
                        onAddAnimalAtLocation = { lat, lon -> capturedAddCoords = lat to lon },
                        onShowMessage = {},
                        locationFetcher = LocationFetcher { onSuccess, _ ->
                            fetchInvoked = true
                            onSuccess(48.9226, 24.7111)
                        }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        assertTrue("Granted permission should trigger startup location lookup", fetchInvoked)
        composeTestRule.onNodeWithTag("map_add_animal_fab").performClick()
        composeTestRule.waitForIdle()

        val coords = requireNotNull(capturedAddCoords) { "Expected captured map center" }
        assertEquals(48.9226, coords.first, 0.0001)
        assertEquals(24.7111, coords.second, 0.0001)
    }

    @Test
    fun `location permission granted centers map on GPS coordinates and handles unavailable GPS gracefully`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

        var nextLocationAvailable = true
        val messages = mutableListOf<String>()
        var capturedAddCoords: Pair<Double, Double>? = null

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppStrings provides EnStrings,
                LocalActivityResultRegistryOwner provides permissionResultOwner(permissionResult = true)
            ) {
                PawGuardTheme {
                    RescueMapScreen(
                        animals = emptyList(),
                        filters = AnimalFilters(),
                        userRole = UserRole.VOLUNTEER,
                        onStatusFilterChange = {},
                        onToggleUrgentOnly = {},
                        onUpdateAnimalStatus = { _, _ -> },
                        onOpenAnimalDetail = {},
                        onAddAnimalAtLocation = { lat, lon -> capturedAddCoords = lat to lon },
                        onShowMessage = { messages.add(it) },
                        locationFetcher = LocationFetcher { onSuccess, onUnavailable ->
                            if (nextLocationAvailable) {
                                onSuccess(49.8397, 24.0297)
                            } else {
                                onUnavailable()
                            }
                        }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // 1. Grant permission + GPS succeeds -> map recenters and FAB passes updated GPS coords
        composeTestRule.onNodeWithTag("map_my_location").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_add_animal_fab").performClick()
        composeTestRule.waitForIdle()

        assertTrue("No error snackbar expected on successful GPS fix", messages.isEmpty())
        val coords = requireNotNull(capturedAddCoords) { "Expected captured add-animal coordinates" }
        assertEquals(49.8397, coords.first, 0.0001)
        assertEquals(24.0297, coords.second, 0.0001)

        // 2. Permission already granted, GPS returns unavailable/failure -> surfaces locationUnavailable
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        nextLocationAvailable = false
        composeTestRule.onNodeWithTag("map_my_location").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(EnStrings.locationUnavailable), messages)
    }

    @Test
    fun `notification permission grant and denial update AlertsProfileScreen state on API 33 plus`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(NotificationHelper.hasNotificationPermission(app))

        // Case A: User denies POST_NOTIFICATIONS -> button remains visible, enabled indicator absent
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppStrings provides EnStrings,
                LocalActivityResultRegistryOwner provides permissionResultOwner(permissionResult = false)
            ) {
                PawGuardTheme {
                    AlertsProfileScreen(
                        userProfile = UserProfile(uid = "u1", displayName = "Olena", email = "o@example.com"),
                        userRole = UserRole.VOLUNTEER,
                        currentLanguage = AppLanguage.EN,
                        syncState = SyncBadgeState.ONLINE_SYNCED,
                        notifications = emptyList(),
                        onLanguageChange = {},
                        onMarkAllRead = {},
                        onNotificationClick = {},
                        onSignOut = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("enable_notifications_btn").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("enable_notifications_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("enable_notifications_btn").assertIsDisplayed()
        composeTestRule.onNodeWithText(EnStrings.notificationsEnabled).assertDoesNotExist()
    }

    @Test
    fun `notification permission grant switches AlertsProfileScreen to active state`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppStrings provides EnStrings,
                LocalActivityResultRegistryOwner provides permissionResultOwner(permissionResult = true)
            ) {
                PawGuardTheme {
                    AlertsProfileScreen(
                        userProfile = UserProfile(uid = "u1", displayName = "Olena", email = "o@example.com"),
                        userRole = UserRole.VOLUNTEER,
                        currentLanguage = AppLanguage.EN,
                        syncState = SyncBadgeState.ONLINE_SYNCED,
                        notifications = emptyList(),
                        onLanguageChange = {},
                        onMarkAllRead = {},
                        onNotificationClick = {},
                        onSignOut = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("enable_notifications_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(EnStrings.notificationsEnabled).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("enable_notifications_btn").assertDoesNotExist()

        // Verify runtime permission helper reflects granted OS permission too
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(NotificationHelper.hasNotificationPermission(app))
    }

    @Test
    fun `Activity recreation restores saveable editor fields and explicitly documents non-saved volatile drafts`() {
        val restorationTester = StateRestorationTester(composeTestRule)
        var savedAfterRestore: AnimalRecord? = null
        var savedMediaDraftCount = -1

        restorationTester.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 50.4501,
                        initialLon = 30.5234,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { rec, drafts, _, _ ->
                            savedAfterRestore = rec
                            savedMediaDraftCount = drafts.size
                        },
                        onBack = {}
                    )
                }
            }
        }

        // Fill rememberSaveable fields + volatile vaccination chip list
        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("Restored Rex")
        composeTestRule.onNodeWithTag("editor_species_cat").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("editor_status_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_option_in_shelter").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_shelter_name_input")
            .performScrollTo()
            .performTextInput("Sirius Shelter")
        composeTestRule.onNodeWithTag("editor_sex_female").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("editor_age_input").performScrollTo().performTextInput("2 years")
        composeTestRule.onNodeWithTag("editor_details_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_microchip_input").performScrollTo().performTextInput("TAG-99")
        composeTestRule.onNodeWithTag("editor_urgent_switch").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_urgent_reason_input")
            .performScrollTo()
            .performTextInput("Post-surgery recovery")
        composeTestRule.onNodeWithTag("editor_location_label_input")
            .performScrollTo()
            .performTextInput("Obolon")
        composeTestRule.onNodeWithTag("editor_health_input")
            .performScrollTo()
            .performTextInput("Calm and vaccinated")
        composeTestRule.onNodeWithTag("editor_video_link_input")
            .performScrollTo()
            .performTextInput("https://youtu.be/restored")

        // Add a vaccination chip (persisted via rememberSaveable + listSaver)
        composeTestRule.onNodeWithTag("editor_vaccinations_input")
            .performScrollTo()
            .performTextInput("Rabies 2026")
        composeTestRule.onNodeWithTag("editor_add_vaccine_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Simulate Activity recreation / process state restoration
        restorationTester.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        // Submit immediately after restoration to verify exact restored state
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val restored = savedAfterRestore
        assertNotNull("Save after state restoration must succeed", restored)
        // Restored via rememberSaveable (survives both configuration change and process death):
        assertEquals("Restored Rex", restored?.name)
        assertEquals(AnimalSpecies.CAT.name, restored?.species)
        assertEquals(AnimalStatus.IN_SHELTER.name, restored?.status)
        assertEquals("Sirius Shelter", restored?.shelterName)
        assertEquals(AnimalSex.FEMALE.name, restored?.sex)
        assertEquals("2 years", restored?.age)
        assertEquals("TAG-99", restored?.tagNumber)
        assertTrue(restored?.urgentAdoption == true)
        assertEquals("Post-surgery recovery", restored?.urgentReason)
        assertEquals("Obolon", restored?.locationLabel)
        assertEquals("Calm and vaccinated", restored?.healthNotes)
        assertEquals("https://youtu.be/restored", restored?.videoLink)
        assertEquals(listOf("Rabies 2026"), restored?.vaccinations)

        // Explicitly documented non-restored process-death draft contract:
        // Local binary media drafts (localMediaDrafts / ViewModel.editorMediaDrafts) are kept in memory
        // (not Parcelable SavedInstanceState) so large base64 photo payloads never trigger Binder
        // TransactionTooLargeException during OS process-death state serialization.
        assertEquals(0, savedMediaDraftCount)
        assertEquals(0L, restored?.photoCount)
    }
}
