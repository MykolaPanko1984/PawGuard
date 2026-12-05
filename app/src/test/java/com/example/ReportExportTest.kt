package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.core.content.FileProvider
import com.example.data.ReportExporter
import com.example.fakes.FakeAuthIdentityProvider
import com.example.fakes.FakeConnectivitySource
import com.example.fakes.FakeLanguagePreferences
import com.example.fakes.FakeMedicalCardAiService
import com.example.fakes.FakePawGuardRepository
import com.example.fakes.FakeReportExportContract
import com.example.localization.AppLanguage
import com.example.localization.EnStrings
import com.example.localization.UkStrings
import com.example.model.ActivityAction
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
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
class ReportExportTest {

    private val testDispatcher = StandardTestDispatcher()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val storesToClear = mutableListOf<ViewModelStore>()

    private val shelterDog = AnimalRecord(
        id = "exp_1",
        name = "=HYPERLINK(\"http://evil\",\"Patron\")",
        species = AnimalSpecies.DOG.name,
        status = AnimalStatus.IN_SHELTER.name,
        shelterName = "Притулок Сіріус, Київ",
        age = "2 years",
        sex = AnimalSex.MALE.name,
        tagNumber = "+CMD",
        healthNotes = "@SUM(A1:A2)\nHealthy & friendly",
        vaccinations = listOf("Rabies 2026", "DHPPi"),
        urgentAdoption = true,
        urgentReason = "-alert(\"xss\")",
        latitude = -33.8688,
        longitude = 151.2093,
        locationLabel = "Kyiv, \"Central\"",
        photoCount = 2,
        videoCount = 1,
        createdByName = "Olena"
    )

    private val streetCat = AnimalRecord(
        id = "exp_2",
        name = "Мурка",
        species = AnimalSpecies.CAT.name,
        status = AnimalStatus.ON_STREET.name,
        shelterName = "StaleShelterShouldNeverExport",
        age = "1 рік",
        sex = AnimalSex.FEMALE.name,
        tagNumber = "UA-222",
        healthNotes = "Оглянута",
        vaccinations = emptyList(),
        urgentAdoption = false,
        latitude = 50.4501,
        longitude = 30.5234,
        locationLabel = "Поділ",
        createdByName = "Taras"
    )

