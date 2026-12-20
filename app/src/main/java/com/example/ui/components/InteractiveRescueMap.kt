package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.model.AnimalRecord
import com.example.model.AnimalSpecies
import com.example.ui.theme.StatusStreetRed
import com.example.ui.theme.Terracotta
import okhttp3.OkHttpClient
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.tan

private const val TILE_SIZE_DP = 256
internal const val MIN_MAP_ZOOM = 4
internal const val MAX_MAP_ZOOM = 17
private const val PINCH_RELEASE_ZOOM_IN_THRESHOLD = 1.25f
private const val PINCH_RELEASE_ZOOM_OUT_THRESHOLD = 0.80f
private const val EMITTED_CENTER_MATCH_EPSILON = 1e-6

internal fun latLonToWorld(lat: Double, lon: Double, zoom: Int): Pair<Double, Double> {
    val clampedLat = lat.coerceIn(-85.0511, 85.0511)
    val n = 2.0.pow(zoom.toDouble())
    val x = (lon + 180.0) / 360.0 * n
    val latRad = Math.toRadians(clampedLat)
    val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
    return x to y
}

internal fun worldToLatLon(x: Double, y: Double, zoom: Int): Pair<Double, Double> {
    val n = 2.0.pow(zoom.toDouble())
    val lon = (x / n) * 360.0 - 180.0
    val latRad = atan(sinh(PI * (1.0 - 2.0 * y / n)))
    val lat = Math.toDegrees(latRad).coerceIn(-85.0, 85.0)
    return lat to lon.coerceIn(-180.0, 180.0)
}

internal data class PinchStepResult(
    val lat: Double,
    val lon: Double,
    val zoom: Int,
    val scale: Float,
    val translation: Offset,
    val centerChanged: Boolean
)

internal data class PinchFinalizeResult(
    val lat: Double,
    val lon: Double,
    val zoom: Int
)

/**
 * Applies a single multi-touch pinch/pan frame using an exact affine transform
 * `P_screen = P_unscaled * scale + translation` (with `TransformOrigin(0f, 0f)`).
 * Whenever `scale` crosses 2.0x or 0.5x, commits a discrete tile zoom step while
 * keeping the geographic point under the user's fingers pixel-locked.
 */
