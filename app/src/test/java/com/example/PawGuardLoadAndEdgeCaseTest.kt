package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.NotificationHelper
import com.example.data.ReportExporter
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.localization.UkStrings
import com.example.model.ActivityAction
import com.example.model.ActivityLog
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AnimalsListScreen
import com.example.ui.screens.RescueMapScreen
import com.example.ui.theme.PawGuardTheme
import com.example.viewmodel.AnimalFilters
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class PawGuardLoadAndEdgeCaseTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun buildTenUserLoadDataset(): List<AnimalRecord> {
        val edgeAges = listOf(
            "0 days",
            "2 weeks",
            "3 місяці",
            "18+ years",
            "",
            "=SUM(A1:A5)",
            "+6 months",
            "-1 year (est)",
            "@unknown",
            "2 роки 🐾"
        )
        val statuses = AnimalStatus.entries
        return (0 until 10).flatMap { userIdx ->
            (0 until 4).map { animalIdx ->
                val globalIdx = userIdx * 4 + animalIdx
                AnimalRecord(
                    id = "load_u${userIdx}_a$animalIdx",
                    name = "Pet_${userIdx}_$animalIdx",
                    species = if (globalIdx % 2 == 0) AnimalSpecies.DOG.name else AnimalSpecies.CAT.name,
                    status = statuses[globalIdx % statuses.size].name,
                    age = edgeAges[globalIdx % edgeAges.size],
                    sex = AnimalSex.entries[globalIdx % AnimalSex.entries.size].name,
                    tagNumber = "UA-${1000 + globalIdx}",
                    healthNotes = if (globalIdx % 3 == 0) "Needs warm shelter, check paw" else "Healthy",
                    vaccinations = if (globalIdx % 2 == 0) listOf("Rabies 2026") else emptyList(),
                    urgentAdoption = globalIdx % 4 == 0,
                    urgentReason = if (globalIdx % 4 == 0) "Urgent frost alert" else "",
                    latitude = 50.4501 + (userIdx * 0.005),
                    longitude = 30.5234 - (animalIdx * 0.005),
                    locationLabel = "Sector $userIdx-$animalIdx",
                    photoCount = 4L,
                    videoCount = if (animalIdx == 3) 1L else 0L,
                    createdByUid = "user_$userIdx",
                    createdByName = "Rescuer $userIdx"
                )
            }
        }
    }

    @Test
    fun `Edge cases age values and CSV formula neutralization preserve valid coordinates`() = runTest {
        assertEquals("'=SUM(A1)", ReportExporter.escapeCsv("=SUM(A1)"))
        assertEquals("'+3 months", ReportExporter.escapeCsv("+3 months"))
        assertEquals("'-2 years", ReportExporter.escapeCsv("-2 years"))
        assertEquals("'@handle", ReportExporter.escapeCsv("@handle"))
        // Negative numeric coordinates must NOT be prefixed with an apostrophe
        assertEquals("-122.41940", ReportExporter.escapeCsv("-122.41940"))
        assertEquals("50.45010", ReportExporter.escapeCsv("50.45010"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val dataset = buildTenUserLoadDataset()
        assertEquals(40, dataset.size)

        val startMs = System.currentTimeMillis()
        val csvResult = ReportExporter.exportCsvFile(context, dataset, UkStrings)
        val elapsedMs = System.currentTimeMillis() - startMs

        assertTrue("CSV export of 40 edge-case records must succeed", csvResult.isSuccess)
        val lines = csvResult.getOrThrow().readLines(Charsets.UTF_8)
        assertEquals("Header + 40 animal rows expected", 41, lines.size)
        val fullText = lines.joinToString("\n")
        assertTrue(fullText.contains("'=SUM(A1:A5)"))
        assertTrue(fullText.contains("'+6 months"))
        assertTrue(fullText.contains("'-1 year (est)"))
        assertTrue(fullText.contains("'@unknown"))
        assertTrue(fullText.contains("2 роки 🐾"))
        assertFalse("Raw unescaped formula cell must not appear", fullText.contains(",=SUM("))
        assertTrue("CSV export of 40 rows should complete quickly (<2000ms), took ${elapsedMs}ms", elapsedMs < 2000L)
    }

    @Test
    fun `Load test animals list renders 40 multi-user records with 4 photos each and filters cleanly`() {
        val dataset = buildTenUserLoadDataset()
        var chosenStatus: AnimalStatus? = null
        var urgentToggled = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalsListScreen(
                        animals = dataset,
                        totalAnimalsCount = dataset.size,
                        filters = AnimalFilters(),
                        userRole = UserRole.ADMIN,
                        isExporting = false,
                        onSearchChange = {},
                        onStatusFilterChange = { chosenStatus = it },
                        onSpeciesFilterChange = {},
                        onToggleUrgentOnly = { urgentToggled = true },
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
        composeTestRule.onNodeWithText("${EnStrings.statusAll} (40)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("animal_card_load_u0_a0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("list_filter_on_street").performClick()
        composeTestRule.onNodeWithTag("list_filter_urgent").performClick()
        composeTestRule.waitForIdle()

        assertEquals(AnimalStatus.ON_STREET, chosenStatus)
        assertTrue(urgentToggled)
    }

    @Test
    fun `Load test rescue map renders 40 pins concurrently without crash`() {
        val dataset = buildTenUserLoadDataset()
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    RescueMapScreen(
                        animals = dataset,
                        filters = AnimalFilters(),
                        userRole = UserRole.VOLUNTEER,
                        onStatusFilterChange = {},
                        onToggleUrgentOnly = {},
                        onUpdateAnimalStatus = { _, _ -> },
                        onOpenAnimalDetail = {},
                        onAddAnimalAtLocation = { _, _ -> },
                        onShowMessage = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("interactive_rescue_map").assertIsDisplayed()
        composeTestRule.onNodeWithText("${EnStrings.statusAll} (40)").assertIsDisplayed()
    }

    @Test
    fun `Load test admin dashboard computes analytics across 40 animals, 10 users, and 50 logs`() {
        val dataset = buildTenUserLoadDataset()
        val users = (0 until 10).map { i ->
            UserProfile(
                uid = "user_$i",
                displayName = "Rescuer $i",
                email = "rescuer$i@example.com",
                role = if (i == 0) UserRole.ADMIN.wireValue else if (i == 9) UserRole.VIEWER.wireValue else UserRole.VOLUNTEER.wireValue
            )
        }
        val logs = (0 until 50).map { i ->
            ActivityLog(
                id = "log_$i",
                actorUid = "user_${i % 10}",
                actorName = "Rescuer ${i % 10}",
                actorRole = UserRole.VOLUNTEER.wireValue,
                action = ActivityAction.ANIMAL_CREATED.name,
                targetId = "load_u${i % 10}_a${i % 4}",
                targetName = "Pet_${i % 10}_${i % 4}",
                details = "Load log #$i"
            )
        }

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    AdminDashboardScreen(
                        animals = dataset,
                        users = users,
                        activityLogs = logs,
                        currentUserRole = UserRole.ADMIN,
                        currentUserId = "user_0",
                        isExporting = false,
                        onUpdateUserRole = { _, _ -> },
                        onExportPdf = {},
                        onExportCsv = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(UkStrings.adminDashboardTitle).assertIsDisplayed()
        // 40 animals, 50% vaccinated (even indices), 10 urgent (every 4th), 10 team members
        composeTestRule.onNodeWithText("50%").assertIsDisplayed()
    }

    @Test
    fun `Load test burst summary notification handles 40 simultaneous remote arrivals cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dataset = buildTenUserLoadDataset()
        NotificationHelper.postBurstSummaryNotification(context, dataset, UkStrings)
        NotificationHelper.postBurstSummaryNotification(context, dataset, EnStrings)
    }
}