    @Before
    fun setUp() {
        val providerClass = context.classLoader.loadClass(FileProvider::class.java.name)
        val cacheField = providerClass
            .getDeclaredField("sCache")
            .apply { isAccessible = true }
        val cache = cacheField.get(null) as? MutableMap<*, *>
            ?: error("FileProvider sCache is not a mutable map")
        cache.clear()
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        storesToClear.forEach { it.clear() }
        storesToClear.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun `CSV export verifies filtering, localization, RFC-4180 escaping, formula neutralization, and shelter rules`() =
        runTest(testDispatcher) {
            // Export filtered list (both animals) in Ukrainian
            val ukResult = ReportExporter.exportCsvFile(context, listOf(shelterDog, streetCat), UkStrings)
            assertTrue("CSV export must succeed", ukResult.isSuccess)
            val ukFile = ukResult.getOrThrow()
            try {
                val csv = ukFile.readText(Charsets.UTF_8)
                assertTrue("CSV must include UTF-8 BOM for Excel Cyrillic compatibility", csv.startsWith("\uFEFF"))

                val lines = csv.trim().lines()
                assertEquals("Header + 2 data rows expected", 3, lines.size)
                assertTrue(lines[0].contains("ID,Name,Species,Status,ShelterName,AdopterName,AdopterPhone,AdopterAddress,FosterName,FosterPhone,FosterAddress,Age,Sex,TagNumber"))

                // Formula neutralization on =, +, @, non-numeric -, while preserving negative coordinate -33.8688
                val row1 = lines[1]
                assertTrue("Formula starting with = must be neutralized", row1.contains("\"'=HYPERLINK("))
                assertTrue("Formula starting with + must be neutralized", row1.contains("'+CMD"))
                assertTrue("Formula starting with @ must be neutralized", row1.contains("'@SUM(A1:A2) Healthy & friendly"))
                assertTrue("Non-numeric - formula must be neutralized", row1.contains("'-alert(\"\"xss\"\")"))
                assertTrue("Numeric negative latitude must remain numeric", row1.contains(",-33.86880,"))
                assertFalse("Numeric negative latitude must not be formula-prefixed", row1.contains("'-33.86880"))
                assertTrue("Quoted location with comma must be RFC-4180 escaped", row1.contains("\"Kyiv, \"\"Central\"\"\""))
                assertTrue("Ukrainian IN_SHELTER status localized", row1.contains(UkStrings.statusInShelter))
                assertTrue("Shelter name exported for IN_SHELTER", row1.contains("\"Притулок Сіріус, Київ\""))

                // Non-shelter animal must NOT export stale shelterName
                val row2 = lines[2]
                assertTrue(row2.contains(UkStrings.statusOnStreet))
                assertFalse("Stale shelterName must be cleared for non-shelter records", row2.contains("StaleShelterShouldNeverExport"))
            } finally {
                ukFile.delete()
            }

            // Export filtered subset (only streetCat) in English
            val enFiltered = ReportExporter.exportCsvFile(context, listOf(streetCat), EnStrings)
            assertTrue(enFiltered.isSuccess)
            val enFile = enFiltered.getOrThrow()
            try {
                val lines = enFile.readText(Charsets.UTF_8).trim().lines()
                assertEquals("Filtered export should contain header + 1 row", 2, lines.size)
                assertTrue(lines[1].contains(EnStrings.speciesCat))
                assertTrue(lines[1].contains(EnStrings.statusOnStreet))
            } finally {
                enFile.delete()
            }
        }

    @Test
    fun `PDF report model verifies localization, shelter rules, urgent flags, coordinates, and multi-page pagination`() {
        // 1. Single-page Ukrainian model: verifies shelter inclusion for IN_SHELTER, omission for ON_STREET, urgent tag & coordinates fallback
        val noLabelCat = streetCat.copy(locationLabel = "")
        val ukModel = ReportExporter.buildPdfReportModel(
            animals = listOf(shelterDog, noLabelCat),
            strings = UkStrings,
            dateText = "2026-12-01 12:00"
        )
        assertEquals(1, ukModel.pages.size)
        assertTrue(ukModel.title.contains(UkStrings.exportReport))
        assertTrue(ukModel.subtitle.contains("2026-12-01 12:00"))
        assertTrue(ukModel.subtitle.contains("${UkStrings.totalAnimals}: 2"))
        assertTrue(ukModel.summaryLine.contains("${UkStrings.statusInShelter}: 1"))
        assertTrue(ukModel.summaryLine.contains("${UkStrings.statusOnStreet}: 1"))
        assertTrue(ukModel.summaryLine.contains("${UkStrings.urgentNeeds}: 1"))

        val firstCard = ukModel.pages.single().cards[0]
        assertEquals(AnimalStatus.IN_SHELTER, firstCard.status)
        assertEquals(UkStrings.statusInShelter, firstCard.statusLabel)
        assertTrue("Shelter name must appear on IN_SHELTER card", firstCard.locationText.contains("Притулок Сіріус, Київ"))
        assertTrue("Urgent badge must appear on urgent card", firstCard.locationText.contains("[${UkStrings.urgentBadge}]"))
        assertTrue(firstCard.vaccinationsLine.contains("Rabies 2026, DHPPi"))
        assertTrue(firstCard.metadataLine.contains("2") && firstCard.metadataLine.contains("Olena"))

        val secondCard = ukModel.pages.single().cards[1]
        assertEquals(UkStrings.statusOnStreet, secondCard.statusLabel)
        assertFalse("Stale shelterName must never appear on non-shelter PDF card", secondCard.locationText.contains("StaleShelterShouldNeverExport"))
        assertTrue("Blank locationLabel falls back to formatted lat/lon", secondCard.locationText.contains("50.4501, 30.5234"))

        // 2. Multi-page English model (>6 cards exceeds A4 page 1 height and paginates deterministically)
        val manyAnimals = (1..12).map { idx ->
            shelterDog.copy(
                id = "multi_$idx",
                name = "Rescue Dog #$idx",
                shelterName = if (idx % 2 == 0) "Sirius Shelter" else "",
                status = if (idx % 2 == 0) AnimalStatus.IN_SHELTER.name else AnimalStatus.ON_STREET.name
            )
        }
        val enMulti = ReportExporter.buildPdfReportModel(
            animals = manyAnimals,
            strings = EnStrings,
            dateText = "2026-12-01 12:00"
        )
        assertTrue("12 animal cards must span at least 2 A4 pages", enMulti.pages.size >= 2)
        assertEquals(listOf(1, 2), enMulti.pages.map { it.pageNumber })
        assertEquals(12, enMulti.pages.sumOf { it.cards.size })
        assertTrue(enMulti.pages.first().cards.any { it.locationText.contains("Sirius Shelter") })
    }

    @Test
    fun `FileProvider share intent contract sets content URI, MIME type, and read permission flag for CSV and PDF`() =
        runTest(testDispatcher) {
            org.junit.Assume.assumeFalse(
                "AndroidX FileProvider SimplePathStrategy.belongsToRoot hardcodes '/' instead of File.separatorChar on Windows",
                System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)
            )
            val csvFile = ReportExporter.exportCsvFile(context, listOf(streetCat), EnStrings).getOrThrow()
            val pdfStubFile = java.io.File(csvFile.parentFile, "pawguard_report_contract.pdf").apply {
                writeText("%PDF-1.4\n%%EOF\n")
            }
            try {
                val csvIntent = ReportExporter.buildExportShareIntent(
                    context = context,
                    file = csvFile,
                    mimeType = "text/csv",
                    title = EnStrings.exportCsv
                )
                assertEquals(Intent.ACTION_SEND, csvIntent.action)
                assertEquals("text/csv", csvIntent.type)
                assertEquals(EnStrings.exportCsv, csvIntent.getStringExtra(Intent.EXTRA_SUBJECT))
                assertTrue(
                    "Share intent must grant URI read permission",
                    (csvIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0
                )
                @Suppress("DEPRECATION")
                val csvUri = csvIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                assertNotNull("Share intent must include EXTRA_STREAM URI", csvUri)
                assertEquals("content", csvUri?.scheme)
                assertEquals("${context.packageName}.fileprovider", csvUri?.authority)
                assertTrue(csvUri.toString().contains(csvFile.name))

                val pdfIntent = ReportExporter.buildExportShareIntent(
                    context = context,
                    file = pdfStubFile,
                    mimeType = "application/pdf",
                    title = EnStrings.exportPdf
                )
                assertEquals(Intent.ACTION_SEND, pdfIntent.action)
                assertEquals("application/pdf", pdfIntent.type)
                assertEquals(EnStrings.exportPdf, pdfIntent.getStringExtra(Intent.EXTRA_SUBJECT))
                @Suppress("DEPRECATION")
                val pdfUri = pdfIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                assertEquals("content", pdfUri?.scheme)
                assertEquals("${context.packageName}.fileprovider", pdfUri?.authority)
                assertTrue(pdfUri.toString().contains(pdfStubFile.name))
            } finally {
                csvFile.delete()
                pdfStubFile.delete()
            }
        }

    @Test
    fun `ViewModel exportCsv and exportPdf verify injectable share contract and failure feedback without external apps`() =
        runTest(testDispatcher) {
            val exporter = FakeReportExportContract()
            val repo = FakePawGuardRepository()
            val store = ViewModelStore()
            storesToClear.add(store)
            val vm = ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T = PawGuardViewModel(
                        repository = repo,
                        aiService = FakeMedicalCardAiService(),
                        connectivityMonitor = FakeConnectivitySource(true),
                        languagePreferences = FakeLanguagePreferences(AppLanguage.EN),
                        currentUserId = "vol_1",
                        appContext = context,
                        authIdentityProvider = FakeAuthIdentityProvider(),
                        reportExporter = exporter
                    ) as T
                }
            )[PawGuardViewModel::class.java]

