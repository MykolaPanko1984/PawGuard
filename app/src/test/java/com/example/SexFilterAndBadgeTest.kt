package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.localization.UkStrings
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.SterilizationStatus
import com.example.model.UserRole
import com.example.ui.components.formatAnimalAgeCompact
import com.example.ui.screens.AnimalsListScreen
import com.example.ui.theme.PawGuardTheme
import com.example.viewmodel.AnimalFilters
import com.example.viewmodel.PawGuardViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SexFilterAndBadgeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleAnimals = listOf(
        AnimalRecord(
            id = "anm_male",
            name = "Patron",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.ON_STREET.name,
            sex = AnimalSex.MALE.name,
            sterilizationStatus = SterilizationStatus.STERILIZED.wireValue,
            age = "2 years",
            locationLabel = "Kyiv",
            createdByUid = "u1",
            createdByName = "Olena"
        ),
        AnimalRecord(
            id = "anm_female",
            name = "Murchyk",
            species = AnimalSpecies.CAT.name,
            status = AnimalStatus.IN_SHELTER.name,
            sex = AnimalSex.FEMALE.name,
            sterilizationStatus = SterilizationStatus.NOT_STERILIZED.wireValue,
            age = "1 year",
            locationLabel = "Lviv",
            createdByUid = "u1",
            createdByName = "Olena"
        ),
        AnimalRecord(
            id = "anm_unknown",
            name = "Fluffy",
            species = AnimalSpecies.CAT.name,
            status = AnimalStatus.IN_FOSTER.name,
            sex = AnimalSex.UNKNOWN.name,
            sterilizationStatus = SterilizationStatus.UNKNOWN.wireValue,
            age = "6 months",
            locationLabel = "Odesa",
            createdByUid = "u1",
            createdByName = "Olena"
        )
    )

    @Test
    fun `filterAnimals filters accurately by sex and updates activeFilterCount`() {
        val maleFilter = AnimalFilters(sex = AnimalSex.MALE)
        assertEquals(1, maleFilter.activeFilterCount())
        assertTrue(maleFilter.hasActiveFilters())
        assertEquals(
            listOf("anm_male"),
            PawGuardViewModel.filterAnimals(sampleAnimals, maleFilter).map { it.id }
        )

        val femaleFilter = AnimalFilters(sex = AnimalSex.FEMALE)
        assertEquals(
            listOf("anm_female"),
            PawGuardViewModel.filterAnimals(sampleAnimals, femaleFilter).map { it.id }
        )

        val unknownCatFilter = AnimalFilters(
            species = AnimalSpecies.CAT,
            sex = AnimalSex.UNKNOWN
        )
        assertEquals(2, unknownCatFilter.activeFilterCount())
        assertEquals(
            listOf("anm_unknown"),
            PawGuardViewModel.filterAnimals(sampleAnimals, unknownCatFilter).map { it.id }
        )

        val cleared = AnimalFilters()
        assertEquals(0, cleared.activeFilterCount())
        assertFalse(cleared.hasActiveFilters())
        assertEquals(3, PawGuardViewModel.filterAnimals(sampleAnimals, cleared).size)
    }

    @Test
    fun `AnimalsListScreen renders localized sex badges and toggles sex filter chips`() {
        var selectedSex by mutableStateOf<AnimalSex?>(null)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    val filters = AnimalFilters(sex = selectedSex)
                    AnimalsListScreen(
                        animals = PawGuardViewModel.filterAnimals(sampleAnimals, filters),
                        totalAnimalsCount = sampleAnimals.size,
                        filters = filters,
                        userRole = UserRole.VOLUNTEER,
                        isExporting = false,
                        onSearchChange = {},
                        onStatusFilterChange = {},
                        onSpeciesFilterChange = {},
                        onSexFilterChange = { selectedSex = it },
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
        composeTestRule.onNodeWithTag("sex_badge_male", useUnmergedTree = true)
            .assertIsDisplayed()
            .onChild()
            .assertTextContains("Male", substring = true)
        composeTestRule.onNodeWithTag("sex_badge_female", useUnmergedTree = true)
            .assertIsDisplayed()
            .onChild()
            .assertTextContains("Female", substring = true)
        composeTestRule.onNodeWithTag("animal_card_species_age_anm_male", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("Dog 2 y", substring = true)

        // Tap Female chip -> filters to Murchyk only
        composeTestRule.onNodeWithTag("sex_filter_female").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(AnimalSex.FEMALE, selectedSex)
        composeTestRule.onNodeWithTag("animal_card_anm_female").assertIsDisplayed()
        composeTestRule.onNodeWithTag("animal_card_anm_male").assertDoesNotExist()

        // Tap Female chip again -> toggles off back to All
        composeTestRule.onNodeWithTag("sex_filter_female").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertNull(selectedSex)
        composeTestRule.onNodeWithTag("animal_card_anm_male").assertIsDisplayed()
    }

    @Test
    fun `AnimalsListScreen renders Ukrainian sex badge labels`() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    AnimalsListScreen(
                        animals = listOf(sampleAnimals[0], sampleAnimals[1]),
                        totalAnimalsCount = 2,
                        filters = AnimalFilters(),
                        userRole = UserRole.VIEWER,
                        isExporting = false,
                        onSearchChange = {},
                        onStatusFilterChange = {},
                        onSpeciesFilterChange = {},
                        onSexFilterChange = {},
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
        composeTestRule.onNodeWithTag("sex_badge_male", useUnmergedTree = true)
            .assertIsDisplayed()
            .onChild()
            .assertTextContains(UkStrings.sexMale, substring = true)
        composeTestRule.onNodeWithTag("sex_badge_female", useUnmergedTree = true)
            .assertIsDisplayed()
            .onChild()
            .assertTextContains(UkStrings.sexFemale, substring = true)
        composeTestRule.onNodeWithTag("animal_card_species_age_anm_male", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("Собака 2 р", substring = true)
    }

    @Test
    fun `formatAnimalAgeCompact formats numeric and year ages with localized suffix while preserving months`() {
        assertEquals("5 y", formatAnimalAgeCompact("5", EnStrings.ageYearShort))
        assertEquals("5.5 y", formatAnimalAgeCompact("5.5", EnStrings.ageYearShort))
        assertEquals("5+ y", formatAnimalAgeCompact("5+", EnStrings.ageYearShort))
        assertEquals("5 р", formatAnimalAgeCompact("5", UkStrings.ageYearShort))
        assertEquals("5.5 р", formatAnimalAgeCompact("5.5", UkStrings.ageYearShort))
        assertEquals("5+ р", formatAnimalAgeCompact("5 +", UkStrings.ageYearShort))
        assertEquals("2 р", formatAnimalAgeCompact("2 years", UkStrings.ageYearShort))
        assertEquals("3 y", formatAnimalAgeCompact("3 роки", EnStrings.ageYearShort))
        assertEquals("6 months", formatAnimalAgeCompact("6 months", EnStrings.ageYearShort))
        assertEquals("8 міс", formatAnimalAgeCompact("8 міс", UkStrings.ageYearShort))
        assertEquals("", formatAnimalAgeCompact("   ", EnStrings.ageYearShort))
    }
}
