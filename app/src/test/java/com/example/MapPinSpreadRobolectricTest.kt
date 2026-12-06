package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.model.AnimalRecord
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.UserRole
import com.example.ui.components.computeSpreadMapPins
import com.example.ui.screens.RescueMapScreen
import com.example.ui.theme.PawGuardTheme
import com.example.viewmodel.AnimalFilters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class MapPinSpreadRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun makeAnimal(id: String, name: String, lat: Double, lon: Double) = AnimalRecord(
        id = id,
        name = name,
        species = AnimalSpecies.DOG.name,
        status = AnimalStatus.ON_STREET.name,
        latitude = lat,
        longitude = lon,
        locationLabel = "Ivano-Frankivsk",
        createdByUid = "u1",
        createdByName = "Nick"
    )

    @Test
    fun computeSpreadMapPins_fansOutCoLocatedGroupsWithoutOverlapAndKeepsSoloPinExact() {
        val animals = buildList {
            repeat(10) { i -> add(makeAnimal("a1_$i", "Area1-$i", 48.9052, 24.7165)) }
            repeat(6) { i -> add(makeAnimal("a2_$i", "Area2-$i", 48.9009, 24.7508)) }
            repeat(4) { i -> add(makeAnimal("a3_$i", "Area3-$i", 48.8780, 24.7780)) }
            add(makeAnimal("solo", "SoloDog", 48.9400, 24.6900))
        }

        val spread = computeSpreadMapPins(
            animals = animals,
            zoom = 16,
            tileSizePx = 768f,
            collisionRadiusPx = 108f,
            minPinGapPx = 126f
        )

        assertEquals(21, spread.size)
        val solo = spread.first { it.animal.id == "solo" }
        assertFalse(solo.isSpread)
        assertEquals(1, solo.groupAnimals.size)

        val area1 = spread.filter { it.animal.id.startsWith("a1_") }
        assertEquals(10, area1.size)
        assertTrue(area1.all { it.isSpread && it.groupAnimals.size == 10 })

        // Every pair of pins across all 21 pets must stay separated in pixel space
        for (i in spread.indices) {
            for (j in i + 1 until spread.size) {
                val dist = hypot(
                    spread[i].displayWorldPxX - spread[j].displayWorldPxX,
                    spread[i].displayWorldPxY - spread[j].displayWorldPxY
                )
                assertTrue(
                    "Pins ${spread[i].animal.id} and ${spread[j].animal.id} overlapped (dist=$dist)",
                    dist >= 100.0
                )
            }
        }
    }

    @Test
    fun rescueMapScreen_rendersAllCoLocatedPinsSeparatelyAndAllowsCyclingInPreviewCard() {
        val sameSpotPets = listOf(
            makeAnimal("same_0", "Malyi", 48.9009, 24.7508),
            makeAnimal("same_1", "Bim", 48.9009, 24.7508),
            makeAnimal("same_2", "Rex", 48.9009, 24.7508),
            makeAnimal("same_3", "Lada", 48.9009, 24.7508)
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    RescueMapScreen(
                        animals = sameSpotPets,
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

        // All 4 co-located pins must be visible at distinct screen positions (never stacked on 1 point)
        val centers = sameSpotPets.map { pet ->
            val bounds = composeTestRule
                .onNodeWithTag("map_pin_${pet.id}", useUnmergedTree = true)
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
            ((bounds.left.value + bounds.right.value) / 2f) to ((bounds.top.value + bounds.bottom.value) / 2f)
        }
        for (i in centers.indices) {
            for (j in i + 1 until centers.size) {
                val distDp = hypot(
                    (centers[i].first - centers[j].first).toDouble(),
                    (centers[i].second - centers[j].second).toDouble()
                )
                assertTrue("Co-located pins $i and $j must not stack (distDp=$distDp)", distDp >= 30.0)
            }
        }

        // Tapping one co-located pin opens the preview card with a 1/4 spot switcher
        composeTestRule.onNodeWithTag("map_pin_same_0", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("map_preview_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("map_spot_switcher").assertIsDisplayed()
        composeTestRule.onNodeWithTag("map_spot_counter").assertTextContains("1/4")

        composeTestRule.onNodeWithTag("map_spot_next_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("map_spot_counter").assertTextContains("2/4")
    }
}