            val snackbars = mutableListOf<String>()
            val unconfined = UnconfinedTestDispatcher(testScheduler)
            backgroundScope.launch(unconfined) { vm.language.collect {} }
            backgroundScope.launch(unconfined) { vm.currentUserRole.collect {} }
            backgroundScope.launch(unconfined) { vm.snackbarMessages.collect { snackbars.add(it) } }
            advanceUntilIdle()

            // 1. CSV export + share success
            vm.exportCsv(context, listOf(shelterDog))
            advanceUntilIdle()
            assertEquals(listOf(1), exporter.exportedCsvCounts)
            assertEquals("text/csv", exporter.shareCalls.last().mimeType)
            assertEquals(EnStrings.exportSuccess, snackbars.last())
            assertTrue(repo.recordedActions.contains(ActivityAction.REPORT_EXPORTED))

            // 2. PDF export when no external share app is installed -> surfaces noAppToOpenError
            exporter.shareReturnValue = false
            vm.exportPdf(context, listOf(shelterDog, streetCat))
            advanceUntilIdle()
            assertEquals(listOf(2), exporter.exportedPdfCounts)
            assertEquals("application/pdf", exporter.shareCalls.last().mimeType)
            assertEquals(EnStrings.noAppToOpenError, snackbars.last())

            // 3. Export generation failure -> surfaces exportError prefix and never invokes share
            val shareCountBefore = exporter.shareCalls.size
            exporter.pdfResultProvider = { _, _, _ -> Result.failure(IllegalStateException("Disk I/O error")) }
            vm.exportPdf(context, listOf(shelterDog))
            advanceUntilIdle()
            assertEquals(shareCountBefore, exporter.shareCalls.size)
            assertEquals("${EnStrings.exportError}Disk I/O error", snackbars.last())
            assertFalse(vm.isExporting.value)
        }
}
