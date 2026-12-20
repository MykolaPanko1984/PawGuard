package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.example.data.LocationFetcher
import com.example.data.PreciseLocationHelper
import com.example.localization.AppStrings
import com.example.localization.LocalAppStrings
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSortOption
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.SterilizationStatus
import com.example.model.UserRole
import com.example.model.VolunteerOption
import com.example.ui.components.ActiveFilterSummaryBar
import com.example.ui.components.AdopterInfoDialog
import com.example.ui.components.FosterInfoDialog
import com.example.ui.components.AnimalTagBadge
import com.example.ui.components.Base64PhotoBox
import com.example.ui.components.InteractiveRescueMap
import com.example.ui.components.PendingApprovalBanner
import com.example.ui.components.SexFilterChips
import com.example.ui.components.ShelterNameDialog
import com.example.ui.components.StatusDropdownPill
import com.example.ui.components.SterilizationFilterChips
import com.example.ui.components.SterilizationStatusBadge
import com.example.ui.components.UnverifiedSubmissionBadge
import com.example.ui.components.VolunteerAndSortControlsRow
import com.example.ui.components.VolunteerFilterSheet
import com.example.ui.components.accentColor
import com.example.ui.components.shareUrgentAnimalIntent
import com.example.ui.theme.StatusShelterBg
import com.example.ui.theme.StatusShelterYellow
import com.example.ui.theme.StatusStreetBg
import com.example.ui.theme.StatusStreetRed
import com.example.data.TeamBadgeInfo
import com.example.data.distanceMetersBetween
import com.example.ui.components.CatalogModeTabs
import com.example.ui.components.TeamAndPrivateBadges
import com.example.viewmodel.AnimalFilters
import com.example.viewmodel.CatalogMode
import com.example.viewmodel.SearchScope
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

/**
 * Computes centroid and an appropriate OSM zoom level (4..15) covering all visible pins.
 */
private fun computeCameraFitForAnimals(animals: List<AnimalRecord>): Triple<Double, Double, Int>? {
    if (animals.isEmpty()) return null
    if (animals.size == 1) {
        val only = animals.first()
        return Triple(only.safeLatitude(), only.safeLongitude(), 15)
    }
    var minLat = Double.POSITIVE_INFINITY
    var maxLat = Double.NEGATIVE_INFINITY
    var minLon = Double.POSITIVE_INFINITY
    var maxLon = Double.NEGATIVE_INFINITY
    for (a in animals) {
        val lat = a.safeLatitude()
        val lon = a.safeLongitude()
        if (lat < minLat) minLat = lat
        if (lat > maxLat) maxLat = lat
        if (lon < minLon) minLon = lon
        if (lon > maxLon) maxLon = lon
    }
    val centerLat = (minLat + maxLat) / 2.0
    val centerLon = (minLon + maxLon) / 2.0
    val span = max(maxLat - minLat, maxLon - minLon)
    val zoom = if (span <= 0.002) {
        15
    } else {
        // Approximate Mercator zoom fitting bounding box comfortably under filter overlays
        (ln(360.0 / (span * 2.2)) / ln(2.0)).toInt().coerceIn(4, 15)
    }
    return Triple(centerLat, centerLon, zoom)
}

private const val MAP_CENTER_PREFERENCES = "map_center_preferences"
private const val MAP_CENTER_LATITUDE_KEY = "last_latitude"
private const val MAP_CENTER_LONGITUDE_KEY = "last_longitude"
private const val DEFAULT_MAP_LATITUDE = 50.4501
private const val DEFAULT_MAP_LONGITUDE = 30.5234

internal fun resolveInitialMapCenter(
    savedCenter: Pair<Double, Double>?,
    animalCenter: Pair<Double, Double>?
): Pair<Double, Double> {
    if (savedCenter != null && isValidMapCenter(savedCenter.first, savedCenter.second)) return savedCenter
    if (animalCenter != null && isValidMapCenter(animalCenter.first, animalCenter.second)) return animalCenter
    return DEFAULT_MAP_LATITUDE to DEFAULT_MAP_LONGITUDE
}

private fun isValidMapCenter(latitude: Double, longitude: Double): Boolean =
    latitude.isFinite() && latitude in -85.0..85.0 &&
        longitude.isFinite() && longitude in -180.0..180.0

