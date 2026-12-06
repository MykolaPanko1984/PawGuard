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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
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
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.tan

private const val TILE_SIZE_DP = 256

private fun latLonToWorld(lat: Double, lon: Double, zoom: Int): Pair<Double, Double> {
    val clampedLat = lat.coerceIn(-85.0511, 85.0511)
    val n = 2.0.pow(zoom.toDouble())
    val x = (lon + 180.0) / 360.0 * n
    val latRad = Math.toRadians(clampedLat)
    val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
    return x to y
}

private fun worldToLatLon(x: Double, y: Double, zoom: Int): Pair<Double, Double> {
    val n = 2.0.pow(zoom.toDouble())
    val lon = (x / n) * 360.0 - 180.0
    val latRad = atan(sinh(PI * (1.0 - 2.0 * y / n)))
    val lat = Math.toDegrees(latRad).coerceIn(-85.0, 85.0)
    return lat to lon.coerceIn(-180.0, 180.0)
}

internal data class SpreadMapPin(
    val animal: AnimalRecord,
    val displayWorldPxX: Double,
    val displayWorldPxY: Double,
    val anchorWorldPxX: Double,
    val anchorWorldPxY: Double,
    val isSpread: Boolean,
    val groupAnimals: List<AnimalRecord>
)

/**
 * Fans out co-located or colliding pins in world-pixel space using deterministic concentric rings
 * so every animal at the same shelter/street spot stays individually visible and tappable.
 */
