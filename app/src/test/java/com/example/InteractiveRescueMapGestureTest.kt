package com.example

import android.location.Location
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import com.example.data.PreciseLocationHelper
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.ui.components.InteractiveRescueMap
import com.example.ui.components.MAX_MAP_ZOOM
import com.example.ui.components.MIN_MAP_ZOOM
import com.example.ui.components.applyPinchGestureStep
import com.example.ui.components.finalizePinchGesture
import com.example.ui.components.latLonToWorld
import com.example.ui.components.worldToLatLon
import com.example.ui.theme.PawGuardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class InteractiveRescueMapGestureTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `pinch gesture accumulates small per-frame deltas and preserves focal point across zoom step`() {
        val viewportW = 1000f
        val viewportH = 1600f
        val tileSizePx = 512f
        val centroid = Offset(750f, 600f)

        var lat = 50.4501
        var lon = 30.5234
        var zoom = 13
        var scale = 1f
        var translation = Offset.Zero

        val (startCenterX, startCenterY) = latLonToWorld(lat, lon, zoom)
        val (focalLatBefore, focalLonBefore) = worldToLatLon(
            startCenterX + (centroid.x - viewportW / 2f) / tileSizePx,
            startCenterY + (centroid.y - viewportH / 2f) / tileSizePx,
            zoom
        )

        // Simulate 20 realistic touchscreen frames of ~1.04x each (cumulative ~2.19x -> crosses 2.0x)
        repeat(20) {
            val step = applyPinchGestureStep(
                lat = lat,
                lon = lon,
                zoom = zoom,
                currentScale = scale,
                currentTranslation = translation,
                zoomChange = 1.04f,
                panChange = Offset.Zero,
                centroid = centroid,
                viewportWidthPx = viewportW,
                viewportHeightPx = viewportH,
                tileSizePx = tileSizePx
            )
            lat = step.lat
            lon = step.lon
            zoom = step.zoom
            scale = step.scale
            translation = step.translation
        }

        assertEquals("Cumulative ~2.19x pinch should increment zoom by 1", 14, zoom)

        // Verify the geographic point at centroid remained pixel-locked at centroid
        val unscaledAtCentroidX = (centroid.x - translation.x) / scale
        val unscaledAtCentroidY = (centroid.y - translation.y) / scale
        val (afterCenterX, afterCenterY) = latLonToWorld(lat, lon, zoom)
        val (focalLatAfter, focalLonAfter) = worldToLatLon(
            afterCenterX + (unscaledAtCentroidX - viewportW / 2f) / tileSizePx,
            afterCenterY + (unscaledAtCentroidY - viewportH / 2f) / tileSizePx,
            zoom
        )

        assertEquals(focalLatBefore, focalLatAfter, 0.0005)
        assertEquals(focalLonBefore, focalLonAfter, 0.0005)
    }

    @Test
    fun `pinch out accumulates small per-frame deltas and steps zoom down cleanly`() {
        val viewportW = 1000f
        val viewportH = 1600f
        val tileSizePx = 512f
        val centroid = Offset(500f, 800f)

        var lat = 50.4501
        var lon = 30.5234
        var zoom = 14
        var scale = 1f
        var translation = Offset.Zero

        // 20 frames of 0.96x -> ~0.44x -> steps down 1 zoom level
        repeat(20) {
            val step = applyPinchGestureStep(
                lat = lat,
                lon = lon,
                zoom = zoom,
                currentScale = scale,
                currentTranslation = translation,
                zoomChange = 0.96f,
                panChange = Offset.Zero,
                centroid = centroid,
                viewportWidthPx = viewportW,
                viewportHeightPx = viewportH,
                tileSizePx = tileSizePx
            )
            lat = step.lat
            lon = step.lon
            zoom = step.zoom
            scale = step.scale
            translation = step.translation
        }

        assertEquals(13, zoom)
    }

    @Test
    fun `finalizePinchGesture commits moderate release zoom and clamps bounds`() {
        val zoomIn = finalizePinchGesture(
            lat = 50.4501,
            lon = 30.5234,
            zoom = 13,
            scale = 1.35f,
            translation = Offset.Zero,
            viewportWidthPx = 1000f,
            viewportHeightPx = 1600f,
            tileSizePx = 512f
        )
        assertEquals(14, zoomIn.zoom)

        val zoomOut = finalizePinchGesture(
            lat = 50.4501,
            lon = 30.5234,
            zoom = 13,
            scale = 0.72f,
            translation = Offset.Zero,
            viewportWidthPx = 1000f,
            viewportHeightPx = 1600f,
            tileSizePx = 512f
        )
        assertEquals(12, zoomOut.zoom)

        val clampedMax = finalizePinchGesture(
            lat = 50.4501,
            lon = 30.5234,
            zoom = MAX_MAP_ZOOM,
            scale = 1.5f,
            translation = Offset.Zero,
            viewportWidthPx = 1000f,
            viewportHeightPx = 1600f,
            tileSizePx = 512f
        )
        assertEquals(MAX_MAP_ZOOM, clampedMax.zoom)

        val clampedMin = finalizePinchGesture(
            lat = 50.4501,
            lon = 30.5234,
            zoom = MIN_MAP_ZOOM,
            scale = 0.6f,
            translation = Offset.Zero,
            viewportWidthPx = 1000f,
            viewportHeightPx = 1600f,
            tileSizePx = 512f
        )
        assertEquals(MIN_MAP_ZOOM, clampedMin.zoom)
    }

    @Test
    fun `zooming out then dragging map does not snap zoom or center back even when parent holds stale fitZoom`() {
        var parentLat by mutableDoubleStateOf(50.4501)
        var parentLon by mutableDoubleStateOf(30.5234)
        val staleFitZoom by mutableStateOf<Int?>(15)
        val cameraNonce by mutableIntStateOf(1)
        val zoomEvents = mutableListOf<Int>()

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    InteractiveRescueMap(
                        animals = emptyList(),
                        selectedAnimalId = null,
                        centerLat = parentLat,
                        centerLon = parentLon,
                        fitZoom = staleFitZoom,
                        cameraRequestNonce = cameraNonce,
                        onMapCenterChange = { lat, lon ->
                            parentLat = lat
                            parentLon = lon
                        },
                        onZoomChange = { z -> zoomEvents.add(z) },
                        modifier = Modifier.size(360.dp, 520.dp)
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // 1. User zooms out twice: 15 -> 14 -> 13
        composeTestRule.onNodeWithTag("map_zoom_out").performClick()
        composeTestRule.onNodeWithTag("map_zoom_out").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(14, 13), zoomEvents)

        // 2. User drags the map to a new location
        composeTestRule.onNodeWithTag("rescue_map_canvas").performTouchInput {
            swipeLeft(startX = width * 0.75f, endX = width * 0.25f)
        }
        composeTestRule.waitForIdle()

        // Center must have moved east (longitude increased) and NOT snapped back to 30.5234
        assertTrue(
            "Expected map longitude to move east after swipeLeft, got $parentLon",
            parentLon > 30.54
        )

        // 3. Clicking zoom_in now must step from 13 -> 14 (proving zoom never snapped back to stale fitZoom=15)
        composeTestRule.onNodeWithTag("map_zoom_in").performClick()
        composeTestRule.waitForIdle()
        assertEquals(14, zoomEvents.last())
    }

    @Test
    fun `two-finger pinch gesture on rescue map zooms in and out`() {
        var parentLat by mutableDoubleStateOf(50.4501)
        var parentLon by mutableDoubleStateOf(30.5234)
        val zoomEvents = mutableListOf<Int>()

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    InteractiveRescueMap(
                        animals = emptyList(),
                        selectedAnimalId = null,
                        centerLat = parentLat,
                        centerLon = parentLon,
                        initialZoom = 13,
                        onMapCenterChange = { lat, lon ->
                            parentLat = lat
                            parentLon = lon
                        },
                        onZoomChange = { z -> zoomEvents.add(z) },
                        modifier = Modifier.size(360.dp, 520.dp)
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // Two-finger spread (pinch out -> zoom in)
        composeTestRule.onNodeWithTag("rescue_map_canvas").performTouchInput {
            val cy = height / 2f
            pinch(
                start0 = Offset(width * 0.42f, cy),
                end0 = Offset(width * 0.12f, cy),
                start1 = Offset(width * 0.58f, cy),
                end1 = Offset(width * 0.88f, cy),
                durationMillis = 300L
            )
        }
        composeTestRule.waitForIdle()
        assertTrue(
            "Expected two-finger spread to zoom in above 13, got $zoomEvents",
            zoomEvents.isNotEmpty() && zoomEvents.last() > 13
        )

        val zoomedInLevel = zoomEvents.last()

        // Two-finger pinch together (pinch in -> zoom out)
        composeTestRule.onNodeWithTag("rescue_map_canvas").performTouchInput {
            val cy = height / 2f
            pinch(
                start0 = Offset(width * 0.12f, cy),
                end0 = Offset(width * 0.44f, cy),
                start1 = Offset(width * 0.88f, cy),
                end1 = Offset(width * 0.56f, cy),
                durationMillis = 300L
            )
        }
        composeTestRule.waitForIdle()
        assertNotEquals(zoomedInLevel, zoomEvents.last())
        assertTrue(
            "Expected two-finger pinch-in to zoom out below $zoomedInLevel, got $zoomEvents",
            zoomEvents.last() < zoomedInLevel
        )
    }

    @Test
    fun `PreciseLocationHelper selects higher accuracy GPS location over coarse fix`() {
        val coarseFix = Location("network").apply {
            latitude = 50.4500
            longitude = 30.5200
            accuracy = 850f
        }
        val fineFix = Location("gps").apply {
            latitude = 50.4512
            longitude = 30.5239
            accuracy = 8.5f
        }

        val best1 = PreciseLocationHelper.selectBetterLocation(coarseFix, fineFix)
        assertEquals(fineFix, best1)

        val best2 = PreciseLocationHelper.selectBetterLocation(fineFix, coarseFix)
        assertEquals(fineFix, best2)
    }
}
