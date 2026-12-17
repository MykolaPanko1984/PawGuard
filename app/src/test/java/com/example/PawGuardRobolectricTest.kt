package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.ReportExporter
import com.example.localization.AppLanguage
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.localization.UkStrings
import com.example.localization.stringsFor
import com.example.model.ActivityAction
import com.example.model.ActivityLog
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.InAppNotification
import com.example.model.SyncBadgeState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AlertsProfileScreen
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class PawGuardRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleAnimals = listOf(
        AnimalRecord(
            id = "anm_1",
            name = "Patron",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.ON_STREET.name,
            age = "2 years",
            sex = AnimalSex.MALE.name,
            tagNumber = "UA-1001",
            healthNotes = "Healthy, needs warm foster",
            vaccinations = listOf("Rabies 2026-01"),
            urgentAdoption = true,
            urgentReason = "Cold weather tonight",
            latitude = 50.4501,
            longitude = 30.5234,
            locationLabel = "Kyiv Central Park",
            photoCount = 3L,
            createdByUid = "u1",
            createdByName = "Olena"
        ),
        AnimalRecord(
            id = "anm_2",
            name = "Murchyk",
            species = AnimalSpecies.CAT.name,
            status = AnimalStatus.IN_SHELTER.name,
            age = "8 months",
            sex = AnimalSex.FEMALE.name,
            tagNumber = "UA-2042",
            healthNotes = "Vaccinated and spayed",
            vaccinations = listOf("FVRCP 2026-02"),
            urgentAdoption = false,
            latitude = 49.8397,
            longitude = 24.0297,
            locationLabel = "Lviv Shelter #2",
            photoCount = 4L,
            createdByUid = "u1",
            createdByName = "Olena"
        )
    )

    @Test
    fun `CUJ animals list filters and inline status dropdown updates status`() {
        var selectedFilterStatus: AnimalStatus? = null
        var updatedAnimal: AnimalRecord? = null
        var updatedStatus: AnimalStatus? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalsListScreen(
                        animals = sampleAnimals,
                        totalAnimalsCount = sampleAnimals.size,
                        filters = AnimalFilters(status = selectedFilterStatus),
                        userRole = UserRole.ADMIN,
                        isExporting = false,
                        onSearchChange = {},
                        onStatusFilterChange = { selectedFilterStatus = it },
                        onSpeciesFilterChange = {},
                        onToggleUrgentOnly = {},
                        onUpdateAnimalStatus = { animal, st ->
                            updatedAnimal = animal
                            updatedStatus = st
                        },
                        onOpenAnimalDetail = {},
                        onAddAnimal = {},
                        onExportCsv = {},
                        onExportPdf = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Patron").assertIsDisplayed()
        composeTestRule.onNodeWithText("Murchyk").assertIsDisplayed()

        // Tap status filter chip
        composeTestRule.onNodeWithTag("list_filter_on_street").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AnimalStatus.ON_STREET, selectedFilterStatus)

        // Open inline status dropdown on Patron and switch to In foster care
        composeTestRule.onNodeWithTag("card_status_dropdown_anm_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_option_in_foster").performClick()
        composeTestRule.waitForIdle()

        assertEquals("anm_1", updatedAnimal?.id)
        assertEquals(AnimalStatus.IN_FOSTER, updatedStatus)
    }

    @Test
    fun `CUJ animal editor validates required name and submits complete record`() {
        var savedRecord: AnimalRecord? = null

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
                        onSave = { rec, _, _, _ -> savedRecord = rec },
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // Try saving without name -> should trigger validation error and NOT submit
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(null, savedRecord)

        // Fill fields and save
        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("Barsik")
        composeTestRule.onNodeWithTag("editor_species_cat").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("editor_age_input").performScrollTo().performTextInput("1 year")
        composeTestRule.onNodeWithTag("editor_details_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_microchip_input").performScrollTo().performTextInput("UA-777")
        composeTestRule.onNodeWithTag("editor_vaccinations_input").performScrollTo().performTextInput("Rabies 2026")
        composeTestRule.onNodeWithTag("editor_add_vaccine_btn").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertNotNull(savedRecord)
        assertEquals("Barsik", savedRecord?.name)
        assertEquals(AnimalSpecies.CAT.name, savedRecord?.species)
        assertEquals("1 year", savedRecord?.age)
        assertEquals("UA-777", savedRecord?.tagNumber)
        assertTrue(savedRecord?.vaccinations?.contains("Rabies 2026") == true)
    }

    @Test
    fun `CUJ admin dashboard renders analytics, roles, audit logs, and triggers exports`() {
        var pdfTriggered = false
        var csvTriggered = false
        val users = listOf(
            UserProfile(uid = "admin_1", displayName = "Lead Admin", email = "punkfranuk@gmail.com", role = "admin"),
            UserProfile(uid = "vol_2", displayName = "Olena V", email = "olena@example.com", role = "volunteer")
        )
        val logs = listOf(
            ActivityLog(
                id = "log_1",
                actorUid = "vol_2",
                actorName = "Olena V",
                actorRole = "volunteer",
                action = ActivityAction.ANIMAL_CREATED.name,
                targetId = "anm_1",
                targetName = "Patron",
                details = "Pinned at Kyiv Central Park"
            )
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AdminDashboardScreen(
                        animals = sampleAnimals,
                        users = users,
                        activityLogs = logs,
                        currentUserRole = UserRole.ADMIN,
                        currentUserId = "admin_1",
                        isExporting = false,
                        onUpdateUserRole = { _, _ -> },
                        onExportPdf = { pdfTriggered = true },
                        onExportCsv = { csvTriggered = true }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Admin & Analytics").assertIsDisplayed()
        composeTestRule.onNodeWithText("100%").assertIsDisplayed() // Both sample animals have vaccinations

        composeTestRule.onNodeWithTag("admin_export_pdf_btn").performClick()
        composeTestRule.onNodeWithTag("admin_export_csv_btn").performClick()
        composeTestRule.waitForIdle()
        assertTrue(pdfTriggered)
        assertTrue(csvTriggered)
    }

    @Test
    fun `CUJ instant language switching toggles English to Ukrainian`() {
        var language by mutableStateOf(AppLanguage.EN)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides stringsFor(language)) {
                PawGuardTheme {
                    AlertsProfileScreen(
                        userProfile = UserProfile(
                            uid = "admin_1",
                            displayName = "Lead Admin",
                            email = "punkfranuk@gmail.com",
                            role = "admin"
                        ),
                        userRole = UserRole.ADMIN,
                        currentLanguage = language,
                        syncState = SyncBadgeState.ONLINE_SYNCED,
                        notifications = listOf(
                            InAppNotification(
                                id = "n1",
                                animalId = "anm_1",
                                animalName = "Patron",
                                urgent = true,
                                message = "Urgent adoption needed: Patron",
                                timestampMillis = 1700000000000L
                            )
                        ),
                        onLanguageChange = { language = it },
                        onMarkAllRead = {},
                        onNotificationClick = {},
                        onSignOut = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(EnStrings.alertsCenterTitle).assertIsDisplayed()

        // Tap Ukrainian button
        composeTestRule.onNodeWithTag("lang_btn_uk").performClick()
        composeTestRule.waitForIdle()

        assertEquals(AppLanguage.UK, language)
        composeTestRule.onNodeWithText(UkStrings.alertsCenterTitle).assertIsDisplayed()
        composeTestRule.onNodeWithText(UkStrings.signOut).assertIsDisplayed()
    }

    @Test
    fun `CUJ animal detail screen displays full profile, vaccinations, and triggers edit`() {
        var editClicked = false
        var statusChangedTo: AnimalStatus? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalDetailScreen(
                        animal = sampleAnimals.first(),
                        mediaItems = emptyList(),
                        userRole = UserRole.ADMIN,
                        currentUserId = "admin_1",
                        onBack = {},
                        onEdit = { editClicked = true },
                        onDelete = {},
                        onStatusChange = { statusChangedTo = it }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Healthy, needs warm foster").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Rabies 2026-01").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("detail_edit_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(editClicked)

        composeTestRule.onNodeWithTag("detail_status_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_option_placed").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AnimalStatus.PLACED, statusChangedTo)
    }

    @Test
    fun `CUJ delete confirmation only deletes after admin confirms`() {
        var deleteClicked = false
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalDetailScreen(
                        animal = sampleAnimals.first(),
                        mediaItems = emptyList(),
                        userRole = UserRole.ADMIN,
                        currentUserId = "admin_1",
                        onBack = {},
                        onEdit = {},
                        onDelete = { deleteClicked = true },
                        onStatusChange = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("detail_delete_button").performClick()
        composeTestRule.onNodeWithText(EnStrings.deleteConfirmTitle).assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_delete_cancel_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse(deleteClicked)

        composeTestRule.onNodeWithTag("detail_delete_button").performClick()
        composeTestRule.onNodeWithTag("detail_delete_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(deleteClicked)
    }

    @Test
    fun `CUJ alerts mark read sign out and notification navigation callbacks`() {
        var markedRead = false
        var signedOut = false
        var clickedNotification: InAppNotification? = null
        val notification = InAppNotification(
            id = "alert_1",
            animalId = "anm_1",
            animalName = "Patron",
            urgent = true,
            message = "Urgent rescue needed",
            timestampMillis = 1700000000000L,
            read = false
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AlertsProfileScreen(
                        userProfile = UserProfile(uid = "u1", displayName = "Olena", email = "olena@example.com", role = "volunteer"),
                        userRole = UserRole.VOLUNTEER,
                        currentLanguage = AppLanguage.EN,
                        syncState = SyncBadgeState.ONLINE_SYNCED,
                        notifications = listOf(notification),
                        onLanguageChange = {},
                        onMarkAllRead = { markedRead = true },
                        onNotificationClick = { clickedNotification = it },
                        onSignOut = { signedOut = true }
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("alert_item_alert_1").performScrollTo().performClick()
        assertEquals("alert_1", clickedNotification?.id)
        composeTestRule.onNodeWithTag("mark_all_read_btn").performScrollTo().performClick()
        assertTrue(markedRead)
        composeTestRule.onNodeWithTag("sign_out_button").performScrollTo().performClick()
        assertTrue(signedOut)
    }

    @Test
    fun `CUJ team role dropdown updates another users role`() {
        var updatedUser: UserProfile? = null
        var updatedRole: UserRole? = null
        val team = listOf(
            UserProfile(uid = "admin_1", displayName = "Admin", email = "admin@example.com", role = "admin"),
            UserProfile(uid = "vol_2", displayName = "Olena", email = "olena@example.com", role = "volunteer")
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AdminDashboardScreen(
                        animals = sampleAnimals,
                        users = team,
                        activityLogs = emptyList(),
                        currentUserRole = UserRole.ADMIN,
                        currentUserId = "admin_1",
                        isExporting = false,
                        onUpdateUserRole = { user, role ->
                            updatedUser = user
                            updatedRole = role
                        },
                        onExportPdf = {},
                        onExportCsv = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("user_role_dropdown_vol_2").performScrollTo().performClick()
        composeTestRule.onNodeWithText(EnStrings.roleViewer).performClick()
        composeTestRule.waitForIdle()
        assertEquals("vol_2", updatedUser?.uid)
        assertEquals(UserRole.VIEWER, updatedRole)
    }

    @Test
    fun `CSV export and PDF summary formatting support English and Ukrainian`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val csvResult = ReportExporter.exportCsvFile(context, sampleAnimals, UkStrings)
        assertTrue("CSV export should succeed", csvResult.isSuccess)
        val csvFile = csvResult.getOrThrow()
        assertTrue(csvFile.exists() && csvFile.length() > 0)
        val csvContent = csvFile.readText(Charsets.UTF_8)
        assertTrue("CSV should start with UTF-8 BOM", csvContent.startsWith("\uFEFF"))
        assertTrue("CSV should contain Patron", csvContent.contains("Patron"))
        assertTrue("CSV should contain Ukrainian status label", csvContent.contains("На вулиці"))
        assertTrue(
            "CSV should properly quote fields with commas",
            csvContent.contains("\"Healthy, needs warm foster\"")
        )
        assertEquals("\"Hello, \"\"World\"\"\"", ReportExporter.escapeCsv("Hello, \"World\""))

        val enSummary = ReportExporter.buildSummaryLine(sampleAnimals, EnStrings)
        assertTrue(enSummary.contains("On the street: 1"))
        assertTrue(enSummary.contains("In a shelter: 1"))
        assertTrue(enSummary.contains("Urgent Needs: 1"))

        val ukSummary = ReportExporter.buildSummaryLine(sampleAnimals, UkStrings)
        assertTrue(ukSummary.contains("На вулиці: 1"))
        assertTrue(ukSummary.contains("У притулку: 1"))

        val pdfModel = ReportExporter.buildPdfReportModel(sampleAnimals, UkStrings, dateText = "2026-12-01 10:00")
        assertEquals(1, pdfModel.pages.size)
        assertEquals(2, pdfModel.pages.single().cards.size)
        assertTrue(pdfModel.summaryLine.contains("На вулиці: 1"))
        assertTrue(pdfModel.pages.single().cards[0].headerText.contains("Patron"))
        assertEquals(UkStrings.statusInShelter, pdfModel.pages.single().cards[1].statusLabel)
    }
}