internal fun applyPinchGestureStep(
    lat: Double,
    lon: Double,
    zoom: Int,
    currentScale: Float,
    currentTranslation: Offset,
    zoomChange: Float,
    panChange: Offset,
    centroid: Offset,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    tileSizePx: Float
): PinchStepResult {
    val safeZoomChange = if (zoomChange.isFinite() && zoomChange > 0f) zoomChange else 1f
    val rawNextScale = currentScale * safeZoomChange
    val clampedScale = when {
        zoom >= MAX_MAP_ZOOM && rawNextScale > 1f -> 1f
        zoom <= MIN_MAP_ZOOM && rawNextScale < 1f -> 1f
        else -> rawNextScale
    }
    val appliedZoomChange = if (currentScale > 0f) clampedScale / currentScale else 1f

    var nextLat = lat
    var nextLon = lon
    var nextZoom = zoom
    var nextScale = clampedScale
    var nextTx = (currentTranslation.x - centroid.x) * appliedZoomChange + centroid.x + panChange.x
    var nextTy = (currentTranslation.y - centroid.y) * appliedZoomChange + centroid.y + panChange.y
    var centerChanged = false

    val halfW = viewportWidthPx / 2f
    val halfH = viewportHeightPx / 2f

    while (nextScale >= 2.0f && nextZoom < MAX_MAP_ZOOM) {
        val deltaUnscaledX = (halfW - nextTx) / nextScale - halfW
        val deltaUnscaledY = (halfH - nextTy) / nextScale - halfH
        val (curX, curY) = latLonToWorld(nextLat, nextLon, nextZoom)
        val (stepLat, stepLon) = worldToLatLon(
            curX + deltaUnscaledX / tileSizePx,
            curY + deltaUnscaledY / tileSizePx,
            nextZoom
        )
        nextLat = stepLat
        nextLon = stepLon
        centerChanged = true
        nextZoom++
        nextScale /= 2.0f
        nextTx = halfW * (1f - nextScale)
        nextTy = halfH * (1f - nextScale)
    }

    while (nextScale <= 0.5f && nextZoom > MIN_MAP_ZOOM) {
        val deltaUnscaledX = (halfW - nextTx) / nextScale - halfW
        val deltaUnscaledY = (halfH - nextTy) / nextScale - halfH
        val (curX, curY) = latLonToWorld(nextLat, nextLon, nextZoom)
        val (stepLat, stepLon) = worldToLatLon(
            curX + deltaUnscaledX / tileSizePx,
            curY + deltaUnscaledY / tileSizePx,
            nextZoom
        )
        nextLat = stepLat
        nextLon = stepLon
        centerChanged = true
        nextZoom--
        nextScale *= 2.0f
        nextTx = halfW * (1f - nextScale)
        nextTy = halfH * (1f - nextScale)
    }

    // Re-enforce zoom boundary if stepping reached an extreme
    if (nextZoom >= MAX_MAP_ZOOM && nextScale > 1f) {
        val deltaUnscaledX = (halfW - nextTx) / nextScale - halfW
        val deltaUnscaledY = (halfH - nextTy) / nextScale - halfH
        val (curX, curY) = latLonToWorld(nextLat, nextLon, nextZoom)
        val (stepLat, stepLon) = worldToLatLon(
            curX + deltaUnscaledX / tileSizePx,
            curY + deltaUnscaledY / tileSizePx,
            nextZoom
        )
        nextLat = stepLat
        nextLon = stepLon
        centerChanged = true
        nextScale = 1f
        nextTx = 0f
        nextTy = 0f
    } else if (nextZoom <= MIN_MAP_ZOOM && nextScale < 1f) {
        val deltaUnscaledX = (halfW - nextTx) / nextScale - halfW
        val deltaUnscaledY = (halfH - nextTy) / nextScale - halfH
        val (curX, curY) = latLonToWorld(nextLat, nextLon, nextZoom)
        val (stepLat, stepLon) = worldToLatLon(
            curX + deltaUnscaledX / tileSizePx,
            curY + deltaUnscaledY / tileSizePx,
            nextZoom
        )
        nextLat = stepLat
        nextLon = stepLon
        centerChanged = true
        nextScale = 1f
        nextTx = 0f
        nextTy = 0f
    }

    return PinchStepResult(
        lat = nextLat,
        lon = nextLon,
        zoom = nextZoom,
        scale = nextScale,
        translation = Offset(nextTx, nextTy),
        centerChanged = centerChanged
    )
}

/**
 * Commits any residual visual pinch transform into the discrete map center and zoom when
 * the user lifts their fingers.
 */
internal fun finalizePinchGesture(
    lat: Double,
    lon: Double,
    zoom: Int,
    scale: Float,
    translation: Offset,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    tileSizePx: Float
): PinchFinalizeResult {
    val safeScale = if (scale.isFinite() && scale > 0.05f) scale else 1f
    val halfW = viewportWidthPx / 2f
    val halfH = viewportHeightPx / 2f
    val deltaUnscaledX = (halfW - translation.x) / safeScale - halfW
    val deltaUnscaledY = (halfH - translation.y) / safeScale - halfH
    val (curX, curY) = latLonToWorld(lat, lon, zoom)
    val (finalLat, finalLon) = worldToLatLon(
        curX + deltaUnscaledX / tileSizePx,
        curY + deltaUnscaledY / tileSizePx,
        zoom
    )
    val finalZoom = when {
        safeScale >= PINCH_RELEASE_ZOOM_IN_THRESHOLD && zoom < MAX_MAP_ZOOM -> zoom + 1
        safeScale <= PINCH_RELEASE_ZOOM_OUT_THRESHOLD && zoom > MIN_MAP_ZOOM -> zoom - 1
        else -> zoom
    }
    return PinchFinalizeResult(
        lat = finalLat,
        lon = finalLon,
        zoom = finalZoom
    )
}

internal data class SpreadMapPin(
    val animal: AnimalRecord,
    val displayWorldPxX: Double,
    val displayWorldPxY: Double,
    val anchorWorldPxX: Double,
    val anchorWorldPxY: Double,
    val isSpread: Boolean,
    val stackOrder: Int,
    val groupAnimals: List<AnimalRecord>
)

/**
 * Google Maps–style tight partial-overlap pin layout:
 * - Pins already >= `minSeparationPx` apart remain at their exact real GPS coordinates.
 * - Co-located or nearly-identical pins nudge outward by the minimum tight distance (~20dp for
 *   32dp circles) so every pin keeps a clickable exposed face with crisp partial overlap and stays
 *   visually anchored right at its real street/building (no wide spider-web rings).
 */
