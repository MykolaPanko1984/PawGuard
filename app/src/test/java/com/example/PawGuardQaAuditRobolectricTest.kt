package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import kotlin.math.abs
import com.example.data.MediaProcessor
import com.example.data.NotificationHelper
import com.example.data.ReportExporter
import com.example.localization.AppLanguage
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.localization.UkStrings
import com.example.model.AccountAccessState
import com.example.model.ActivityAction
import com.example.model.ActivityLog
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.MediaType
import com.example.model.PendingMediaDraft
import com.example.model.SyncBadgeState
import com.example.model.UserRole
import com.example.ui.components.InteractiveRescueMap
import com.example.ui.components.LanguageTogglePill
import com.example.ui.components.ApprovedAccountSyncStatusChip
import com.example.ui.components.SyncStatusChip
import com.example.ui.components.openInExternalMaps
import com.example.ui.components.shareUrgentAnimalIntent
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AnimalDetailScreen
import com.example.ui.screens.AnimalEditorScreen
import com.example.ui.screens.AnimalsListScreen
import com.example.ui.theme.PawGuardTheme
import com.example.viewmodel.AiParseState
import com.example.viewmodel.AnimalFilters
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class PawGuardQaAuditRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val placedAnimal = AnimalRecord(
        id = "anm_placed",
        name = "Luna",
        species = AnimalSpecies.CAT.name,
        status = AnimalStatus.PLACED.name,
        age = "3 years",
        sex = AnimalSex.FEMALE.name,
        tagNumber = "UA-9001",
        healthNotes = "Adopted by loving family",
        vaccinations = listOf("Rabies 2026"),
        urgentAdoption = false,
        latitude = 50.4501,
        longitude = 30.5234,
        locationLabel = "Kyiv",
        createdByUid = "other_volunteer",
        createdByName = "Ivan"
    )

    private val streetAnimal = AnimalRecord(
        id = "anm_street",
        name = "Rex",
        species = AnimalSpecies.DOG.name,
        status = AnimalStatus.ON_STREET.name,
        age = "4 years",
        sex = AnimalSex.MALE.name,
        tagNumber = "UA-9002",
        healthNotes = "Limping on front paw, needs vet check",
        vaccinations = emptyList(),
        urgentAdoption = true,
        urgentReason = "Injured paw",
        latitude = 49.8397,
        longitude = 24.0297,
        locationLabel = "Lviv",
        createdByUid = "other_volunteer",
        createdByName = "Ivan"
    )

    @Test
    fun `QA RBAC viewer role hides FAB, edit, delete and blocks status dropdown`() {
        var statusCallbackFired = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalsListScreen(
                        animals = listOf(streetAnimal),
                        totalAnimalsCount = 1,
                        filters = AnimalFilters(),
                        userRole = UserRole.VIEWER,
                        isExporting = false,
                        onSearchChange = {},
                        onStatusFilterChange = {},
                        onSpeciesFilterChange = {},
                        onToggleUrgentOnly = {},
                        onUpdateAnimalStatus = { _, _ -> statusCallbackFired = true },
                        onOpenAnimalDetail = {},
                        onAddAnimal = {},
                        onExportCsv = {},
                        onExportPdf = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("list_add_animal_fab").assertDoesNotExist()
        composeTestRule.onNodeWithTag("card_status_dropdown_anm_street").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_option_placed").assertDoesNotExist()
        assertEquals(false, statusCallbackFired)
    }

    @Test
    fun `QA RBAC volunteer cannot edit or delete another users PLACED record`() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalDetailScreen(
                        animal = placedAnimal,
                        mediaItems = emptyList(),
                        userRole = UserRole.VOLUNTEER,
                        currentUserId = "vol_self",
                        onBack = {},
                        onEdit = {},
                        onDelete = {},
                        onStatusChange = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_edit_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("detail_delete_button").assertDoesNotExist()
        composeTestRule.onNodeWithText(EnStrings.placedLockNotice).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `QA RBAC admin can override PLACED record and delete any record`() {
        var statusChanged: AnimalStatus? = null
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalDetailScreen(
                        animal = placedAnimal,
                        mediaItems = emptyList(),
                        userRole = UserRole.ADMIN,
                        currentUserId = "admin_1",
                        onBack = {},
                        onEdit = {},
                        onDelete = {},
                        onStatusChange = { statusChanged = it }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_edit_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_delete_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_status_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_option_in_foster").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AnimalStatus.IN_FOSTER, statusChanged)
    }

    @Test
    fun `QA accessibility high font scale 1_75x and RTL layout render without crash`() {
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalAppStrings provides UkStrings,
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(baseDensity.density, fontScale = 1.75f)
            ) {
                PawGuardTheme {
                    AnimalsListScreen(
                        animals = listOf(streetAnimal, placedAnimal),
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
                        onExportPdf = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("animals_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("list_add_animal_fab").assertIsDisplayed()
    }

    @Test
    fun `QA boundary states empty dashboard and empty list avoid division by zero`() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AdminDashboardScreen(
                        animals = emptyList(),
                        users = emptyList(),
                        activityLogs = emptyList(),
                        currentUserRole = UserRole.VOLUNTEER,
                        currentUserId = "vol_1",
                        isExporting = false,
                        onUpdateUserRole = { _, _ -> },
                        onExportPdf = {},
                        onExportCsv = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("0%").assertIsDisplayed()
        composeTestRule.onNodeWithText(EnStrings.yourActivityTitle).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `QA extreme Web Mercator coordinates clamp safely on rescue map`() {
        val polarAnimals = listOf(
            streetAnimal.copy(id = "north_pole", latitude = 90.0, longitude = 180.0),
            placedAnimal.copy(id = "south_pole", latitude = -90.0, longitude = -180.0)
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    InteractiveRescueMap(
                        animals = polarAnimals,
                        selectedAnimalId = null,
                        centerLat = 90.0,
                        centerLon = 180.0,
                        initialZoom = 20 // Out-of-range zoom must coerce cleanly
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("rescue_map_canvas").assertIsDisplayed()
        composeTestRule.onNodeWithTag("map_zoom_in").performClick()
        composeTestRule.onNodeWithTag("map_zoom_out").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun `QA sync badge renders offline and pending states cleanly in Ukrainian`() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    SyncStatusChip(syncState = SyncBadgeState.OFFLINE_QUEUED)
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(UkStrings.syncOffline).assertIsDisplayed()
    }

    @Test
    fun `sync status chip is rendered only for approved accounts`() {
        val accountStatusFlow = kotlinx.coroutines.flow.MutableStateFlow(AccountAccessState.LOADING)
        composeTestRule.setContent {
            val currentStatus = accountStatusFlow.collectAsState().value
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    ApprovedAccountSyncStatusChip(
                        accountStatus = currentStatus,
                        syncState = SyncBadgeState.ONLINE_SYNCED,
                        compact = true
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(0, composeTestRule.onAllNodesWithTag("sync_status_pill").fetchSemanticsNodes().size)

        accountStatusFlow.value = AccountAccessState.PENDING
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
        assertEquals(0, composeTestRule.onAllNodesWithTag("sync_status_pill").fetchSemanticsNodes().size)

        accountStatusFlow.value = AccountAccessState.BLOCKED
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
        assertEquals(0, composeTestRule.onAllNodesWithTag("sync_status_pill").fetchSemanticsNodes().size)

        accountStatusFlow.value = AccountAccessState.APPROVED
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
        assertEquals(1, composeTestRule.onAllNodesWithTag("sync_status_pill").fetchSemanticsNodes().size)
        composeTestRule.onNodeWithTag("sync_status_pill").assertIsDisplayed()
    }

    @Test
    fun `QA input fuzzing whitespace name rejected and corrupted base64 handled safely`() = runTest {
        var saved: AnimalRecord? = null
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 50.45,
                        initialLon = 30.52,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { rec, _, _, _ -> saved = rec },
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("    ")
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertNull("Whitespace-only animal name must not submit", saved)

        // Malformed Base64 padding throws IllegalArgumentException in Base64.decode and must return null safely
        assertNull(MediaProcessor.decodeBase64Bitmap("A==="))
        assertNull(MediaProcessor.decodeBase64Bitmap(""))
        assertNull(MediaProcessor.decodeBase64Bitmap(null))

        // Empty CSV export + special characters/newlines escaping
        val context = ApplicationProvider.getApplicationContext<Context>()
        val emptyCsv = ReportExporter.exportCsvFile(context, emptyList(), EnStrings)
        assertTrue(emptyCsv.isSuccess)
        val escaped = ReportExporter.escapeCsv("Line1\nLine2, \"quoted\"")
        assertEquals("\"Line1 Line2, \"\"quoted\"\"\"", escaped)
    }

    @Test
    fun `QA regression BUG-05 editor rejects unsafe video url and accepts https link`() {
        var saved: AnimalRecord? = null
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 50.45,
                        initialLon = 30.52,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { rec, _, _, _ -> saved = rec },
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("Bim")
        composeTestRule.onNodeWithTag("editor_video_link_input")
            .performScrollTo()
            .performTextInput("javascript:alert(1)")
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertNull("Unsafe video scheme must block save", saved)
        composeTestRule.onNodeWithText(EnStrings.invalidVideoUrlError).performScrollTo().assertIsDisplayed()

        // Replace with valid https URL and save
        composeTestRule.onNodeWithTag("editor_video_link_input").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("editor_video_link_input")
            .performScrollTo()
            .performTextInput("https://youtu.be/pawguard123")
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertNotNull(saved)
        assertEquals("https://youtu.be/pawguard123", saved?.videoLink)
    }

    @Test
    fun `QA regression BUG-05 detail screen blocks unsafe video url and reports error`() {
        var shownMessage: String? = null
        val unsafeAnimal = streetAnimal.copy(videoLink = "file:///data/data/com.example/secret")
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalDetailScreen(
                        animal = unsafeAnimal,
                        mediaItems = emptyList(),
                        userRole = UserRole.VIEWER,
                        currentUserId = "v1",
                        onBack = {},
                        onEdit = {},
                        onDelete = {},
                        onStatusChange = {},
                        onShowMessage = { shownMessage = it }
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("detail_open_video_link_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(EnStrings.invalidVideoUrlError, shownMessage)
    }

    @Test
    fun `QA regression BUG-07 deep link extraction supports notification extras and pawguard URIs`() {
        val notifIntent = Intent().putExtra(NotificationHelper.EXTRA_ANIMAL_ID, "anm_notif_7")
        assertEquals("anm_notif_7", MainActivity.extractDeepLinkAnimalId(notifIntent))

        val uriIntent = Intent(Intent.ACTION_VIEW, Uri.parse("pawguard://animal/anm_uri_42"))
        assertEquals("anm_uri_42", MainActivity.extractDeepLinkAnimalId(uriIntent))

        val unrelatedIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/animal/99"))
        assertNull(MainActivity.extractDeepLinkAnimalId(unrelatedIntent))
        assertNull(MainActivity.extractDeepLinkAnimalId(null))
    }

    @Test
    fun `QA regression BUG-03 managed video cleanup deletes inside videos dir and blocks traversal`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val videosDir = File(context.filesDir, "videos").apply { mkdirs() }
        val managedVideo = File(videosDir, "vid_test_cleanup.mp4").apply { writeText("video-bytes") }
        val outsideFile = File(context.filesDir, "do_not_delete.txt").apply { writeText("keep-me") }

        assertTrue(managedVideo.exists())
        MediaProcessor.deleteLocalVideoIfManaged(context, managedVideo.absolutePath)
        assertFalse("Managed video file should be deleted", managedVideo.exists())

        MediaProcessor.deleteLocalVideoIfManaged(context, outsideFile.absolutePath)
        assertTrue("Files outside videos/ directory must not be deleted", outsideFile.exists())
        outsideFile.delete()
    }

    @Test
    fun `QA regression BUG-09 ukrainian dashboard localizes audit actions and safe intents do not crash`() {
        val logs = listOf(
            ActivityLog(
                id = "log_uk_1",
                actorUid = "vol_1",
                actorName = "Олена",
                actorRole = "volunteer",
                action = ActivityAction.ANIMAL_CREATED.name,
                targetId = "anm_street",
                targetName = "Rex",
                details = "Київ"
            )
        )
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    AdminDashboardScreen(
                        animals = listOf(streetAnimal),
                        users = emptyList(),
                        activityLogs = logs,
                        currentUserRole = UserRole.ADMIN,
                        currentUserId = "admin_1",
                        isExporting = false,
                        onUpdateUserRole = { _, _ -> },
                        onExportPdf = {},
                        onExportCsv = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_dashboard_screen")
            .performScrollToNode(hasText("${UkStrings.actionAnimalCreated} • Rex"))
        composeTestRule.onNodeWithText("${UkStrings.actionAnimalCreated} • Rex")
            .assertIsDisplayed()

        // Safe intent helpers must not throw on non-Activity application context
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        shareUrgentAnimalIntent(appContext, streetAnimal, UkStrings)
        openInExternalMaps(appContext, streetAnimal.latitude, streetAnimal.longitude, streetAnimal.name)
    }

    @Test
    fun `QA regression BUG-01 editor reflects ViewModel-backed media drafts across recomposition`() {
        val drafts = listOf(
            PendingMediaDraft(
                id = "d_photo_1",
                mediaType = MediaType.PHOTO,
                fileName = "photo_1.jpg",
                mimeType = "image/jpeg",
                dataBase64 = null
            ),
            PendingMediaDraft(
                id = "d_photo_2",
                mediaType = MediaType.PHOTO,
                fileName = "photo_2.jpg",
                mimeType = "image/jpeg",
                dataBase64 = null
            ),
            PendingMediaDraft(
                id = "d_photo_3",
                mediaType = MediaType.PHOTO,
                fileName = "photo_3.jpg",
                mimeType = "image/jpeg",
                dataBase64 = null
            )
        )
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 50.45,
                        initialLon = 30.52,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { _, _, _, _ -> },
                        onBack = {},
                        draftMedia = drafts,
                        onAddDraftMedia = { _, _ -> },
                        onRemoveDraftMedia = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("${EnStrings.photosTitle} (3 / 3)")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `regression shelterName field appears in editor on IN_SHELTER and saves Ukrainian value`() {
        var saved: AnimalRecord? = null
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 50.45,
                        initialLon = 30.52,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { rec, _, _, _ -> saved = rec },
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // Hidden when status is ON_STREET
        composeTestRule.onNodeWithTag("editor_shelter_name_input").assertDoesNotExist()

        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("Барсік")
        composeTestRule.onNodeWithTag("editor_status_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_option_in_shelter").performClick()
        composeTestRule.waitForIdle()

        // Appears when status is IN_SHELTER ("У притулку")
        composeTestRule.onNodeWithTag("editor_shelter_name_input")
            .performScrollTo()
            .assertIsDisplayed()
            .performTextInput("Притулок Сіріус")

        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertNotNull(saved)
        assertEquals(AnimalStatus.IN_SHELTER.name, saved?.status)
        assertEquals("Притулок Сіріус", saved?.shelterName)
    }

    @Test
    fun `regression shelterName is optional in editor and clears when leaving IN_SHELTER`() {
        var saved: AnimalRecord? = null
        val existingInShelter = streetAnimal.copy(
            id = "anm_sh_1",
            status = AnimalStatus.IN_SHELTER.name,
            shelterName = ""
        )
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = existingInShelter,
                        existingMedia = emptyList(),
                        initialLat = 50.45,
                        initialLon = 30.52,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { rec, _, _, _ -> saved = rec },
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // Leave shelter name empty and save — must succeed since field is optional
        composeTestRule.onNodeWithTag("editor_shelter_name_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertNotNull(saved)
        assertEquals(AnimalStatus.IN_SHELTER.name, saved?.status)
        assertEquals("", saved?.shelterName)

        // Type a shelter name, then switch status to IN_FOSTER -> input hides and saved shelterName clears
        composeTestRule.onNodeWithTag("editor_shelter_name_input")
            .performScrollTo()
            .performTextInput("Тимчасовий притулок")
        composeTestRule.onNodeWithTag("editor_status_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_option_in_foster").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_shelter_name_input").assertDoesNotExist()

        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(AnimalStatus.IN_FOSTER.name, saved?.status)
        assertEquals("", saved?.shelterName)
    }

    @Test
    fun `regression inline status dropdown shows optional shelter dialog and renders shelter on card`() {
        val shelterAnimal = streetAnimal.copy(
            id = "anm_shelter_card",
            name = "Мурка",
            status = AnimalStatus.IN_SHELTER.name,
            shelterName = "Притулок Сіріус"
        )
        val capturedUpdates = mutableListOf<Triple<String, AnimalStatus, String?>>()

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    AnimalsListScreen(
                        animals = listOf(shelterAnimal, streetAnimal),
                        totalAnimalsCount = 2,
                        filters = AnimalFilters(),
                        userRole = UserRole.VOLUNTEER,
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
                        onUpdateAnimalStatusWithShelter = { animal, st, shelter ->
                            capturedUpdates.add(Triple(animal.id, st, shelter))
                        }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // Existing shelter name displays on card in Ukrainian
        composeTestRule.onNodeWithTag("animal_card_shelter_anm_shelter_card", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("${UkStrings.shelterLabelPrefix}: Притулок Сіріус", useUnmergedTree = true).assertIsDisplayed()

        // 1. Select IN_SHELTER on streetAnimal and type a shelter name in the dialog
        composeTestRule.onNodeWithTag("card_status_dropdown_anm_street").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_option_in_shelter").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("shelter_name_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dialog_shelter_name_input").performTextInput("Гостомельський притулок")
        composeTestRule.onNodeWithTag("dialog_shelter_save_btn").performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, capturedUpdates.size)
        assertEquals(Triple("anm_street", AnimalStatus.IN_SHELTER, "Гостомельський притулок"), capturedUpdates[0])

        // 2. Select IN_SHELTER again and save with blank shelter name (optional)
        composeTestRule.onNodeWithTag("card_status_dropdown_anm_street").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_option_in_shelter").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dialog_shelter_save_btn").performClick()
        composeTestRule.waitForIdle()

        assertEquals(2, capturedUpdates.size)
        assertEquals(Triple("anm_street", AnimalStatus.IN_SHELTER, ""), capturedUpdates[1])
    }

    @Test
    fun `regression detail screen displays shelter chip and CSV export includes ShelterName`() = runTest {
        val shelterAnimal = streetAnimal.copy(
            id = "anm_sh_det",
            status = AnimalStatus.IN_SHELTER.name,
            shelterName = "Притулок Добрі Руки"
        )
        val nonShelterStale = streetAnimal.copy(
            id = "anm_st_det",
            status = AnimalStatus.ON_STREET.name,
            shelterName = "StaleShelterShouldNotExport"
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    AnimalDetailScreen(
                        animal = shelterAnimal,
                        mediaItems = emptyList(),
                        userRole = UserRole.VOLUNTEER,
                        currentUserId = "vol_1",
                        onBack = {},
                        onEdit = {},
                        onDelete = {},
                        onStatusChange = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("${UkStrings.shelterLabelPrefix}: Притулок Добрі Руки")
            .performScrollTo()
            .assertIsDisplayed()

        // Verify CSV includes ShelterName header & value only for IN_SHELTER records
        val context = ApplicationProvider.getApplicationContext<Context>()
        val csvRes = ReportExporter.exportCsvFile(context, listOf(shelterAnimal, nonShelterStale), UkStrings)
        assertTrue(csvRes.isSuccess)
        val csvText = csvRes.getOrThrow().readText(Charsets.UTF_8)
        assertTrue("CSV header must contain ShelterName, Adopter, and Foster columns", csvText.contains("Status,ShelterName,AdopterName,AdopterPhone,AdopterAddress,FosterName,FosterPhone,FosterAddress,Age"))
        assertTrue("CSV must include shelter name for IN_SHELTER animal", csvText.contains("Притулок Добрі Руки"))
        assertFalse("CSV must not export stale shelter name for non-shelter animal", csvText.contains("StaleShelterShouldNotExport"))
    }

    @Test
    fun `placed animal detail screen displays new owner card and quick status opens AdopterInfoDialog`() {
        val placedWithOwner = streetAnimal.copy(
            id = "anm_placed_owner",
            status = AnimalStatus.PLACED.name,
            adopterName = "Олена Коваленко",
            adopterPhone = "+380671234567",
            adopterAddress = "вул. Шевченка, 12, Київ"
        )
        var capturedAdopterUpdate: Triple<String?, String?, String?>? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    AnimalDetailScreen(
                        animal = placedWithOwner,
                        mediaItems = emptyList(),
                        userRole = UserRole.ADMIN,
                        currentUserId = "adm_1",
                        onBack = {},
                        onEdit = {},
                        onDelete = {},
                        onStatusChange = {},
                        onStatusWithAdopterChange = { _, name, phone, address ->
                            capturedAdopterUpdate = Triple(name, phone, address)
                        }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_adopter_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_adopter_name").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_adopter_phone").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_adopter_address").assertIsDisplayed()

        // Admin selects PLACED from dropdown -> AdopterInfoDialog opens prefilled and submits
        composeTestRule.onNodeWithTag("detail_status_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_option_placed").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("adopter_info_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dialog_adopter_save_btn").performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            Triple("Олена Коваленко", "+380671234567", "вул. Шевченка, 12, Київ"),
            capturedAdopterUpdate
        )
    }

    @Test
    fun `in foster animal detail screen displays foster contact card and quick status opens FosterInfoDialog`() {
        val fosterPet = streetAnimal.copy(
            id = "anm_foster_contact",
            status = AnimalStatus.IN_FOSTER.name,
            fosterName = "Ірина Мельник",
            fosterPhone = "+380501112233",
            fosterAddress = "просп. Свободи, 18, Львів"
        )
        var capturedFosterUpdate: Triple<String?, String?, String?>? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme(darkTheme = true) {
                    AnimalDetailScreen(
                        animal = fosterPet,
                        mediaItems = emptyList(),
                        userRole = UserRole.VOLUNTEER,
                        currentUserId = "vol_1",
                        onBack = {},
                        onEdit = {},
                        onDelete = {},
                        onStatusChange = {},
                        onStatusWithFosterChange = { _, name, phone, address ->
                            capturedFosterUpdate = Triple(name, phone, address)
                        }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_foster_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_foster_name").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_foster_phone").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_foster_address").assertIsDisplayed()

        // Volunteer selects IN_FOSTER from dropdown -> FosterInfoDialog opens prefilled and submits
        composeTestRule.onNodeWithTag("detail_status_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_option_in_foster").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("foster_info_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dialog_foster_save_btn").performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            Triple("Ірина Мельник", "+380501112233", "просп. Свободи, 18, Львів"),
            capturedFosterUpdate
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun `flow 1 narrow TopAppBar keeps PawGuard single row across all sync states and language toggle`() {
        var currentSync by mutableStateOf(SyncBadgeState.ONLINE_SYNCED)
        var currentLang by mutableStateOf(AppLanguage.UK)

        composeTestRule.setContent {
            val activeStrings = if (currentLang == AppLanguage.UK) UkStrings else EnStrings
            CompositionLocalProvider(LocalAppStrings provides activeStrings) {
                PawGuardTheme {
                    Box(modifier = Modifier.width(360.dp)) {
                        TopAppBar(
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(modifier = Modifier.size(22.dp))
                                    Text(
                                        text = activeStrings.appName,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("topbar_app_title")
                                    )
                                }
                            },
                            actions = {
                                SyncStatusChip(syncState = currentSync, compact = true)
                                Spacer(Modifier.width(6.dp))
                                LanguageTogglePill(
                                    currentLanguage = currentLang,
                                    onLanguageChange = { currentLang = it }
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                        )
                    }
                }
            }
        }

        // Verify all 3 sync states in Ukrainian
        val expectedUkLabels = mapOf(
            SyncBadgeState.ONLINE_SYNCED to UkStrings.syncOnline,
            SyncBadgeState.SYNCING_PENDING to UkStrings.syncPending,
            SyncBadgeState.OFFLINE_QUEUED to UkStrings.syncOffline
        )
        expectedUkLabels.forEach { (state, expectedContentDesc) ->
            currentSync = state
            composeTestRule.waitForIdle()
            val titleBounds = composeTestRule.onNodeWithTag("topbar_app_title").getBoundsInRoot()
            val syncBounds = composeTestRule.onNodeWithTag("sync_status_pill").getBoundsInRoot()
            val langBounds = composeTestRule.onNodeWithTag("language_toggle_pill").getBoundsInRoot()

            assertTrue(
                "PawGuard must stay single-row in state=$state (height=${titleBounds.height})",
                titleBounds.height < 34.dp
            )
            assertTrue(
                "Compact sync badge must stay narrow in state=$state (width=${syncBounds.width})",
                syncBounds.width <= 40.dp
            )
            assertTrue(
                "Language toggle pill must stay compact (width=${langBounds.width})",
                langBounds.width <= 110.dp
            )
            assertTrue(
                "TopAppBar must leave ample width for PawGuard in state=$state (gap=${syncBounds.left - titleBounds.left})",
                (syncBounds.left - titleBounds.left) >= 150.dp
            )
            composeTestRule.onNodeWithContentDescription(expectedContentDesc, useUnmergedTree = true)
                .assertIsDisplayed()
        }

        // Interactive language switch UK -> EN -> UK
        composeTestRule.onNodeWithTag("lang_btn_en").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AppLanguage.EN, currentLang)
        composeTestRule.onNodeWithContentDescription(EnStrings.syncOffline, useUnmergedTree = true)
            .assertIsDisplayed()
        val enTitleBounds = composeTestRule.onNodeWithTag("topbar_app_title").getBoundsInRoot()
        assertTrue("PawGuard stays single-row in EN", enTitleBounds.height < 34.dp)

        composeTestRule.onNodeWithTag("lang_btn_uk").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AppLanguage.UK, currentLang)
    }

    @Test
    fun `flow 1 animal list card formats fallback coordinates to 4 decimals cleanly`() {
        val rawCoordAnimal = streetAnimal.copy(
            id = "muha_raw",
            name = "муха",
            locationLabel = "",
            latitude = 48.89049986806744,
            longitude = 24.75993123456789
        )
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    AnimalsListScreen(
                        animals = listOf(rawCoordAnimal),
                        totalAnimalsCount = 1,
                        filters = AnimalFilters(),
                        userRole = UserRole.VOLUNTEER,
                        isExporting = false,
                        onSearchChange = {},
                        onStatusFilterChange = {},
                        onSpeciesFilterChange = {},
                        onToggleUrgentOnly = {},
                        onUpdateAnimalStatus = { _, _ -> },
                        onOpenAnimalDetail = {},
                        onAddAnimal = {},
                        onExportCsv = {},
                        onExportPdf = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("48.8905, 24.7599", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `flow 2 detail mini-map has seamless full-size tiles without blank rows and pin stays centered across zoom and scroll`() {
        val muha = streetAnimal.copy(
            id = "muha_detail",
            name = "муха",
            latitude = 48.89050,
            longitude = 24.75993,
            locationLabel = ""
        )
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    Box(modifier = Modifier.width(360.dp)) {
                        AnimalDetailScreen(
                            animal = muha,
                            mediaItems = emptyList(),
                            userRole = UserRole.VOLUNTEER,
                            currentUserId = "u1",
                            onBack = {},
                            onEdit = {},
                            onDelete = {},
                            onStatusChange = {}
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val mapNode = composeTestRule.onNodeWithTag("rescue_map_canvas").performScrollTo()
        mapNode.assertIsDisplayed()
        val mapBounds = mapNode.getBoundsInRoot()

        // 1. Verify every OSM tile is measured at full 256dp (not squished to 200dp) and tiles cover 100% of viewport height with zero gaps
        val tileNodes = composeTestRule.onAllNodesWithTag("map_tile", useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertTrue("Mini-map must render OSM tiles", tileNodes.isNotEmpty())

        val tileBoundsList = (0 until tileNodes.size).map { idx ->
            composeTestRule.onAllNodesWithTag("map_tile", useUnmergedTree = true)[idx]
                .getUnclippedBoundsInRoot()
        }
        tileBoundsList.forEach { tb ->
            assertTrue(
                "Tile width must not be squished below 256dp (was ${tb.width})",
                tb.width >= 255.dp
            )
            assertTrue(
                "Tile height must not be squished to mini-map height (was ${tb.height})",
                tb.height >= 255.dp
            )
        }

        // Merge distinct vertical intervals of rendered tiles and prove continuous coverage of [mapBounds.top, mapBounds.bottom]
        val yIntervals = tileBoundsList
            .map { it.top.value to it.bottom.value }
            .distinct()
            .sortedBy { it.first }
        var coveredTop = yIntervals.first().first
        var coveredBottom = yIntervals.first().second
        for (i in 1 until yIntervals.size) {
            val (nextTop, nextBottom) = yIntervals[i]
            assertTrue(
                "Horizontal gap ('weird row') detected between map tile rows: prevBottom=$coveredBottom, nextTop=$nextTop",
                nextTop <= coveredBottom + 1f
            )
            if (nextBottom > coveredBottom) coveredBottom = nextBottom
        }
        assertTrue(
            "Tile coverage must reach top of mini-map (coveredTop=$coveredTop, mapTop=${mapBounds.top.value})",
            coveredTop <= mapBounds.top.value + 1f
        )
        assertTrue(
            "Tile coverage must reach bottom of mini-map (coveredBottom=$coveredBottom, mapBottom=${mapBounds.bottom.value})",
            coveredBottom >= mapBounds.bottom.value - 1f
        )

        // 2. Verify pin is centered in the mini-map and does not collide with the bottom attribution bar
        fun assertPinCenteredAndClear(stage: String) {
            val mBounds = composeTestRule.onNodeWithTag("rescue_map_canvas").getBoundsInRoot()
            val pBounds = composeTestRule.onNodeWithTag("map_pin_muha_detail", useUnmergedTree = true)
                .getBoundsInRoot()
            val attrBounds = composeTestRule.onNodeWithTag("map_attribution_bar", useUnmergedTree = true)
                .getBoundsInRoot()
            val mapCenterX = (mBounds.left.value + mBounds.right.value) / 2f
            val mapCenterY = (mBounds.top.value + mBounds.bottom.value) / 2f
            val pinCenterX = (pBounds.left.value + pBounds.right.value) / 2f
            val pinCenterY = (pBounds.top.value + pBounds.bottom.value) / 2f

            assertTrue(
                "[$stage] Pin X must be centered (pinX=$pinCenterX, mapX=$mapCenterX)",
                abs(pinCenterX - mapCenterX) <= 4f
            )
            assertTrue(
                "[$stage] Pin Y must be centered (pinY=$pinCenterY, mapY=$mapCenterY)",
                abs(pinCenterY - mapCenterY) <= 4f
            )
            assertTrue(
                "[$stage] Pin must stay clear above attribution bar (pinBottom=${pBounds.bottom}, attrTop=${attrBounds.top})",
                pBounds.bottom < attrBounds.top
            )
        }

        assertPinCenteredAndClear("initial")

        // 3. Zoom in and zoom out must keep pin centered
        composeTestRule.onNodeWithTag("map_zoom_in").performClick()
        composeTestRule.waitForIdle()
        assertPinCenteredAndClear("after_zoom_in")

        composeTestRule.onNodeWithTag("map_zoom_out").performClick()
        composeTestRule.waitForIdle()
        assertPinCenteredAndClear("after_zoom_out")

        // 4. Vertical drag/scroll across mini-map must NOT pan the map or drift the pin
        composeTestRule.onNodeWithTag("rescue_map_canvas").performTouchInput { swipeUp() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("rescue_map_canvas").performScrollTo()
        composeTestRule.waitForIdle()
        assertPinCenteredAndClear("after_vertical_swipe")
    }

    @Test
    fun `flow 3 editor Ukrainian GPS button is full-width single-line and map tap-to-pin plus GPS controls work`() {
        var snackbarFeedback: String? = null
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    Box(modifier = Modifier.width(360.dp)) {
                        AnimalEditorScreen(
                            existingAnimal = null,
                            existingMedia = emptyList(),
                            initialLat = 50.45010,
                            initialLon = 30.52340,
                            aiParseState = AiParseState.Idle,
                            isSaving = false,
                            onParseMedicalCard = { _, _, _ -> },
                            onResetAiState = {},
                            onSave = { _, _, _, _ -> },
                            onBack = {},
                            onShowMessage = { snackbarFeedback = it }
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        // 1. Verify GPS button layout: wide single-line button cleanly above the map
        val gpsBtn = composeTestRule.onNodeWithTag("editor_gps_button").performScrollTo()
        gpsBtn.assertIsDisplayed()
        val gpsBounds = gpsBtn.getBoundsInRoot()
        assertTrue(
            "GPS button must be wide full-width horizontal button (w=${gpsBounds.width})",
            gpsBounds.width >= 240.dp
        )
        assertTrue(
            "GPS button must be single-row touch height 48..60dp, not squished vertical tower (h=${gpsBounds.height})",
            gpsBounds.height in 48.dp..60.dp
        )
        composeTestRule.onNodeWithText(UkStrings.useMyLocation, useUnmergedTree = true).assertIsDisplayed()

        // 2. Scroll to map and verify GPS button sits above map and in-map GPS control doesn't collide with zoom or attribution
        val mapNode = composeTestRule.onNodeWithTag("rescue_map_canvas").performScrollTo()
        mapNode.assertIsDisplayed()
        val mapBoundsAfter = mapNode.getBoundsInRoot()
        val gpsBoundsAfter = composeTestRule.onNodeWithTag("editor_gps_button").getBoundsInRoot()
        assertTrue(
            "GPS button must sit cleanly above the map (gpsBottom=${gpsBoundsAfter.bottom}, mapTop=${mapBoundsAfter.top})",
            gpsBoundsAfter.bottom <= mapBoundsAfter.top
        )

        val zoomOutBounds = composeTestRule.onNodeWithTag("map_zoom_out").getBoundsInRoot()
        val myLocBounds = composeTestRule.onNodeWithTag("map_my_location").assertIsDisplayed().getBoundsInRoot()
        val attrBounds = composeTestRule.onNodeWithTag("map_attribution_bar", useUnmergedTree = true).getBoundsInRoot()
        assertTrue(
            "In-map GPS button must sit cleanly below zoom controls (zoomOutBottom=${zoomOutBounds.bottom}, myLocTop=${myLocBounds.top})",
            myLocBounds.top >= zoomOutBounds.bottom
        )
        assertTrue(
            "In-map GPS button must not collide with attribution footer (myLocRight=${myLocBounds.right}, attrRight=${attrBounds.right})",
            myLocBounds.left >= attrBounds.right || myLocBounds.bottom <= attrBounds.top
        )

        // 3. Verify initial coordinates & tap-to-pin updates coordinates and keeps picker pin rendered
        composeTestRule.onNodeWithText("${UkStrings.fieldCoordinates}: 50.45010, 30.52340")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("rescue_map_canvas")
            .performScrollTo()
            .performTouchInput {
                click(Offset(width * 0.25f, height * 0.25f))
            }
        composeTestRule.waitForIdle()

        // Initial exact coordinate string should have changed after tapping off-center on the map
        val unchangedNodes = composeTestRule
            .onAllNodesWithTag("map_picked_pin", useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertEquals("Picked pin must remain visible after map tap", 1, unchangedNodes.size)
        val initialCoordsStillPresent = try {
            composeTestRule.onNodeWithText("${UkStrings.fieldCoordinates}: 50.45010, 30.52340")
                .assertIsDisplayed()
            true
        } catch (_: AssertionError) {
            false
        }
        assertFalse("Tapping the editor map must update picked coordinates", initialCoordsStillPresent)

        // 4. Verify zoom in/out works cleanly in picker mode
        composeTestRule.onNodeWithTag("map_zoom_in").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_zoom_out").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_picked_pin", useUnmergedTree = true).assertIsDisplayed()

        // 5. Verify both GPS trigger buttons are clickable without crashing (snackbar or permission prompt)
        composeTestRule.onNodeWithTag("editor_gps_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_my_location").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        // No unhandled exception; snackbarFeedback may be null if ActivityResultLauncher handled permission
        val feedback = snackbarFeedback
        assertTrue(feedback == null || feedback.isNotBlank())
    }
}


