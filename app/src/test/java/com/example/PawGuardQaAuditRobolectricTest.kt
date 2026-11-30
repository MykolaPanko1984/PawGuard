package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.example.data.MediaProcessor
import com.example.data.NotificationHelper
import com.example.data.ReportExporter
import com.example.localization.AppLanguage
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.localization.UkStrings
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
        composeTestRule.onNodeWithTag("detail_edit_btn").assertDoesNotExist()
        composeTestRule.onNodeWithTag("detail_delete_btn").assertDoesNotExist()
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
        composeTestRule.onNodeWithTag("detail_edit_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_delete_btn").assertIsDisplayed()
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
        composeTestRule.onNodeWithTag("interactive_rescue_map").assertIsDisplayed()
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
        composeTestRule.onNodeWithTag("editor_save_btn").performScrollTo().performClick()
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
        composeTestRule.onNodeWithTag("editor_save_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertNull("Unsafe video scheme must block save", saved)
        composeTestRule.onNodeWithText(EnStrings.invalidVideoUrlError).performScrollTo().assertIsDisplayed()

        // Replace with valid https URL and save
        composeTestRule.onNodeWithTag("editor_video_link_input").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("editor_video_link_input")
            .performScrollTo()
            .performTextInput("https://youtu.be/pawguard123")
        composeTestRule.onNodeWithTag("editor_save_btn").performScrollTo().performClick()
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
        composeTestRule.onNodeWithText("${UkStrings.actionAnimalCreated} • Rex")
            .performScrollTo()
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
        composeTestRule.onNodeWithText("${EnStrings.photosTitle} (3 / 3+)")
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

        composeTestRule.onNodeWithTag("editor_save_btn").performScrollTo().performClick()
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
        composeTestRule.onNodeWithTag("editor_save_btn").performScrollTo().performClick()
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

        composeTestRule.onNodeWithTag("editor_save_btn").performScrollTo().performClick()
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
        assertTrue("CSV header must contain ShelterName", csvText.contains("Status,ShelterName,Age"))
        assertTrue("CSV must include shelter name for IN_SHELTER animal", csvText.contains("Притулок Добрі Руки"))
        assertFalse("CSV must not export stale shelter name for non-shelter animal", csvText.contains("StaleShelterShouldNotExport"))
    }
}