internal fun computeSpreadMapPins(
    animals: List<AnimalRecord>,
    zoom: Int,
    tileSizePx: Float,
    minSeparationPx: Float,
    spotGroupRadiusPx: Float = minSeparationPx * 1.5f
): List<SpreadMapPin> {
    if (animals.isEmpty()) return emptyList()

    data class ProjectedItem(val animal: AnimalRecord, val origX: Double, val origY: Double)
    data class PlacedItem(
        val animal: AnimalRecord,
        val origX: Double,
        val origY: Double,
        val x: Double,
        val y: Double,
        val isSpread: Boolean
    )

    val projected = animals.map { animal ->
        val (wx, wy) = latLonToWorld(animal.safeLatitude(), animal.safeLongitude(), zoom)
        ProjectedItem(animal, wx * tileSizePx, wy * tileSizePx)
    }.sortedWith(
        Comparator { a, b ->
            if (abs(a.origY - b.origY) > 0.5) a.origY.compareTo(b.origY)
            else if (abs(a.origX - b.origX) > 0.5) a.origX.compareTo(b.origX)
            else a.animal.id.compareTo(b.animal.id)
        }
    )

    val placed = ArrayList<PlacedItem>(animals.size)
    val minSepSq = minSeparationPx.toDouble() * minSeparationPx.toDouble()

    fun findNearestBlocker(cx: Double, cy: Double): PlacedItem? {
        var best: PlacedItem? = null
        var bestDistSq = minSepSq
        for (p in placed) {
            val dx = cx - p.x
            val dy = cy - p.y
            val dSq = dx * dx + dy * dy
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                best = p
            }
        }
        return best
    }

    for (item in projected) {
        val blocker = findNearestBlocker(item.origX, item.origY)
        if (blocker == null) {
            placed.add(PlacedItem(item.animal, item.origX, item.origY, item.origX, item.origY, false))
            continue
        }

        val rawDx = item.origX - blocker.x
        val rawDy = item.origY - blocker.y
        val baseAngle = if (hypot(rawDx, rawDy) > 1.0) atan2(rawDy, rawDx) else PI * 0.22

        var chosenX = item.origX
        var chosenY = item.origY
        var found = false

        var ring = 1
        while (ring <= 8 && !found) {
            val radius = if (ring == 1) {
                minSeparationPx * 1.02
            } else {
                minSeparationPx * (1.02 + (ring - 1) * 0.85)
            }
            val steps = 8 + (ring - 1) * 6

            for (s in 0 until steps) {
                val signedStep = when {
                    s == 0 -> 0
                    s % 2 == 1 -> (s + 1) / 2
                    else -> -(s / 2)
                }
                val angle = baseAngle + (signedStep * 2.0 * PI) / steps
                val cx = item.origX + cos(angle) * radius
                val cy = item.origY + sin(angle) * radius
                if (findNearestBlocker(cx, cy) == null) {
                    chosenX = cx
                    chosenY = cy
                    found = true
                    break
                }
            }
            ring++
        }

        placed.add(PlacedItem(item.animal, item.origX, item.origY, chosenX, chosenY, true))
    }

    // Connect tightly co-located pets within spotGroupRadiusPx for the preview card's < 1/N > switcher
    val visited = BooleanArray(placed.size)
    val groupByIndex = arrayOfNulls<List<AnimalRecord>>(placed.size)

    for (i in placed.indices) {
        if (visited[i]) continue
        val queue = ArrayDeque<Int>()
        queue.add(i)
        visited[i] = true
        val component = mutableListOf<Int>()

        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            component.add(curr)
            for (j in placed.indices) {
                if (visited[j]) continue
                val dist = hypot(placed[curr].origX - placed[j].origX, placed[curr].origY - placed[j].origY)
                if (dist <= spotGroupRadiusPx) {
                    visited[j] = true
                    queue.add(j)
                }
            }
        }

        val groupAnimals = component.map { placed[it].animal }.sortedBy { it.id }
        for (idx in component) {
            groupByIndex[idx] = groupAnimals
        }
    }

    // Order north-to-south by display Y so south pins overlap naturally in front of north pins
    val orderedIndices = placed.indices.sortedWith(
        Comparator { a, b ->
            if (abs(placed[a].y - placed[b].y) > 0.5) placed[a].y.compareTo(placed[b].y)
            else placed[a].x.compareTo(placed[b].x)
        }
    )

    return orderedIndices.mapIndexed { order, idx ->
        val p = placed[idx]
        SpreadMapPin(
            animal = p.animal,
            displayWorldPxX = p.x,
            displayWorldPxY = p.y,
            anchorWorldPxX = p.origX,
            anchorWorldPxY = p.origY,
            isSpread = p.isSpread,
            stackOrder = order,
            groupAnimals = groupByIndex[idx].orEmpty()
        )
    }
}