internal fun computeSpreadMapPins(
    animals: List<AnimalRecord>,
    zoom: Int,
    tileSizePx: Float,
    collisionRadiusPx: Float,
    minPinGapPx: Float
): List<SpreadMapPin> {
    if (animals.isEmpty()) return emptyList()

    data class PixelItem(val animal: AnimalRecord, val x: Double, val y: Double)
    class PixelGroup(first: PixelItem) {
        val members = mutableListOf(first)
        var sumX = first.x
        var sumY = first.y
        var anchorX = first.x
        var anchorY = first.y
    }

    val sorted = animals.sortedBy { it.id }
    val groups = mutableListOf<PixelGroup>()

    for (animal in sorted) {
        val (wx, wy) = latLonToWorld(animal.safeLatitude(), animal.safeLongitude(), zoom)
        val px = wx * tileSizePx
        val py = wy * tileSizePx
        var target: PixelGroup? = null
        var bestDist = collisionRadiusPx.toDouble()
        for (group in groups) {
            val dist = hypot(px - group.anchorX, py - group.anchorY)
            if (dist <= bestDist) {
                bestDist = dist
                target = group
            }
        }
        if (target != null) {
            target.members.add(PixelItem(animal, px, py))
            target.sumX += px
            target.sumY += py
            target.anchorX = target.sumX / target.members.size
            target.anchorY = target.sumY / target.members.size
        } else {
            groups.add(PixelGroup(PixelItem(animal, px, py)))
        }
    }

    val result = ArrayList<SpreadMapPin>(animals.size)
    for (group in groups) {
        val count = group.members.size
        if (count == 1) {
            val only = group.members[0]
            result.add(
                SpreadMapPin(
                    animal = only.animal,
                    displayWorldPxX = only.x,
                    displayWorldPxY = only.y,
                    anchorWorldPxX = only.x,
                    anchorWorldPxY = only.y,
                    isSpread = false,
                    groupAnimals = listOf(only.animal)
                )
            )
            continue
        }

        val groupAnimals = group.members.map { it.animal }
        if (count == 2) {
            val radius = minPinGapPx * 0.62
            group.members.forEachIndexed { idx, member ->
                val angle = if (idx == 0) PI else 0.0
                result.add(
                    SpreadMapPin(
                        animal = member.animal,
                        displayWorldPxX = group.anchorX + cos(angle) * radius,
                        displayWorldPxY = group.anchorY + sin(angle) * radius,
                        anchorWorldPxX = group.anchorX,
                        anchorWorldPxY = group.anchorY,
                        isSpread = true,
                        groupAnimals = groupAnimals
                    )
                )
            }
            continue
        }

        val ring0Count = min(count, 8)
        val baseRadius = max(
            minPinGapPx * 0.92,
            (ring0Count * minPinGapPx) / (2.0 * PI)
        )
        val ringStep = minPinGapPx * 1.05

        var cursor = 0
        var ringIdx = 0
        while (cursor < count) {
            val capacity = 8 + ringIdx * 6
            val itemsInRing = min(capacity, count - cursor)
            val radius = baseRadius + ringIdx * ringStep
            val startAngle = -PI / 2.0 + if (ringIdx % 2 == 1) PI / max(itemsInRing, 6) else 0.0

            for (i in 0 until itemsInRing) {
                val member = group.members[cursor + i]
                val angle = startAngle + (2.0 * PI * i) / itemsInRing
                result.add(
                    SpreadMapPin(
                        animal = member.animal,
                        displayWorldPxX = group.anchorX + cos(angle) * radius,
                        displayWorldPxY = group.anchorY + sin(angle) * radius,
                        anchorWorldPxX = group.anchorX,
                        anchorWorldPxY = group.anchorY,
                        isSpread = true,
                        groupAnimals = groupAnimals
                    )
                )
            }
            cursor += itemsInRing
            ringIdx++
        }
    }

    return result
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
    onAnimalPinClick: (AnimalRecord) -> Unit = {},
    onAnimalPinClickWithSiblings: ((AnimalRecord, List<AnimalRecord>) -> Unit)? = null,
    onMapTap: (Double, Double) -> Unit = { _, _ -> },
    onRequestMyLocation: (() -> Unit)? = null,
    onMapCenterChange: (Double, Double) -> Unit = { _, _ -> },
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
    var zoom by rememberSaveable { mutableIntStateOf(initialZoom.coerceIn(4, 17)) }
    val currentOnMapCenterChange by rememberUpdatedState(onMapCenterChange)

    LaunchedEffect(centerLat, centerLon, fitZoom, cameraRequestNonce) {
        mapLat = safeMapLatitude(centerLat)
        mapLon = safeMapLongitude(centerLon)
        if (fitZoom != null) {
            zoom = fitZoom.coerceIn(4, 17)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "urgentPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseScale"
    )
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseAlpha"
    )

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
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            var x = 0f
            while (x < size.width) {
                drawLine(
                    color = Color(0xFFCAD8C8),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f,
                    pathEffect = dash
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
                    pathEffect = dash
                )
                y += gridStep
            }
        }

        // OpenStreetMap tile layer
        val tilesHalfX = ceil(widthPx / (2f * tileSizePx)).toInt() + 1
        val tilesHalfY = ceil(heightPx / (2f * tileSizePx)).toInt() + 1
        val baseTileX = floor(centerWorldX).toInt()
        val baseTileY = floor(centerWorldY).toInt()
        val maxTileIndex = (1 shl zoom)

        val gestureModifier = if (enablePanGestures) {
            Modifier
                .pointerInput(zoom, widthPx, heightPx) {
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        val (curX, curY) = latLonToWorld(mapLat, mapLon, zoom)
                        val newWorldX = curX - (pan.x / tileSizePx)
                        val newWorldY = curY - (pan.y / tileSizePx)
                        val (newLat, newLon) = worldToLatLon(newWorldX, newWorldY, zoom)
                        mapLat = newLat
                        mapLon = newLon
                        currentOnMapCenterChange(newLat, newLon)
                        if (zoomChange > 1.25f && zoom < 17) {
                            zoom++
                        } else if (zoomChange < 0.78f && zoom > 4) {
                            zoom--
                        }
                    }
                }
                .pointerInput(zoom, mapLat, mapLon, widthPx, heightPx) {
                    detectTapGestures { tapOffset ->
                        val (curX, curY) = latLonToWorld(mapLat, mapLon, zoom)
                        val tappedWorldX = curX + (tapOffset.x - widthPx / 2f) / tileSizePx
                        val tappedWorldY = curY + (tapOffset.y - heightPx / 2f) / tileSizePx
                        val (lat, lon) = worldToLatLon(tappedWorldX, tappedWorldY, zoom)
                        onMapTap(lat, lon)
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
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(tileUrl)
                                .crossfade(false)
                                .build(),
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

            // Compute non-overlapping concentric-ring positions for co-located/colliding pins
            val collisionRadiusPx = with(density) { 36.dp.toPx() }
            val minPinGapPx = with(density) { 42.dp.toPx() }
            val spreadPins = remember(animals, zoom, tileSizePx, collisionRadiusPx, minPinGapPx) {
                computeSpreadMapPins(
                    animals = animals,
                    zoom = zoom,
                    tileSizePx = tileSizePx,
                    collisionRadiusPx = collisionRadiusPx,
                    minPinGapPx = minPinGapPx
                )
            }
            val centerWorldPxX = centerWorldX * tileSizePx
            val centerWorldPxY = centerWorldY * tileSizePx

            // Spiderfy connecting spokes & true GPS anchor dots for co-located pet groups
            val hasSpreadPins = remember(spreadPins) { spreadPins.any { it.isSpread } }
            if (hasSpreadPins) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val spokeDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    val spokeColor = Color(0xFF1E4D3B).copy(alpha = 0.45f)
                    val anchorFill = Color(0xFF1E4D3B).copy(alpha = 0.9f)
                    val drawnAnchors = HashSet<String>()

                    for (pin in spreadPins) {
                        if (!pin.isSpread) continue
                        val sx = (pin.displayWorldPxX - centerWorldPxX + widthPx / 2.0).toFloat()
                        val sy = (pin.displayWorldPxY - centerWorldPxY + heightPx / 2.0).toFloat()
                        val ax = (pin.anchorWorldPxX - centerWorldPxX + widthPx / 2.0).toFloat()
                        val ay = (pin.anchorWorldPxY - centerWorldPxY + heightPx / 2.0).toFloat()
                        val nearViewport =
                            (sx > -140f && sx < widthPx + 140f && sy > -140f && sy < heightPx + 140f) ||
                                (ax > -140f && ax < widthPx + 140f && ay > -140f && ay < heightPx + 140f)
                        if (!nearViewport) continue

                        drawLine(
                            color = spokeColor,
                            start = Offset(ax, ay),
                            end = Offset(sx, sy),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = spokeDash
                        )
                        val anchorKey = "${pin.anchorWorldPxX.roundToInt()}:${pin.anchorWorldPxY.roundToInt()}"
                        if (drawnAnchors.add(anchorKey)) {
                            drawCircle(
                                color = Color.White,
                                radius = 5.5.dp.toPx(),
                                center = Offset(ax, ay)
                            )
                            drawCircle(
                                color = anchorFill,
                                radius = 4.dp.toPx(),
                                center = Offset(ax, ay)
                            )
                        }
                    }
                }
            }

            // Animal markers
            spreadPins.forEach { spreadPin ->
                val animal = spreadPin.animal
                val sx = (spreadPin.displayWorldPxX - centerWorldPxX + widthPx / 2.0).toFloat()
                val sy = (spreadPin.displayWorldPxY - centerWorldPxY + heightPx / 2.0).toFloat()
                if (sx > -80f && sx < widthPx + 80f && sy > -80f && sy < heightPx + 80f) {
                    val isSelected = animal.id == selectedAnimalId
                    val pinColor = animal.resolvedStatus().accentColor()
                    val pinSize = if (isSelected) 44.dp else 36.dp
                    val halfPx = with(density) { (pinSize / 2).toPx() }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .zIndex(if (isSelected) 2f else 1f)
                            .offset {
                                IntOffset(
                                    (sx - halfPx).roundToInt(),
                                    (sy - halfPx).roundToInt()
                                )
                            }
                            .size(pinSize)
                            .testTag("map_pin_${animal.id}")
                            .clickable {
                                onAnimalPinClick(animal)
                                onAnimalPinClickWithSiblings?.invoke(animal, spreadPin.groupAnimals)
                            }
                    ) {
                        if (animal.urgentAdoption) {
                            Box(
                                modifier = Modifier
                                    .size(pinSize * pulseScale)
                                    .clip(CircleShape)
                                    .background(StatusStreetRed.copy(alpha = pulseAlpha))
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = pinColor,
                            shadowElevation = if (isSelected) 8.dp else 4.dp,
                            modifier = Modifier
                                .size(if (isSelected) 40.dp else 32.dp)
                                .border(
                                    width = if (isSelected) 3.dp else 2.dp,
                                    color = if (isSelected) Color(0xFFFDE68A) else Color.White,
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
                        onClick = { if (zoom < 17) zoom++ },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("map_zoom_in")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Zoom in",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { if (zoom > 4) zoom-- },
                        modifier = Modifier
                            .size(44.dp)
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
                            .size(46.dp)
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
