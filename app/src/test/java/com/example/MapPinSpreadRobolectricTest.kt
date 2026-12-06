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
    fun computeSpreadMapPins_appliesTightPartialOverlapAndPreservesAlreadySeparatedNearbyPins() {
        val animals = buildList {
            // Mix of exact same & slightly offset nearby coordinates (10 + 6 + 4)
            repeat(10) { i ->
                add(makeAnimal("a1_$i", "Area1-$i", 48.9052 + (i % 3) * 0.00002, 24.7165 + (i / 3) * 0.00002))
            }
            repeat(6) { i -> add(makeAnimal("a2_$i", "Area2-$i", 48.9009, 24.7508)) }
            repeat(4) { i -> add(makeAnimal("a3_$i", "Area3-$i", 48.8780, 24.7780)) }
            // Two nearby distinct pins that are naturally partially overlapping (~27dp apart at zoom 16)
            add(makeAnimal("near_a", "NearA", 48.9400, 24.6900))
            add(makeAnimal("near_b", "NearB", 48.9400, 24.69058))
        }

        val minSepPx = 60f // 20dp at xxhdpi (3x)
        val spread = computeSpreadMapPins(
            animals = animals,
            zoom = 16,
            tileSizePx = 768f,
            minSeparationPx = minSepPx
        )

        assertEquals(22, spread.size)

        // Nearby pins with different coordinates >= minSepPx apart stay untouched at exact GPS coordinates
        val nearA = spread.first { it.animal.id == "near_a" }
        val nearB = spread.first { it.animal.id == "near_b" }
        assertFalse(nearA.isSpread)
        assertFalse(nearB.isSpread)

        // Every pair of pins stays separated by at least minSepPx while staying tightly anchored
        for (i in spread.indices) {
            val drift = hypot(
                spread[i].displayWorldPxX - spread[i].anchorWorldPxX,
                spread[i].displayWorldPxY - spread[i].anchorWorldPxY
            )
            assertTrue("Pin ${spread[i].animal.id} drifted too far from true spot (drift=$drift)", drift < minSepPx * 3.2)

            for (j in i + 1 until spread.size) {
                val dist = hypot(
                    spread[i].displayWorldPxX - spread[j].displayWorldPxX,
                    spread[i].displayWorldPxY - spread[j].displayWorldPxY
                )
                assertTrue(
                    "Pins ${spread[i].animal.id} and ${spread[j].animal.id} overlapped too closely (dist=$dist)",
                    dist >= minSepPx * 0.95
                )
            }
        }
    }

    @Test
    fun rescueMapScreen_rendersCoLocatedPinsWithPartialOverlapAndClickablePreviewCycling() {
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

        // All 4 co-located pins are visible with tight Google Maps-style partial overlap (>= 19dp apart, < 45dp spread)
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
                assertTrue("Co-located pins $i and $j must keep clickable partial overlap (distDp=$distDp)", distDp >= 18.0)
            }
        }

        // Clicking a co-located pin opens the preview card with the < 1/4 > switcher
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
