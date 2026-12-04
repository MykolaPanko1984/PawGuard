package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.LocationFetcher
import com.example.localization.AppStrings
import com.example.localization.LocalAppStrings
import com.example.model.AnimalRecord
import com.example.model.AnimalStatus
import com.example.model.UserRole
import com.example.ui.components.AnimalTagBadge
import com.example.ui.components.Base64PhotoBox
import com.example.ui.components.InteractiveRescueMap
import com.example.ui.components.PendingApprovalBanner
import com.example.ui.components.ShelterNameDialog
import com.example.ui.components.StatusDropdownPill
import com.example.ui.components.accentColor
import com.example.ui.components.shareUrgentAnimalIntent
import com.example.ui.theme.StatusShelterYellow
import com.example.ui.theme.StatusStreetBg
import com.example.ui.theme.StatusStreetRed
import com.example.viewmodel.AnimalFilters
import com.example.viewmodel.SearchScope
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.delay
import java.util.Locale

private const val MAP_CENTER_PREFERENCES = "map_center_preferences"
private const val MAP_CENTER_LATITUDE_KEY = "last_latitude"
private const val MAP_CENTER_LONGITUDE_KEY = "last_longitude"
private const val DEFAULT_MAP_LATITUDE = 50.4501
private const val DEFAULT_MAP_LONGITUDE = 30.5234