private fun readSavedMapCenter(preferences: SharedPreferences): Pair<Double, Double>? {
    val latitude = preferences.getString(MAP_CENTER_LATITUDE_KEY, null)?.toDoubleOrNull()
        ?: return null
    val longitude = preferences.getString(MAP_CENTER_LONGITUDE_KEY, null)?.toDoubleOrNull()
        ?: return null
    return (latitude to longitude).takeIf { isValidMapCenter(latitude, longitude) }
}

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("MissingPermission")
@Composable
fun RescueMapScreen(
    animals: List<AnimalRecord>,
    filters: AnimalFilters,
    userRole: UserRole,
    onStatusFilterChange: (AnimalStatus?) -> Unit,
    onToggleUrgentOnly: () -> Unit,
    onUpdateAnimalStatus: (AnimalRecord, AnimalStatus) -> Unit,
    onOpenAnimalDetail: (AnimalRecord) -> Unit,
    onAddAnimalAtLocation: (Double, Double) -> Unit,
    onShowMessage: (String) -> Unit,
    onUpdateAnimalStatusWithShelter: ((AnimalRecord, AnimalStatus, String?) -> Unit)? = null,
    onShareAnimal: ((AnimalRecord, AppStrings) -> Boolean)? = null,
    locationFetcher: LocationFetcher? = null,
    totalAnimalsCount: Int = animals.size,
    availableTags: List<String> = emptyList(),
    onSearchChange: (String) -> Unit = {},
    onSearchScopeChange: (SearchScope) -> Unit = {},
    onSelectedTagChange: (String?) -> Unit = {},
    onClearFilters: () -> Unit = {},
    isPendingUser: Boolean = false,
    onToggleUnverifiedOnly: () -> Unit = {},
    availableVolunteers: List<VolunteerOption> = emptyList(),
    onSelectVolunteer: (String?) -> Unit = {},
    onVolunteerQueryChange: (String) -> Unit = {},
    onToggleMyPetsOnly: () -> Unit = {},
    onSterilizationFilterChange: (SterilizationStatus?) -> Unit = {},
    onSexFilterChange: (AnimalSex?) -> Unit = {},
    onSortChange: (AnimalSortOption) -> Unit = {},
    onUpdateAnimalStatusWithAdopter: ((AnimalRecord, AnimalStatus, String?, String?, String?) -> Unit)? = null,
    onUpdateAnimalStatusWithFoster: ((AnimalRecord, AnimalStatus, String?, String?, String?) -> Unit)? = null,
    onUpdateAnimalLocation: ((AnimalRecord, Double, Double, (Boolean) -> Unit) -> Unit)? = null,
    onMapCenterUpdated: ((Double, Double) -> Unit)? = null,
    userTeamIds: List<String> = emptyList(),
    teamsMap: Map<String, TeamBadgeInfo> = emptyMap(),
    catalogMode: CatalogMode = CatalogMode.ALL,
    onCatalogModeChange: (CatalogMode) -> Unit = {},
    isAreaTruncated: Boolean = false,
    areaSearchLoading: Boolean = false,
    areaSearchCooldownUntilMs: Long = 0L,
    onSearchPublicArea: ((Double, Double, Double) -> Unit)? = null,
    myTeamLoading: Boolean = false
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val fusedLocationClient = remember(context) {
        LocationServices.getFusedLocationProviderClient(context)
    }
    val mapCenterPreferences = remember(context) {
        context.getSharedPreferences(MAP_CENTER_PREFERENCES, Context.MODE_PRIVATE)
    }
    val savedMapCenter = remember(mapCenterPreferences) {
        readSavedMapCenter(mapCenterPreferences)
    }
    val initialMapCenter = resolveInitialMapCenter(
        savedMapCenter,
        animals.firstOrNull()?.let { it.latitude to it.longitude }
    )

    var selectedPinId by rememberSaveable { mutableStateOf<String?>(null) }
    var coLocatedPinIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingShelterAnimal by remember { mutableStateOf<AnimalRecord?>(null) }
    var pendingAdopterAnimal by remember { mutableStateOf<AnimalRecord?>(null) }
    var pendingFosterAnimal by remember { mutableStateOf<AnimalRecord?>(null) }
    var showVolunteerSheet by remember { mutableStateOf(false) }
    var filtersExpanded by rememberSaveable { mutableStateOf(true) }
    var resultsSheetExpanded by rememberSaveable { mutableStateOf(false) }
    var mapCenterLat by rememberSaveable { mutableDoubleStateOf(initialMapCenter.first) }
    var mapCenterLon by rememberSaveable { mutableDoubleStateOf(initialMapCenter.second) }
    var hasInitialCenterResolved by rememberSaveable {
        mutableStateOf(savedMapCenter != null || animals.isNotEmpty())
    }
    var hasUserMovedMap by remember { mutableStateOf(false) }
    var fitZoom by rememberSaveable { mutableStateOf<Int?>(null) }
    var cameraRequestNonce by rememberSaveable { mutableIntStateOf(0) }
    var lastFittedFilterKey by rememberSaveable { mutableStateOf<String?>(null) }
    var movingPinAnimal by remember { mutableStateOf<AnimalRecord?>(null) }
    var movingPinLat by remember { mutableDoubleStateOf(DEFAULT_MAP_LATITUDE) }
    var movingPinLon by remember { mutableDoubleStateOf(DEFAULT_MAP_LONGITUDE) }
    var isSavingPinLocation by remember { mutableStateOf(false) }
    val isMovingPin = movingPinAnimal != null

    // PawGuard v1 explicit "Search this area" state (pan >= 300m or zoom change >= 1; never auto-queries on drag)
    var currentZoom by rememberSaveable { mutableIntStateOf(13) }
    var lastSearchedLat by rememberSaveable { mutableDoubleStateOf(initialMapCenter.first) }
    var lastSearchedLon by rememberSaveable { mutableDoubleStateOf(initialMapCenter.second) }
    var lastSearchedZoom by rememberSaveable { mutableIntStateOf(13) }
    var showSearchAreaCta by rememberSaveable { mutableStateOf(false) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(areaSearchCooldownUntilMs) {
        nowMs = System.currentTimeMillis()
        val remaining = areaSearchCooldownUntilMs - nowMs
        if (remaining > 0L) {
            delay(remaining + 40L)
            nowMs = System.currentTimeMillis()
        }
    }
    val inAreaSearchCooldown = nowMs < areaSearchCooldownUntilMs

    LaunchedEffect(catalogMode) {
        if (catalogMode == CatalogMode.MY_TEAM) {
            showSearchAreaCta = false
        }
    }

    fun evaluateAreaMoved(lat: Double, lon: Double, zoomLevel: Int) {
        if (catalogMode != CatalogMode.ALL || isPendingUser || isMovingPin || onSearchPublicArea == null) return
        val distMeters = distanceMetersBetween(lastSearchedLat, lastSearchedLon, lat, lon)
        if (distMeters >= 300.0 || abs(zoomLevel - lastSearchedZoom) >= 1) {
            showSearchAreaCta = true
        }
    }

    fun estimateAreaRadiusMeters(zoomLevel: Int): Double {
        val raw = 2_500.0 * 2.0.pow((13 - zoomLevel).toDouble())
        return raw.coerceIn(500.0, 25_000.0)
    }

    BackHandler(enabled = isMovingPin && !isSavingPinLocation) {
        val restoredId = movingPinAnimal?.id
        movingPinAnimal = null
        selectedPinId = restoredId
    }

    // Keep selectedPin & co-located sibling list fresh when Firestore or filters update
    val liveSelectedPin = selectedPinId?.let { id ->
        animals.firstOrNull { it.id == id }
    }
    val liveCoLocatedAnimals = remember(animals, coLocatedPinIds, liveSelectedPin?.id) {
        if (liveSelectedPin == null) {
            emptyList()
        } else {
            val byId = animals.associateBy { it.id }
            val resolved = coLocatedPinIds.mapNotNull { byId[it] }
            if (resolved.size > 1 && resolved.any { it.id == liveSelectedPin.id }) resolved else emptyList()
        }
    }

    // Smart auto-fit bounds when active filter criteria change (never fights manual user pan)
    val filterBoundsKey = remember(
        filters.searchQuery,
        filters.searchScope,
        filters.selectedTag,
        filters.status,
        filters.species,
        filters.sex,
        filters.urgentOnly,
        filters.unverifiedOnly,
        filters.selectedVolunteerUid,
        filters.volunteerQuery,
        filters.myPetsOnly,
        filters.sterilizationStatus
    ) {
        listOf(
            filters.searchQuery.trim().lowercase(),
            filters.searchScope.name,
            filters.selectedTag.orEmpty().lowercase(),
            filters.status?.name.orEmpty(),
            filters.species?.name.orEmpty(),
            filters.sex?.name.orEmpty(),
            filters.urgentOnly.toString(),
            filters.unverifiedOnly.toString(),
            filters.selectedVolunteerUid.orEmpty(),
            filters.volunteerQuery.trim().lowercase(),
            filters.myPetsOnly.toString(),
            filters.sterilizationStatus?.wireValue.orEmpty()
        ).joinToString("|")
    }

    LaunchedEffect(filterBoundsKey, animals.size, isPendingUser) {
        if (isPendingUser || animals.isEmpty()) return@LaunchedEffect
        val isInitial = lastFittedFilterKey == null
        if (!isInitial && lastFittedFilterKey == filterBoundsKey) return@LaunchedEffect
        lastFittedFilterKey = filterBoundsKey
        if (isInitial && (savedMapCenter != null || hasUserMovedMap)) return@LaunchedEffect
        // Only auto-fit when filters are actively narrowing or on initial non-empty dataset
        if (filters.activeFilterCount() > 0 || isInitial) {
            computeCameraFitForAnimals(animals)?.let { (lat, lon, z) ->
                mapCenterLat = lat
                mapCenterLon = lon
                fitZoom = z
                currentZoom = z
                cameraRequestNonce++
            }
        }
    }

    fun fetchFreshLocation(
        showUnavailable: Boolean = true,
        onlyIfMapUnchanged: Boolean = false
    ) {
        fun applyLocation(latitude: Double, longitude: Double) {
            if (onlyIfMapUnchanged && hasUserMovedMap) return
            if (!isValidMapCenter(latitude, longitude)) {
                if (showUnavailable) onShowMessage(strings.locationUnavailable)
                return
            }
            mapCenterLat = latitude
            mapCenterLon = longitude
            fitZoom = 15
            currentZoom = 15
            cameraRequestNonce++
            hasInitialCenterResolved = true
            onMapCenterUpdated?.invoke(latitude, longitude)
            if (!onlyIfMapUnchanged) hasUserMovedMap = true
        }

        fun showUnavailableIfNeeded() {
            if (showUnavailable) onShowMessage(strings.locationUnavailable)
        }

        if (locationFetcher != null) {
            locationFetcher.fetchCurrentLocation(
                onSuccess = { lat, lon -> applyLocation(lat, lon) },
                onUnavailable = { showUnavailableIfNeeded() }
            )
            return
        }
        PreciseLocationHelper.fetchAccurateLocation(
            context = context,
            fusedLocationClient = fusedLocationClient,
            onSuccess = { lat, lon -> applyLocation(lat, lon) },
            onUnavailable = { showUnavailableIfNeeded() }
        )
    }

    LaunchedEffect(Unit) {
        if (savedMapCenter != null || hasUserMovedMap) return@LaunchedEffect
        if (PreciseLocationHelper.hasAnyLocationPermission(context)) {
            fetchFreshLocation(showUnavailable = false, onlyIfMapUnchanged = true)
        }
    }

    LaunchedEffect(mapCenterLat, mapCenterLon, hasInitialCenterResolved) {
        if (!hasInitialCenterResolved) return@LaunchedEffect
        delay(350)
        mapCenterPreferences.edit()
            .putString(MAP_CENTER_LATITUDE_KEY, mapCenterLat.toString())
            .putString(MAP_CENTER_LONGITUDE_KEY, mapCenterLon.toString())
            .apply()
    }

    var requestedFineLocationUpgrade by rememberSaveable { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val grantedAny = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            PreciseLocationHelper.hasAnyLocationPermission(context)
        if (grantedAny) {
            fetchFreshLocation()
        } else {
            onShowMessage(strings.locationPermissionDenied)
        }
    }

    fun requestGpsCenter() {
        hasUserMovedMap = true
        val hasFine = PreciseLocationHelper.hasFineLocationPermission(context)
        val hasAny = PreciseLocationHelper.hasAnyLocationPermission(context)
        when {
            hasFine -> fetchFreshLocation()
            hasAny && requestedFineLocationUpgrade -> fetchFreshLocation()
            hasAny -> {
                requestedFineLocationUpgrade = true
                locationPermissionLauncher.launch(PreciseLocationHelper.LOCATION_PERMISSIONS)
            }
            else -> {
                requestedFineLocationUpgrade = true
                locationPermissionLauncher.launch(PreciseLocationHelper.LOCATION_PERMISSIONS)
            }
        }
    }

    val showEmptyFilterBanner =
        !isPendingUser && animals.isEmpty() && totalAnimalsCount > 0 && filters.hasActiveFilters()

    Box(modifier = Modifier.fillMaxSize()) {
        InteractiveRescueMap(
            animals = if (isPendingUser) emptyList() else animals,
            selectedAnimalId = if (isPendingUser || isMovingPin) null else liveSelectedPin?.id,
            centerLat = mapCenterLat,
            centerLon = mapCenterLon,
            fitZoom = fitZoom,
            cameraRequestNonce = cameraRequestNonce,
            movingAnimalId = movingPinAnimal?.id,
            movingPinLat = movingPinLat,
            movingPinLon = movingPinLon,
            onMovingPinDrag = { lat, lon ->
                if (!isSavingPinLocation) {
                    movingPinLat = lat
                    movingPinLon = lon
                }
            },
            onAnimalPinClick = { animal ->
                if (!isPendingUser && !isMovingPin) {
                    resultsSheetExpanded = false
                    selectedPinId = animal.id
                    fitZoom = null
                    mapCenterLat = animal.latitude
                    mapCenterLon = animal.longitude
                    hasInitialCenterResolved = true
                    hasUserMovedMap = true
                    cameraRequestNonce++
                }
            },
            onAnimalPinClickWithSiblings = { _, siblings ->
                if (!isPendingUser && !isMovingPin) {
                    coLocatedPinIds = if (siblings.size > 1) siblings.map { it.id } else emptyList()
                }
            },
            onMapTap = { lat, lon ->
                if (isMovingPin) {
                    if (!isSavingPinLocation) {
                        movingPinLat = lat
                        movingPinLon = lon
                    }
                } else if (isPendingUser && userRole.canWrite()) {
                    fitZoom = null
                    mapCenterLat = lat
                    mapCenterLon = lon
                    hasInitialCenterResolved = true
                    hasUserMovedMap = true
                    onAddAnimalAtLocation(lat, lon)
                } else {
                    selectedPinId = null
                    coLocatedPinIds = emptyList()
                    resultsSheetExpanded = false
                }
            },
            onRequestMyLocation = { requestGpsCenter() },
            onMapCenterChange = { lat, lon ->
                fitZoom = null
                mapCenterLat = lat
                mapCenterLon = lon
                hasInitialCenterResolved = true
                hasUserMovedMap = true
                onMapCenterUpdated?.invoke(lat, lon)
                evaluateAreaMoved(lat, lon, currentZoom)
            },
            onZoomChange = { newZoom ->
                fitZoom = null
                currentZoom = newZoom
                hasUserMovedMap = true
                evaluateAreaMoved(mapCenterLat, mapCenterLon, newZoom)
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top floating unified search + filter overlay (or Pending Approval / Move Pin banner)
        if (isPendingUser) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                PendingApprovalBanner(subtitle = strings.pendingEmptyMapSubtitle)
            }
        } else if (isMovingPin) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .zIndex(5f)
                    .testTag("map_move_pin_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EditLocationAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${strings.movePinHint} • ${movingPinAnimal?.name.orEmpty()}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .zIndex(2f)
            ) {
                CatalogModeTabs(
                    catalogMode = catalogMode,
                    onSelectMode = onCatalogModeChange,
                    visible = userTeamIds.isNotEmpty()
                )
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("map_search_overlay")
                ) {
                    val activeFilterCount = filters.activeFilterCount()
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        // Compact 38dp Search Pill + 1-tap Filter Collapse Toggle
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Box(
                                        contentAlignment = Alignment.CenterStart,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        if (filters.searchQuery.isEmpty()) {
                                            Text(
                                                text = strings.mapSearchPlaceholder,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        BasicTextField(
                                            value = filters.searchQuery,
                                            onValueChange = onSearchChange,
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("map_search_input")
                                        )
                                    }
                                    if (filters.searchQuery.isNotEmpty()) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .clickable { onSearchChange("") }
                                                .testTag("map_search_clear_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = strings.cancel,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (filtersExpanded || activeFilterCount > 0) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                },
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { filtersExpanded = !filtersExpanded }
                                    .testTag("map_filters_toggle_btn")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (filtersExpanded) Icons.Default.ExpandLess else Icons.Default.Tune,
                                        contentDescription = strings.statusAll,
                                        tint = if (filtersExpanded || activeFilterCount > 0) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    if (!filtersExpanded && activeFilterCount > 0) {
                                        Text(
                                            text = activeFilterCount.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = filtersExpanded) {
                            CompositionLocalProvider(
                                LocalMinimumInteractiveComponentSize provides Dp.Unspecified
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    // Compact Strip 1: Volunteer Picker + My Pets + Sort + 4-way Sterilization
                                    VolunteerAndSortControlsRow(
                                        filters = filters,
                                        availableVolunteers = availableVolunteers,
                                        onOpenVolunteerPicker = { showVolunteerSheet = true },
                                        onToggleMyPetsOnly = onToggleMyPetsOnly,
                                        onSortChange = onSortChange,
                                        compact = true
                                    ) {
                                        SterilizationFilterChips(
                                            selectedStatus = filters.sterilizationStatus,
                                            onSelectStatus = onSterilizationFilterChange,
                                            compact = true
                                        )
                                        SexFilterChips(
                                            selectedSex = filters.sex,
                                            onSelectSex = onSexFilterChange,
                                            compact = true
                                        )
                                    }

                                    // Compact Strip 2: Search Scope (leading) + All/Urgent/Unverified/Statuses + Popular Tags
                                    val mapDisplayTags = remember(availableTags, filters.selectedTag) {
                                        val active = filters.selectedTag?.trim()?.trimStart('#')?.takeIf { it.isNotEmpty() }
                                        if (active != null && availableTags.none { it.equals(active, ignoreCase = true) }) {
                                            listOf(active) + availableTags
                                        } else {
                                            availableTags
                                        }
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                    ) {
                                        SearchScope.entries.forEach { scopeOption ->
                                            FilterChip(
                                                selected = filters.searchScope == scopeOption,
                                                onClick = { onSearchScopeChange(scopeOption) },
                                                label = {
                                                    Text(
                                                        text = scopeOption.label(strings),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        maxLines = 1
                                                    )
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                ),
                                                modifier = Modifier
                                                    .height(30.dp)
                                                    .testTag("map_search_scope_${scopeOption.name.lowercase()}")
                                            )
                                        }
                                        FilterChip(
                                            selected = filters.status == null,
                                            onClick = { onStatusFilterChange(null) },
                                            label = {
                                                Text(
                                                    text = "${strings.statusAll} (${animals.size})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1
                                                )
                                            },
                                            modifier = Modifier
                                                .height(30.dp)
                                                .testTag("map_filter_all")
                                        )
                                        FilterChip(
                                            selected = filters.urgentOnly,
                                            onClick = onToggleUrgentOnly,
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.Warning,
                                                    contentDescription = null,
                                                    tint = StatusStreetRed,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = strings.urgentOnly,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = StatusStreetBg,
                                                selectedLabelColor = StatusStreetRed
                                            ),
                                            modifier = Modifier
                                                .height(30.dp)
                                                .testTag("urgent_filter_chip")
                                        )
                                        FilterChip(
                                            selected = filters.unverifiedOnly,
                                            onClick = onToggleUnverifiedOnly,
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.WarningAmber,
                                                    contentDescription = null,
                                                    tint = StatusShelterYellow,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = strings.unverifiedOnlyFilter,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = StatusShelterBg,
                                                selectedLabelColor = StatusShelterYellow
                                            ),
                                            modifier = Modifier
                                                .height(30.dp)
                                                .testTag("unverified_filter_chip")
                                        )
                                        AnimalStatus.entries.forEach { st ->
                                            FilterChip(
                                                selected = filters.status == st,
                                                onClick = {
                                                    onStatusFilterChange(if (filters.status == st) null else st)
                                                },
                                                leadingIcon = {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(st.accentColor())
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        text = st.label(strings),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        maxLines = 1
                                                    )
                                                },
                                                modifier = Modifier
                                                    .height(30.dp)
                                                    .testTag("map_filter_${st.name.lowercase()}")
                                            )
                                        }
                                        mapDisplayTags.take(10).forEach { tag ->
                                            val selected = filters.selectedTag.equals(tag, ignoreCase = true)
                                            FilterChip(
                                                selected = selected,
                                                onClick = { onSelectedTagChange(tag) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Default.Tag,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        text = tag,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        maxLines = 1
                                                    )
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                ),
                                                modifier = Modifier
                                                    .height(30.dp)
                                                    .testTag("map_filter_tag_${tag.lowercase()}")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ActiveFilterSummaryBar(
                            filteredCount = animals.size,
                            totalCount = totalAnimalsCount,
                            filters = filters,
                            onClearFilters = onClearFilters,
                            showResetAction = !showEmptyFilterBanner,
                            compact = true
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showEmptyFilterBanner,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("map_empty_filter_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = strings.mapEmptyFilterHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onClearFilters,
                                modifier = Modifier.testTag("clear_filters_button")
                            ) {
                                Text(strings.resetFiltersAction)
                            }
                        }
                    }
                }

                // PawGuard v1 explicit "Search this area" button (shown after >=300m pan or zoom change in ALL mode)
                if (catalogMode == CatalogMode.ALL && showSearchAreaCta && onSearchPublicArea != null) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                lastSearchedLat = mapCenterLat
                                lastSearchedLon = mapCenterLon
                                lastSearchedZoom = currentZoom
                                showSearchAreaCta = false
                                onSearchPublicArea(
                                    mapCenterLat,
                                    mapCenterLon,
                                    estimateAreaRadiusMeters(currentZoom)
                                )
                            },
                            enabled = !areaSearchLoading && !inAreaSearchCooldown,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("map_search_area_btn")
                        ) {
                            if (areaSearchLoading) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = strings.searchThisArea,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Truncated area limit hint (when any geohash sub-query hit 50-doc limit)
                if (catalogMode == CatalogMode.ALL && isAreaTruncated) {
                    Surface(
                        color = StatusShelterBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StatusShelterYellow.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("map_limit_hint_banner")
                    ) {
                        Text(
                            text = strings.mapLimitHint,
                            style = MaterialTheme.typography.labelMedium,
                            color = StatusShelterYellow,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                // Empty state for "My team" tab when user's teams have no cards
                if (catalogMode == CatalogMode.MY_TEAM && !myTeamLoading && animals.isEmpty() && !filters.hasActiveFilters()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("my_team_empty_state")
                    ) {
                        Text(
                            text = strings.myTeamEmpty,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }

        // Collapsible Sorted Results Sheet (reflects active sort order on Map view)
        if (!isPendingUser && !isMovingPin && liveSelectedPin == null && animals.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 36.dp, end = if (userRole.canWrite()) 84.dp else 12.dp)
                    .fillMaxWidth()
                    .zIndex(3f)
                    .testTag("map_results_sheet")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { resultsSheetExpanded = !resultsSheetExpanded }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("map_results_sheet_toggle")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (resultsSheetExpanded) {
                                    "${strings.mapSortedResultsLabel} (${animals.size}) · ${filters.sortBy.label(strings)}"
                                } else {
                                    "${strings.mapSortedResultsLabel} (${animals.size})"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = if (resultsSheetExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                            contentDescription = strings.mapSortedResultsLabel,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (resultsSheetExpanded) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("map_results_sheet_list")
                        ) {
                            items(animals, key = { it.id }) { item ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            resultsSheetExpanded = false
                                            coLocatedPinIds = emptyList()
                                            selectedPinId = item.id
                                            mapCenterLat = item.safeLatitude()
                                            mapCenterLon = item.safeLongitude()
                                            fitZoom = 15
                                            currentZoom = 15
                                            cameraRequestNonce++
                                        }
                                        .testTag("map_result_item_${item.id}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = if (item.resolvedSpecies() == AnimalSpecies.CAT) "🐱" else "🐶",
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                                Text(
                                                    text = item.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                SterilizationStatusBadge(status = item.resolvedSterilizationStatus())
                                            }
                                            Text(
                                                text = item.formattedVolunteerLabel(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!item.createdByApprovedUser) {
                                                Spacer(Modifier.height(4.dp))
                                                UnverifiedSubmissionBadge()
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(item.resolvedStatus().accentColor())
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // FAB to drop a new animal pin (for Admins & Volunteers)
        if (userRole.canWrite() && !isMovingPin && (isPendingUser || liveSelectedPin == null)) {
            FloatingActionButton(
                onClick = { onAddAnimalAtLocation(mapCenterLat, mapCenterLon) },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("map_add_animal_fab")
            ) {
                Icon(
                    imageVector = Icons.Default.AddLocationAlt,
                    contentDescription = strings.addAnimal
                )
            }
        }

        // Selected Animal Preview Bottom Card
        AnimatedVisibility(
            visible = liveSelectedPin != null && !isMovingPin,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp)
                .zIndex(4f)
        ) {
            liveSelectedPin?.let { animal ->
                val canEditStatus = userRole.canWrite() &&
                    (animal.resolvedStatus() != AnimalStatus.PLACED || userRole == UserRole.ADMIN)

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("map_preview_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Base64PhotoBox(
                                base64 = animal.coverPhotoBase64,
                                contentDescription = animal.name,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                if (!animal.createdByApprovedUser) {
                                    UnverifiedSubmissionBadge()
                                    Spacer(Modifier.height(4.dp))
                                }
                                if (animal.urgentAdoption) {
                                    Text(
                                        text = strings.urgentBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = StatusStreetRed
                                    )
                                }
                                Text(
                                    text = animal.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${animal.resolvedSpecies().label(strings)} • ${animal.resolvedSex().label(strings)} • ${animal.age.ifBlank { "-" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocationOn,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = animal.locationLabel.ifBlank {
                                            String.format(Locale.US, "%.4f, %.4f", animal.latitude, animal.longitude)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (animal.createdByName.isNotBlank() || animal.createdByEmail.isNotBlank()) {
                                    Text(
                                        text = "${strings.reportedByLabel}: ${animal.formattedVolunteerLabel()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!animal.teamId.isNullOrBlank() || animal.isPrivate) {
                                    Spacer(Modifier.height(4.dp))
                                    TeamAndPrivateBadges(
                                        teamId = animal.teamId,
                                        isPrivate = animal.isPrivate,
                                        teamsMap = teamsMap,
                                        testTagPrefix = "map_preview"
                                    )
                                }
                                if (animal.resolvedStatus() == AnimalStatus.IN_SHELTER && animal.shelterName.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.testTag("map_preview_shelter")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Home,
                                            contentDescription = null,
                                            tint = StatusShelterYellow,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "${strings.shelterLabelPrefix}: ${animal.shelterName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StatusShelterYellow,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val spotIndex = liveCoLocatedAnimals.indexOfFirst { it.id == animal.id }
                                if (liveCoLocatedAnimals.size > 1 && spotIndex >= 0) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.testTag("map_spot_switcher")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        val prevIdx = (spotIndex - 1 + liveCoLocatedAnimals.size) % liveCoLocatedAnimals.size
                                                        selectedPinId = liveCoLocatedAnimals[prevIdx].id
                                                    }
                                                    .testTag("map_spot_prev_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.ChevronLeft,
                                                    contentDescription = "Previous pet at this location",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Text(
                                                text = "${spotIndex + 1}/${liveCoLocatedAnimals.size}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .padding(horizontal = 3.dp)
                                                    .testTag("map_spot_counter")
                                            )
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        val nextIdx = (spotIndex + 1) % liveCoLocatedAnimals.size
                                                        selectedPinId = liveCoLocatedAnimals[nextIdx].id
                                                    }
                                                    .testTag("map_spot_next_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.ChevronRight,
                                                    contentDescription = "Next pet at this location",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        selectedPinId = null
                                        coLocatedPinIds = emptyList()
                                    },
                                    modifier = Modifier.testTag("map_preview_close")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = strings.cancel)
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusDropdownPill(
                                    status = animal.resolvedStatus(),
                                    enabled = canEditStatus,
                                    onStatusSelected = { newSt ->
                                        if (newSt == AnimalStatus.IN_SHELTER && onUpdateAnimalStatusWithShelter != null) {
                                            pendingShelterAnimal = animal
                                        } else if (newSt == AnimalStatus.PLACED && onUpdateAnimalStatusWithAdopter != null) {
                                            pendingAdopterAnimal = animal
                                        } else if (newSt == AnimalStatus.IN_FOSTER && onUpdateAnimalStatusWithFoster != null) {
                                            pendingFosterAnimal = animal
                                        } else if (onUpdateAnimalStatusWithShelter != null) {
                                            onUpdateAnimalStatusWithShelter(animal, newSt, null)
                                        } else {
                                            onUpdateAnimalStatus(animal, newSt)
                                        }
                                    },
                                    testTag = "map_preview_status_dropdown"
                                )
                                SterilizationStatusBadge(status = animal.resolvedSterilizationStatus())
                            }
                            if (animal.tagNumber.isNotBlank()) {
                                Text(
                                    text = "${strings.tagPrefix}${animal.tagNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (animal.tags.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.testTag("map_preview_tags")
                            ) {
                                animal.tags.take(3).forEach { tag ->
                                    AnimalTagBadge(tag = tag)
                                }
                                if (animal.tags.size > 3) {
                                    AnimalTagBadge(tag = "+${animal.tags.size - 3}", emphasized = true)
                                }
                            }
                        }

                        if (canEditStatus) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    movingPinAnimal = animal
                                    movingPinLat = animal.safeLatitude()
                                    movingPinLon = animal.safeLongitude()
                                    mapCenterLat = animal.safeLatitude()
                                    mapCenterLon = animal.safeLongitude()
                                    fitZoom = 16
                                    currentZoom = 16
                                    cameraRequestNonce++
                                    hasInitialCenterResolved = true
                                    hasUserMovedMap = true
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("map_preview_move_pin_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EditLocationAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = strings.movePin,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val shared = onShareAnimal?.invoke(animal, strings)
                                        ?: shareUrgentAnimalIntent(context, animal, strings)
                                    if (!shared) {
                                        onShowMessage(strings.noAppToOpenError)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("map_preview_share_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = strings.shareUrgent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { onOpenAnimalDetail(animal) },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("map_preview_details_btn")
                            ) {
                                Text(
                                    text = strings.viewDetails,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Move Pin Confirmation Bottom Card
        AnimatedVisibility(
            visible = isMovingPin,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp)
                .zIndex(5f)
        ) {
            movingPinAnimal?.let { target ->
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("map_move_pin_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.EditLocationAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${strings.movePin}: ${target.name}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = String.format(Locale.US, "%.5f, %.5f", movingPinLat, movingPinLon),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("map_move_pin_coords")
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    movingPinAnimal = null
                                    selectedPinId = target.id
                                },
                                enabled = !isSavingPinLocation,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("map_move_pin_cancel_btn")
                            ) {
                                Text(
                                    text = strings.cancel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = {
                                    if (isSavingPinLocation) return@Button
                                    isSavingPinLocation = true
                                    if (onUpdateAnimalLocation != null) {
                                        onUpdateAnimalLocation(target, movingPinLat, movingPinLon) { success ->
                                            isSavingPinLocation = false
                                            if (success) {
                                                movingPinAnimal = null
                                                selectedPinId = target.id
                                                coLocatedPinIds = emptyList()
                                            }
                                        }
                                    } else {
                                        isSavingPinLocation = false
                                        movingPinAnimal = null
                                        selectedPinId = target.id
                                    }
                                },
                                enabled = !isSavingPinLocation,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .testTag("map_move_pin_save_btn")
                            ) {
                                if (isSavingPinLocation) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isSavingPinLocation) strings.saving else strings.savePinLocation,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showVolunteerSheet && !isPendingUser) {
        VolunteerFilterSheet(
            volunteers = availableVolunteers,
            totalAnimalsCount = totalAnimalsCount,
            selectedVolunteerUid = filters.selectedVolunteerUid,
            volunteerQuery = filters.volunteerQuery,
            onVolunteerQueryChange = onVolunteerQueryChange,
            onSelectVolunteer = onSelectVolunteer,
            onDismiss = { showVolunteerSheet = false }
        )
    }

    pendingShelterAnimal?.let { target ->
        ShelterNameDialog(
            initialShelterName = target.shelterName,
            onDismiss = { pendingShelterAnimal = null },
            onConfirm = { shelter ->
                pendingShelterAnimal = null
                onUpdateAnimalStatusWithShelter?.invoke(target, AnimalStatus.IN_SHELTER, shelter)
            }
        )
    }

    pendingAdopterAnimal?.let { target ->
        AdopterInfoDialog(
            initialName = target.adopterName,
            initialPhone = target.adopterPhone,
            initialAddress = target.adopterAddress,
            onDismiss = { pendingAdopterAnimal = null },
            onConfirm = { name, phone, address ->
                pendingAdopterAnimal = null
                onUpdateAnimalStatusWithAdopter?.invoke(target, AnimalStatus.PLACED, name, phone, address)
            }
        )
    }

    pendingFosterAnimal?.let { target ->
        FosterInfoDialog(
            initialName = target.fosterName,
            initialPhone = target.fosterPhone,
            initialAddress = target.fosterAddress,
            onDismiss = { pendingFosterAnimal = null },
            onConfirm = { name, phone, address ->
                pendingFosterAnimal = null
                onUpdateAnimalStatusWithFoster?.invoke(target, AnimalStatus.IN_FOSTER, name, phone, address)
            }
        )
    }
}