private object OsmTileImageLoader {
    @Volatile
    private var instance: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            instance ?: run {
                val appContext = context.applicationContext
                val okHttp = OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        val req = chain.request().newBuilder()
                            .header("User-Agent", "PawGuardRescueAndroid/1.0 (https://pawguard.rescue)")
                            .build()
                        chain.proceed(req)
                    }
                    .build()
                ImageLoader.Builder(appContext)
                    .okHttpClient(okHttp)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build()
                    .also { instance = it }
            }
        }
    }
}

@Composable
fun rememberOsmImageLoader(): ImageLoader {
    val context = LocalContext.current
    return remember(context.applicationContext) {
        OsmTileImageLoader.get(context)
    }
}

@Composable
fun InteractiveRescueMap(
    animals: List<AnimalRecord>,
    selectedAnimalId: String?,
    centerLat: Double,
    centerLon: Double,
    initialZoom: Int = 13,
    fitZoom: Int? = null,
    cameraRequestNonce: Int = 0,
    pickerMode: Boolean = false,
    pickedLat: Double? = null,
    pickedLon: Double? = null,
    movingAnimalId: String? = null,
    movingPinLat: Double? = null,
    movingPinLon: Double? = null,
    onMovingPinDrag: ((Double, Double) -> Unit)? = null,
    onAnimalPinClick: (AnimalRecord) -> Unit = {},
    onAnimalPinClickWithSiblings: ((AnimalRecord, List<AnimalRecord>) -> Unit)? = null,
    onMapTap: (Double, Double) -> Unit = { _, _ -> },
    onRequestMyLocation: (() -> Unit)? = null,
    onMapCenterChange: (Double, Double) -> Unit = { _, _ -> },
    onZoomChange: ((Int) -> Unit)? = null,
    enablePanGestures: Boolean = true,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val imageLoader = rememberOsmImageLoader()

    fun safeMapLatitude(value: Double): Double =
        value.takeUnless { !it.isFinite() }?.coerceIn(-85.0, 85.0) ?: 50.4501
    fun safeMapLongitude(value: Double): Double =
        value.takeUnless { !it.isFinite() }?.coerceIn(-180.0, 180.0) ?: 30.5234

    var mapLat by rememberSaveable { mutableDoubleStateOf(safeMapLatitude(centerLat)) }
    var mapLon by rememberSaveable { mutableDoubleStateOf(safeMapLongitude(centerLon)) }
    var zoom by rememberSaveable { mutableIntStateOf(initialZoom.coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)) }
    var visualScale by remember { mutableFloatStateOf(1f) }
    var visualTranslation by remember { mutableStateOf(Offset.Zero) }
    val currentOnMapCenterChange by rememberUpdatedState(onMapCenterChange)
    val currentOnZoomChange by rememberUpdatedState(onZoomChange)
    val currentOnMapTap by rememberUpdatedState(onMapTap)

    val gestureSyncState = remember {
        object {
            var isGestureActive = false
            var hasInitializedCamera = false
            var lastAppliedCameraNonce = cameraRequestNonce
            val recentEmittedCenters = ArrayDeque<Pair<Double, Double>>(64)
        }
    }

    fun recordEmittedCenter(lat: Double, lon: Double) {
        if (gestureSyncState.recentEmittedCenters.size >= 64) {
            gestureSyncState.recentEmittedCenters.removeFirst()
        }
        gestureSyncState.recentEmittedCenters.addLast(lat to lon)
    }

    fun isSelfEmittedCenter(lat: Double, lon: Double): Boolean {
        return gestureSyncState.recentEmittedCenters.any { (eLat, eLon) ->
            abs(eLat - lat) <= EMITTED_CENTER_MATCH_EPSILON &&
                abs(eLon - lon) <= EMITTED_CENTER_MATCH_EPSILON
        }
    }

    LaunchedEffect(centerLat, centerLon, fitZoom, cameraRequestNonce) {
        val safeLat = safeMapLatitude(centerLat)
        val safeLon = safeMapLongitude(centerLon)
        val isProgrammaticCameraMove =
            !gestureSyncState.hasInitializedCamera ||
                gestureSyncState.lastAppliedCameraNonce != cameraRequestNonce

        if (isProgrammaticCameraMove) {
            gestureSyncState.hasInitializedCamera = true
            gestureSyncState.lastAppliedCameraNonce = cameraRequestNonce
            gestureSyncState.recentEmittedCenters.clear()
            visualScale = 1f
            visualTranslation = Offset.Zero
            mapLat = safeLat
            mapLon = safeLon
            if (fitZoom != null) {
                zoom = fitZoom.coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
            }
        } else if (!gestureSyncState.isGestureActive && !isSelfEmittedCenter(safeLat, safeLon)) {
            // External callers (e.g. picker mode / detail mini-map) may update centerLat/centerLon
            // without incrementing cameraRequestNonce. Never reset user zoom on center-only syncs.
            mapLat = safeLat
            mapLon = safeLon
        }
    }

    val gridDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) }

    BoxWithConstraints(
        modifier = modifier
            .clipToBounds()
            .background(Color(0xFFE7EDE5))
            .testTag("rescue_map_canvas")
    ) {
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val tileSizeIntPx = with(density) { TILE_SIZE_DP.dp.roundToPx() }.coerceAtLeast(1)
        val tileSizePx = tileSizeIntPx.toFloat()
        val (centerWorldX, centerWorldY) = latLonToWorld(mapLat, mapLon, zoom)

        // Subtle cartographic grid fallback (visible immediately while tiles load or offline)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val gridStep = 64.dp.toPx()
            var x = 0f
            while (x < size.width) {
                drawLine(
                    color = Color(0xFFCAD8C8),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f,
                    pathEffect = gridDashEffect
                )
                x += gridStep
            }
            var y = 0f
            while (y < size.height) {
                drawLine(
                    color = Color(0xFFCAD8C8),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f,
                    pathEffect = gridDashEffect
                )
                y += gridStep
            }
        }

        // OpenStreetMap tile layer (prefetch an extra border tile ring when pinching out)
        val extraTileRing = if (visualScale < 0.98f) 2 else 1
        val tilesHalfX = ceil(widthPx / (2f * tileSizePx)).toInt() + extraTileRing
        val tilesHalfY = ceil(heightPx / (2f * tileSizePx)).toInt() + extraTileRing
        val baseTileX = floor(centerWorldX).toInt()
        val baseTileY = floor(centerWorldY).toInt()
        val maxTileIndex = (1 shl zoom)

        val gestureModifier = if (enablePanGestures || pickerMode) {
            Modifier.pointerInput(enablePanGestures, widthPx, heightPx, tileSizePx) {
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    var pastTouchSlop = false
                    var totalPan = Offset.Zero
                    var totalZoom = 1f
                    val touchSlop = viewConfiguration.touchSlop
                    var activeScale = 1f
                    var activeTranslation = Offset.Zero
                    var hadPinch = false
                    var gestureCanceled = firstDown.isConsumed
                    var lastTapPosition = firstDown.position
                    var maxPointerCount = 1

                    try {
                        do {
                            val event = awaitPointerEvent()
                            val canceled = event.changes.any { it.isConsumed }
                            if (canceled) {
                                gestureCanceled = true
                                break
                            }
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount > maxPointerCount) {
                                maxPointerCount = pressedCount
                            }
                            if (pressedCount == 1) {
                                event.changes.firstOrNull { it.pressed }?.let {
                                    lastTapPosition = it.position
                                }
                            }

                            if (enablePanGestures) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)

                                if (!pastTouchSlop) {
                                    totalZoom *= zoomChange
                                    totalPan += panChange
                                    val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                    val zoomMotion = abs(1f - totalZoom) * centroidSize
                                    val panMotion = totalPan.getDistance()
                                    if (pressedCount >= 2 || zoomMotion > touchSlop || panMotion > touchSlop) {
                                        pastTouchSlop = true
                                        gestureSyncState.isGestureActive = true
                                    }
                                }

                                if (pastTouchSlop) {
                                    if (pressedCount >= 2 || hadPinch) {
                                        hadPinch = true
                                        val currentZoom = zoom
                                        val pivot = if (centroid != Offset.Unspecified) {
                                            centroid
                                        } else {
                                            Offset(widthPx / 2f, heightPx / 2f)
                                        }
                                        val stepResult = applyPinchGestureStep(
                                            lat = mapLat,
                                            lon = mapLon,
                                            zoom = currentZoom,
                                            currentScale = activeScale,
                                            currentTranslation = activeTranslation,
                                            zoomChange = zoomChange,
                                            panChange = panChange,
                                            centroid = pivot,
                                            viewportWidthPx = widthPx,
                                            viewportHeightPx = heightPx,
                                            tileSizePx = tileSizePx
                                        )
                                        activeScale = stepResult.scale
                                        activeTranslation = stepResult.translation
                                        visualScale = activeScale
                                        visualTranslation = activeTranslation
                                        if (stepResult.centerChanged) {
                                            mapLat = stepResult.lat
                                            mapLon = stepResult.lon
                                            recordEmittedCenter(stepResult.lat, stepResult.lon)
                                            currentOnMapCenterChange(stepResult.lat, stepResult.lon)
                                        }
                                        if (stepResult.zoom != currentZoom) {
                                            zoom = stepResult.zoom
                                            currentOnZoomChange?.invoke(stepResult.zoom)
                                        }
                                    } else if (panChange != Offset.Zero) {
                                        val currentZoom = zoom
                                        val (curX, curY) = latLonToWorld(mapLat, mapLon, currentZoom)
                                        val newWorldX = curX - (panChange.x / tileSizePx)
                                        val newWorldY = curY - (panChange.y / tileSizePx)
                                        val (newLat, newLon) = worldToLatLon(newWorldX, newWorldY, currentZoom)
                                        mapLat = newLat
                                        mapLon = newLon
                                        recordEmittedCenter(newLat, newLon)
                                        currentOnMapCenterChange(newLat, newLon)
                                    }

                                    event.changes.forEach { change ->
                                        if (change.positionChanged()) {
                                            change.consume()
                                        }
                                    }
                                }
                            } else {
                                totalPan += event.calculatePan()
                                if (totalPan.getDistance() > touchSlop) {
                                    pastTouchSlop = true
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (!gestureCanceled && !pastTouchSlop && !hadPinch && maxPointerCount == 1) {
                            val currentZoom = zoom
                            val (curX, curY) = latLonToWorld(mapLat, mapLon, currentZoom)
                            val tappedWorldX = curX + (lastTapPosition.x - widthPx / 2f) / tileSizePx
                            val tappedWorldY = curY + (lastTapPosition.y - heightPx / 2f) / tileSizePx
                            val (lat, lon) = worldToLatLon(tappedWorldX, tappedWorldY, currentZoom)
                            currentOnMapTap(lat, lon)
                        }
                    } finally {
                        if (hadPinch && (activeScale != 1f || activeTranslation != Offset.Zero)) {
                            val currentZoom = zoom
                            val finalized = finalizePinchGesture(
                                lat = mapLat,
                                lon = mapLon,
                                zoom = currentZoom,
                                scale = activeScale,
                                translation = activeTranslation,
                                viewportWidthPx = widthPx,
                                viewportHeightPx = heightPx,
                                tileSizePx = tileSizePx
                            )
                            visualScale = 1f
                            visualTranslation = Offset.Zero
                            mapLat = finalized.lat
                            mapLon = finalized.lon
                            recordEmittedCenter(finalized.lat, finalized.lon)
                            currentOnMapCenterChange(finalized.lat, finalized.lon)
                            if (finalized.zoom != currentZoom) {
                                zoom = finalized.zoom
                                currentOnZoomChange?.invoke(finalized.zoom)
                            }
                        } else {
                            visualScale = 1f
                            visualTranslation = Offset.Zero
                        }
                        gestureSyncState.isGestureActive = false
                    }
                }
            }
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(gestureModifier)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = visualScale
                        scaleY = visualScale
                        translationX = visualTranslation.x
                        translationY = visualTranslation.y
                    }
            ) {
            for (dy in -tilesHalfY..tilesHalfY) {
                val ty = baseTileY + dy
                if (ty < 0 || ty >= maxTileIndex) continue
                for (dx in -tilesHalfX..tilesHalfX) {
                    val rawTx = baseTileX + dx
                    val wrappedTx = ((rawTx % maxTileIndex) + maxTileIndex) % maxTileIndex
                    val offsetX = ((rawTx - centerWorldX) * tileSizePx + widthPx / 2f).roundToInt()
                    val offsetY = ((ty - centerWorldY) * tileSizePx + heightPx / 2f).roundToInt()
                    val tileUrl = "https://tile.openstreetmap.org/$zoom/$wrappedTx/$ty.png"

                    key(zoom, wrappedTx, ty) {
                        val tileRequest = remember(context, tileUrl) {
                            ImageRequest.Builder(context)
                                .data(tileUrl)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = tileRequest,
                            imageLoader = imageLoader,
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .layout { measurable, _ ->
                                    // Measure at exact fixed tile size (+1px seam guard) so short mini-maps never squish tiles
                                    val placeable = measurable.measure(
                                        Constraints.fixed(tileSizeIntPx + 1, tileSizeIntPx + 1)
                                    )
                                    layout(0, 0) {
                                        placeable.place(offsetX, offsetY)
                                    }
                                }
                                .testTag("map_tile")
                        )
                    }
                }
            }

            // Compute tight partial-overlap positions so co-located pins stay clickable near their true spot
            val minSeparationPx = with(density) { 20.dp.toPx() }
            val staticAnimals = remember(animals, movingAnimalId) {
                if (movingAnimalId == null) animals else animals.filter { it.id != movingAnimalId }
            }
            val spreadPins = remember(staticAnimals, zoom, tileSizePx, minSeparationPx) {
                computeSpreadMapPins(
                    animals = staticAnimals,
                    zoom = zoom,
                    tileSizePx = tileSizePx,
                    minSeparationPx = minSeparationPx
                )
            }
            val centerWorldPxX = centerWorldX * tileSizePx
            val centerWorldPxY = centerWorldY * tileSizePx

            // Animal markers (ordered north-to-south so south pins overlap cleanly on top)
            spreadPins.forEach { spreadPin ->
                val animal = spreadPin.animal
                val sx = (spreadPin.displayWorldPxX - centerWorldPxX + widthPx / 2.0).toFloat()
                val sy = (spreadPin.displayWorldPxY - centerWorldPxY + heightPx / 2.0).toFloat()
                if (sx > -80f && sx < widthPx + 80f && sy > -80f && sy < heightPx + 80f) {
                    val isSelected = animal.id == selectedAnimalId
                    val pinColor = animal.resolvedStatus().accentColor()
                    val pinSize = if (isSelected) 42.dp else 34.dp
                    val halfPx = with(density) { (pinSize / 2).toPx() }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .zIndex(if (isSelected) 1000f else (spreadPin.stackOrder + 1).toFloat())
                            .offset {
                                IntOffset(
                                    (sx - halfPx).roundToInt(),
                                    (sy - halfPx).roundToInt()
                                )
                            }
                            .size(pinSize)
                            .clip(CircleShape)
                            .testTag("map_pin_${animal.id}")
                            .clickable {
                                onAnimalPinClick(animal)
                                onAnimalPinClickWithSiblings?.invoke(animal, spreadPin.groupAnimals)
                            }
                    ) {
                        if (animal.urgentAdoption) {
                            UrgentPinPulse(pinSize = pinSize)
                        }
                        val isUnverified = !animal.createdByApprovedUser
                        Surface(
                            shape = CircleShape,
                            color = pinColor,
                            shadowElevation = if (isSelected) 8.dp else 4.dp,
                            modifier = Modifier
                                .size(if (isSelected) 40.dp else 32.dp)
                                .border(
                                    width = if (isSelected) 3.dp else 2.5.dp,
                                    color = when {
                                        isSelected -> Color(0xFFFDE68A)
                                        isUnverified -> Color(0xFFF59E0B)
                                        else -> Color.White
                                    },
                                    shape = CircleShape
                                )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Pets,
                                    contentDescription = animal.name,
                                    tint = Color.White,
                                    modifier = Modifier.size(if (isSelected) 20.dp else 16.dp)
                                )
                            }
                        }
                        // Unverified pending-user submission marker badge
                        if (isUnverified) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF59E0B))
                                    .border(1.dp, Color.White, CircleShape)
                                    .testTag("map_pin_unverified_${animal.id}")
                            ) {
                                Text(
                                    text = "!",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF1C1917)
                                )
                            }
                        }
                        // Species badge dot
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(15.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(1.dp, pinColor, CircleShape)
                        ) {
                            Text(
                                text = if (animal.resolvedSpecies() == AnimalSpecies.DOG) "D" else "C",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = pinColor
                            )
                        }
                    }
                }
            }

            // Draggable pin marker when repositioning an existing animal on the map
            if (movingAnimalId != null && movingPinLat?.isFinite() == true && movingPinLon?.isFinite() == true) {
                val safeMovingLat = movingPinLat.coerceIn(-85.0, 85.0)
                val safeMovingLon = movingPinLon.coerceIn(-180.0, 180.0)
                val latestMovingLat by rememberUpdatedState(safeMovingLat)
                val latestMovingLon by rememberUpdatedState(safeMovingLon)
                val latestOnMovingPinDrag by rememberUpdatedState(onMovingPinDrag)
                val (wx, wy) = latLonToWorld(safeMovingLat, safeMovingLon, zoom)
                val sx = (wx - centerWorldX) * tileSizePx + widthPx / 2f
                val sy = (wy - centerWorldY) * tileSizePx + heightPx / 2f
                val pinHalf = with(density) { 26.dp.toPx() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .zIndex(2000f)
                        .offset {
                            IntOffset(
                                (sx - pinHalf).roundToInt(),
                                (sy - pinHalf).roundToInt()
                            )
                        }
                        .size(52.dp)
                        .testTag("map_moving_pin")
                        .pointerInput(movingAnimalId, tileSizePx) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val currentZoom = zoom
                                val (curWx, curWy) = latLonToWorld(latestMovingLat, latestMovingLon, currentZoom)
                                val (newLat, newLon) = worldToLatLon(
                                    curWx + (dragAmount.x / tileSizePx),
                                    curWy + (dragAmount.y / tileSizePx),
                                    currentZoom
                                )
                                latestOnMovingPinDrag?.invoke(newLat, newLon)
                            }
                        }
                ) {
                    UrgentPinPulse(pinSize = 48.dp, color = Terracotta)
                    Surface(
                        shape = CircleShape,
                        color = Terracotta,
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .size(42.dp)
                            .border(3.dp, Color(0xFFFDE68A), CircleShape)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Pets,
                                contentDescription = "Move Pin",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(1.5.dp, Terracotta, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = null,
                            tint = Terracotta,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }

            // Picked pin marker (in editor picker mode)
            if (pickerMode && pickedLat?.isFinite() == true && pickedLon?.isFinite() == true) {
                val safePickedLat = pickedLat.coerceIn(-85.0, 85.0)
                val safePickedLon = pickedLon.coerceIn(-180.0, 180.0)
                val (wx, wy) = latLonToWorld(safePickedLat, safePickedLon, zoom)
                val sx = (wx - centerWorldX) * tileSizePx + widthPx / 2f
                val sy = (wy - centerWorldY) * tileSizePx + heightPx / 2f
                val pinHalf = with(density) { 20.dp.toPx() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (sx - pinHalf).roundToInt(),
                                (sy - pinHalf).roundToInt()
                            )
                        }
                        .size(40.dp)
                        .testTag("map_picked_pin")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Terracotta,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(36.dp)
                            .border(2.5.dp, Color.White, CircleShape)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = "Selected Location",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
            }
        }

        // Map zoom & GPS controls (BottomEnd above FAB in full-screen mode to stay clear of top search overlay; CenterEnd in compact picker mode)
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(if (pickerMode) Alignment.CenterEnd else Alignment.BottomEnd)
                .padding(
                    end = if (pickerMode) 10.dp else 14.dp,
                    bottom = if (pickerMode) 0.dp else 84.dp
                )
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shadowElevation = 4.dp
            ) {
                Column {
                    IconButton(
                        onClick = {
                            if (zoom < MAX_MAP_ZOOM) {
                                zoom++
                                currentOnZoomChange?.invoke(zoom)
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("map_zoom_in")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Zoom in",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = {
                            if (zoom > MIN_MAP_ZOOM) {
                                zoom--
                                currentOnZoomChange?.invoke(zoom)
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("map_zoom_out")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = "Zoom out",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (onRequestMyLocation != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 4.dp
                ) {
                    IconButton(
                        onClick = onRequestMyLocation,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("map_my_location")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = "My location",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }

        // Subtle coordinates & OSM attribution footer
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .testTag("map_attribution_bar")
        ) {
            Text(
                text = String.format(Locale.US, "%.4f, %.4f  •  © OpenStreetMap", mapLat, mapLon),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun UrgentPinPulse(
    pinSize: Dp,
    color: Color = StatusStreetRed
) {
    val pulseTransition = rememberInfiniteTransition(label = "urgentPulse")
    val pulseScale = pulseTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseScale"
    )
    val pulseAlpha = pulseTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseAlpha"
    )
    Box(
        modifier = Modifier
            .size(pinSize)
            .graphicsLayer {
                scaleX = pulseScale.value
                scaleY = pulseScale.value
                alpha = pulseAlpha.value
            }
            .clip(CircleShape)
            .background(color)
    )
}