internal fun resolveInitialMapCenter(
    savedCenter: Pair<Double, Double>?,
    animalCenter: Pair<Double, Double>?
): Pair<Double, Double> {
    if (savedCenter != null && isValidMapCenter(savedCenter.first, savedCenter.second)) {
        return savedCenter
    }
    if (animalCenter != null && isValidMapCenter(animalCenter.first, animalCenter.second)) {
        return animalCenter
    }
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
    isPendingUser: Boolean = false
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
        savedCenter = savedMapCenter,
        animalCenter = animals.firstOrNull()?.let { it.latitude to it.longitude }
    )

    var selectedPinId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingShelterAnimal by remember { mutableStateOf<AnimalRecord?>(null) }
    var mapCenterLat by rememberSaveable { mutableDoubleStateOf(initialMapCenter.first) }
    var mapCenterLon by rememberSaveable { mutableDoubleStateOf(initialMapCenter.second) }
    var hasInitialCenterResolved by rememberSaveable {
        mutableStateOf(savedMapCenter != null || animals.isNotEmpty())
    }
    var hasUserMovedMap by remember { mutableStateOf(false) }

    // Keep selectedPin fresh when Firestore updates
    val liveSelectedPin = selectedPinId?.let { id ->
        animals.firstOrNull { it.id == id }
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
            hasInitialCenterResolved = true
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
        try {
            fusedLocationClient.lastLocation
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        applyLocation(loc.latitude, loc.longitude)
                    } else {
                        val tokenSource = CancellationTokenSource()
                        try {
                            fusedLocationClient.getCurrentLocation(
                                Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                                tokenSource.token
                            ).addOnSuccessListener { fresh ->
                                if (fresh != null) {
                                    applyLocation(fresh.latitude, fresh.longitude)
                                } else {
                                    showUnavailableIfNeeded()
                                }
                            }.addOnFailureListener {
                                showUnavailableIfNeeded()
                            }
                        } catch (_: SecurityException) {
                            showUnavailableIfNeeded()
                        }
                    }
                }
                .addOnFailureListener {
                    showUnavailableIfNeeded()
                }
        } catch (_: SecurityException) {
            showUnavailableIfNeeded()
        }
    }

    LaunchedEffect(Unit) {
        val hasLocationPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasLocationPermission) {
            fetchFreshLocation(showUnavailable = false, onlyIfMapUnchanged = true)
        }
    }

    val firstAnimalCenter = animals.firstOrNull()?.let { it.latitude to it.longitude }
    LaunchedEffect(firstAnimalCenter, hasInitialCenterResolved) {
        if (!hasInitialCenterResolved && firstAnimalCenter != null) {
            val fallbackCenter = resolveInitialMapCenter(null, firstAnimalCenter)
            mapCenterLat = fallbackCenter.first
            mapCenterLon = fallbackCenter.second
            hasInitialCenterResolved = true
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

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            fetchFreshLocation()
        } else {
            onShowMessage(strings.locationPermissionDenied)
        }
    }

    fun requestGpsCenter() {
        hasUserMovedMap = true
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            fetchFreshLocation()
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        InteractiveRescueMap(
            animals = if (isPendingUser) emptyList() else animals,
            selectedAnimalId = if (isPendingUser) null else liveSelectedPin?.id,
            centerLat = mapCenterLat,
            centerLon = mapCenterLon,
            onAnimalPinClick = { animal ->
                if (!isPendingUser) {
                    selectedPinId = animal.id
                    mapCenterLat = animal.latitude
                    mapCenterLon = animal.longitude
                    hasInitialCenterResolved = true
                    hasUserMovedMap = true
                }
            },
            onMapTap = { lat, lon ->
                if (isPendingUser && userRole.canWrite()) {
                    mapCenterLat = lat
                    mapCenterLon = lon
                    hasInitialCenterResolved = true
                    hasUserMovedMap = true
                    onAddAnimalAtLocation(lat, lon)
                } else {
                    selectedPinId = null
                }
            },
            onRequestMyLocation = { requestGpsCenter() },
            onMapCenterChange = { lat, lon ->
                mapCenterLat = lat
                mapCenterLon = lon
                hasInitialCenterResolved = true
                hasUserMovedMap = true
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top floating unified search + filter overlay (or Pending Approval banner)
        if (isPendingUser) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                PendingApprovalBanner(subtitle = strings.pendingEmptyMapSubtitle)
            }
        } else {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    OutlinedTextField(
                        value = filters.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = {
                            Text(
                                text = strings.mapSearchPlaceholder,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        trailingIcon = {
                            if (filters.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchChange("") },
                                    modifier = Modifier.testTag("map_search_clear_btn")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = strings.cancel)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("map_search_input")
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        FilterChip(
                            selected = filters.status == null,
                            onClick = { onStatusFilterChange(null) },
                            label = { Text("${strings.statusAll} (${animals.size})") },
                            modifier = Modifier.testTag("map_filter_all")
                        )
                        FilterChip(
                            selected = filters.urgentOnly,
                            onClick = onToggleUrgentOnly,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = StatusStreetRed,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(strings.urgentOnly) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StatusStreetBg,
                                selectedLabelColor = StatusStreetRed
                            ),
                            modifier = Modifier.testTag("urgent_filter_chip")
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
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(st.accentColor())
                                    )
                                },
                                label = { Text(st.label(strings)) },
                                modifier = Modifier.testTag("map_filter_${st.name.lowercase()}")
                            )
                        }
                    }

                    // Search Scope + popular tag chips row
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
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        SearchScope.entries.forEach { scopeOption ->
                            FilterChip(
                                selected = filters.searchScope == scopeOption,
                                onClick = { onSearchScopeChange(scopeOption) },
                                label = {
                                    Text(
                                        text = scopeOption.label(strings),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("map_search_scope_${scopeOption.name.lowercase()}")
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
                                        modifier = Modifier.size(13.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("map_filter_tag_${tag.lowercase()}")
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = animals.isEmpty() && totalAnimalsCount > 0 && filters.hasActiveFilters(),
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
                            text = strings.mapNoMatchesLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onClearFilters,
                            modifier = Modifier.testTag("clear_filters_button")
                        ) {
                            Text(strings.clearFilters)
                        }
                    }
                }
            }
        }
        }

        // FAB to drop a new animal pin (for Admins & Volunteers)
        if (userRole.canWrite() && (isPendingUser || liveSelectedPin == null)) {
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
            visible = liveSelectedPin != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp)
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
                            IconButton(
                                onClick = { selectedPinId = null },
                                modifier = Modifier.testTag("map_preview_close")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = strings.cancel)
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            StatusDropdownPill(
                                status = animal.resolvedStatus(),
                                enabled = canEditStatus,
                                onStatusSelected = { newSt ->
                                    if (newSt == AnimalStatus.IN_SHELTER && onUpdateAnimalStatusWithShelter != null) {
                                        pendingShelterAnimal = animal
                                    } else if (onUpdateAnimalStatusWithShelter != null) {
                                        onUpdateAnimalStatusWithShelter(animal, newSt, null)
                                    } else {
                                        onUpdateAnimalStatus(animal, newSt)
                                    }
                                },
                                testTag = "map_preview_status_dropdown"
                            )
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

                        Spacer(Modifier.height(12.dp))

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
}
