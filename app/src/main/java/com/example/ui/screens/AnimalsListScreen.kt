package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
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
import com.example.ui.components.AnimalSexBadge
import com.example.ui.components.FosterInfoDialog
import com.example.ui.components.AnimalTagBadge
import com.example.ui.components.Base64PhotoBox
import com.example.ui.components.PendingApprovalBanner
import com.example.ui.components.SexFilterChips
import com.example.ui.components.ShelterNameDialog
import com.example.ui.components.StatusDropdownPill
import com.example.ui.components.SterilizationFilterRow
import com.example.ui.components.SterilizationStatusBadge
import com.example.ui.components.UnverifiedSubmissionBadge
import com.example.ui.components.VolunteerAndSortControlsRow
import com.example.ui.components.VolunteerFilterSheet
import com.example.ui.components.accentColor
import com.example.ui.components.formatAnimalAgeCompact
import com.example.ui.components.formatRecordShortDate
import com.example.ui.components.shareUrgentAnimalIntent
import com.example.ui.theme.StatusShelterBg
import com.example.ui.theme.StatusShelterYellow
import com.example.ui.theme.StatusStreetBg
import com.example.ui.theme.StatusStreetRed
import com.example.data.TeamBadgeInfo
import com.example.ui.components.CatalogModeTabs
import com.example.ui.components.TeamAndPrivateBadges
import com.example.viewmodel.AnimalFilters
import com.example.viewmodel.CatalogMode
import com.example.viewmodel.SearchScope
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimalsListScreen(
    animals: List<AnimalRecord>,
    totalAnimalsCount: Int,
    filters: AnimalFilters,
    userRole: UserRole,
    isExporting: Boolean,
    onSearchChange: (String) -> Unit,
    onStatusFilterChange: (AnimalStatus?) -> Unit,
    onSpeciesFilterChange: (AnimalSpecies?) -> Unit,
    onToggleUrgentOnly: () -> Unit,
    onUpdateAnimalStatus: (AnimalRecord, AnimalStatus) -> Unit,
    onOpenAnimalDetail: (AnimalRecord) -> Unit,
    onAddAnimal: () -> Unit,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit,
    onUpdateAnimalStatusWithShelter: ((AnimalRecord, AnimalStatus, String?) -> Unit)? = null,
    onShareAnimal: ((AnimalRecord, AppStrings) -> Boolean)? = null,
    availableTags: List<String> = emptyList(),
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
    userTeamIds: List<String> = emptyList(),
    teamsMap: Map<String, TeamBadgeInfo> = emptyMap(),
    catalogMode: CatalogMode = CatalogMode.ALL,
    onCatalogModeChange: (CatalogMode) -> Unit = {},
    myTeamLoading: Boolean = false
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var showExportMenu by remember { mutableStateOf(false) }
    var showVolunteerSheet by remember { mutableStateOf(false) }
    var pendingShelterAnimal by remember { mutableStateOf<AnimalRecord?>(null) }
    var pendingAdopterAnimal by remember { mutableStateOf<AnimalRecord?>(null) }
    var pendingFosterAnimal by remember { mutableStateOf<AnimalRecord?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        if (isPendingUser) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("pending_animals_empty_state")
            ) {
                PendingApprovalBanner()
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 24.dp)
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(R.drawable.img_empty_animals_1796036960946)
                            .crossfade(true)
                            .build(),
                        contentDescription = strings.pendingEmptyListTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 210.dp, height = 156.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = strings.pendingEmptyListTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = strings.pendingEmptyListSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = onAddAnimal,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("pending_submit_pet_cta")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.pendingSubmitPetCta, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
        Column(modifier = Modifier.fillMaxSize()) {
            CatalogModeTabs(
                catalogMode = catalogMode,
                onSelectMode = onCatalogModeChange,
                visible = userTeamIds.isNotEmpty(),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
            )
            // Search bar + Export button row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp)
            ) {
                OutlinedTextField(
                    value = filters.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text(strings.searchPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (filters.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = strings.cancel)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("animals_search_input")
                )

                Box {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = !isExporting) { showExportMenu = true }
                            .testTag("animals_export_menu_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isExporting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = strings.exportReport,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = showExportMenu,
                        onDismissRequest = { showExportMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(strings.exportPdf) },
                            onClick = {
                                showExportMenu = false
                                onExportPdf()
                            },
                            modifier = Modifier.testTag("export_pdf_option")
                        )
                        DropdownMenuItem(
                            text = { Text(strings.exportCsv) },
                            onClick = {
                                showExportMenu = false
                                onExportCsv()
                            },
                            modifier = Modifier.testTag("export_csv_option")
                        )
                    }
                }
            }

            // Strip 1: Volunteer Picker + My Pets + Sort + 4-way Sterilization Filter
            VolunteerAndSortControlsRow(
                filters = filters,
                availableVolunteers = availableVolunteers,
                onOpenVolunteerPicker = { showVolunteerSheet = true },
                onToggleMyPetsOnly = onToggleMyPetsOnly,
                onSortChange = onSortChange,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                com.example.ui.components.SterilizationFilterChips(
                    selectedStatus = filters.sterilizationStatus,
                    onSelectStatus = onSterilizationFilterChange
                )
            }

            // Strip 2: Status + Search Scope + Popular Tags
            val displayTags = remember(availableTags, filters.selectedTag) {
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
                    .padding(horizontal = 16.dp)
            ) {
                FilterChip(
                    selected = filters.status == null,
                    onClick = { onStatusFilterChange(null) },
                    label = { Text("${strings.statusAll} ($totalAnimalsCount)") },
                    modifier = Modifier.testTag("list_filter_status_all")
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
                        modifier = Modifier.testTag("list_filter_${st.name.lowercase()}")
                    )
                }
                SearchScope.entries.forEach { scopeOption ->
                    FilterChip(
                        selected = filters.searchScope == scopeOption,
                        onClick = { onSearchScopeChange(scopeOption) },
                        label = {
                            Text(
                                text = scopeOption.label(strings),
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("list_search_scope_${scopeOption.name.lowercase()}")
                    )
                }
                displayTags.take(12).forEach { tag ->
                    val isSelected = filters.selectedTag.equals(tag, ignoreCase = true)
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectedTagChange(tag) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Tag,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        label = { Text(tag, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("list_filter_tag_${tag.lowercase()}")
                    )
                }
            }

            // Strip 3: Urgent + Unverified + Species filter chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
            ) {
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
                FilterChip(
                    selected = filters.unverifiedOnly,
                    onClick = onToggleUnverifiedOnly,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = StatusShelterYellow,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(strings.unverifiedOnlyFilter) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StatusShelterBg,
                        selectedLabelColor = StatusShelterYellow
                    ),
                    modifier = Modifier.testTag("unverified_filter_chip")
                )
                AnimalSpecies.entries.forEach { sp ->
                    FilterChip(
                        selected = filters.species == sp,
                        onClick = {
                            onSpeciesFilterChange(if (filters.species == sp) null else sp)
                        },
                        label = { Text(sp.label(strings)) },
                        modifier = Modifier.testTag("list_filter_species_${sp.name.lowercase()}")
                    )
                }
                SexFilterChips(
                    selectedSex = filters.sex,
                    onSelectSex = onSexFilterChange
                )
            }

            // Synchronized result count + Reset Filters CTA
            ActiveFilterSummaryBar(
                filteredCount = animals.size,
                totalCount = totalAnimalsCount,
                filters = filters,
                onClearFilters = onClearFilters,
                showResetAction = !(animals.isEmpty() && totalAnimalsCount > 0 && filters.hasActiveFilters()),
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            if (animals.isEmpty()) {
                val isMyTeamEmpty = catalogMode == CatalogMode.MY_TEAM && !myTeamLoading && !filters.hasActiveFilters()
                val isFilteredEmpty = !isMyTeamEmpty && totalAnimalsCount > 0 && filters.hasActiveFilters()
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .testTag(if (isMyTeamEmpty) "my_team_empty_state" else "animals_empty_state")
                ) {
                    if (isMyTeamEmpty) {
                        Text(
                            text = strings.myTeamEmpty,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        if (!isFilteredEmpty) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(R.drawable.img_empty_animals_1796036960946)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = strings.noAnimalsTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 220.dp, height = 165.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                            Spacer(Modifier.height(16.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                        Text(
                            text = if (isFilteredEmpty) strings.noSearchResultsTitle else strings.noAnimalsTitle,
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isFilteredEmpty) strings.noSearchResultsSubtitle else strings.noAnimalsSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (isFilteredEmpty) {
                            Spacer(Modifier.height(16.dp))
                            FilledTonalButton(
                                onClick = onClearFilters,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("clear_filters_button")
                            ) {
                                Text(strings.clearFilters)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("animals_lazy_list")
                ) {
                    items(animals, key = { it.id }) { animal ->
                        val canEditStatus = userRole.canWrite() &&
                            (animal.resolvedStatus() != AnimalStatus.PLACED || userRole == UserRole.ADMIN)
                        AnimalDirectoryCard(
                            animal = animal,
                            teamsMap = teamsMap,
                            canEditStatus = canEditStatus,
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
                            onShareClick = {
                                onShareAnimal?.invoke(animal, strings)
                                    ?: shareUrgentAnimalIntent(context, animal, strings)
                            },
                            onClick = { onOpenAnimalDetail(animal) }
                        )
                    }
                }
            }
        }
        }

        if (userRole.canWrite()) {
            FloatingActionButton(
                onClick = onAddAnimal,
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("list_add_animal_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = strings.addAnimal)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimalDirectoryCard(
    animal: AnimalRecord,
    teamsMap: Map<String, TeamBadgeInfo> = emptyMap(),
    canEditStatus: Boolean,
    onStatusSelected: (AnimalStatus) -> Unit,
    onShareClick: () -> Unit,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val status = animal.resolvedStatus()

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (animal.urgentAdoption) 1.5.dp else 1.dp,
            color = if (animal.urgentAdoption) StatusStreetRed.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("animal_card_${animal.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                Base64PhotoBox(
                    base64 = animal.coverPhotoBase64,
                    contentDescription = animal.name,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = animal.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onShareClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("animal_card_share_${animal.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = strings.shareUrgent,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    val formattedAge = formatAnimalAgeCompact(animal.age, strings.ageYearShort)
                    Text(
                        text = if (formattedAge.isNotEmpty()) {
                            "${animal.resolvedSpecies().label(strings)} $formattedAge"
                        } else {
                            animal.resolvedSpecies().label(strings)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("animal_card_species_age_${animal.id}")
                    )

                    if (animal.tagNumber.isNotBlank()) {
                        Text(
                            text = "${strings.tagPrefix}${animal.tagNumber}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(Modifier.height(4.dp))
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
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (status == AnimalStatus.IN_SHELTER && animal.shelterName.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.testTag("animal_card_shelter_${animal.id}")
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
            }

            if (!animal.createdByApprovedUser) {
                Spacer(Modifier.height(8.dp))
                UnverifiedSubmissionBadge()
            }

            if (!animal.teamId.isNullOrBlank() || animal.isPrivate) {
                Spacer(Modifier.height(8.dp))
                TeamAndPrivateBadges(
                    teamId = animal.teamId,
                    isPrivate = animal.isPrivate,
                    teamsMap = teamsMap,
                    testTagPrefix = "animal_card_${animal.id}"
                )
            }

            if (animal.urgentAdoption) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = StatusStreetBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = StatusStreetRed,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = animal.urgentReason.ifBlank { strings.urgentBadge },
                            style = MaterialTheme.typography.labelMedium,
                            color = StatusStreetRed,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (animal.tags.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("animal_card_tags_${animal.id}")
                ) {
                    animal.tags.take(3).forEach { tag ->
                        AnimalTagBadge(tag = tag)
                    }
                    if (animal.tags.size > 3) {
                        AnimalTagBadge(tag = "+${animal.tags.size - 3}", emphasized = true)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Bottom row: Status Dropdown + Sex & Sterilization Badges + Media/Medical badges
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    StatusDropdownPill(
                        status = status,
                        enabled = canEditStatus,
                        onStatusSelected = onStatusSelected,
                        modifier = Modifier.align(Alignment.CenterVertically),
                        testTag = "card_status_dropdown_${animal.id}"
                    )
                    AnimalSexBadge(
                        sex = animal.resolvedSex(),
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    SterilizationStatusBadge(
                        status = animal.resolvedSterilizationStatus(),
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }

                Spacer(Modifier.width(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (animal.photoCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = animal.photoCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (animal.videoCount > 0 || !animal.videoLink.isNullOrBlank()) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = strings.videosTitle,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    if (!animal.medicalCardName.isNullOrBlank()) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = strings.medicalCardTitle,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Subtle date footer showing latest update or creation date
            val isUpdated = animal.updateHistory.isNotEmpty() ||
                (animal.updatedAt != null && animal.createdAt != null &&
                    animal.updatedAt.seconds != animal.createdAt.seconds)
            val dateLabel = formatRecordShortDate(
                timestamp = if (isUpdated) animal.updatedAt else (animal.createdAt ?: animal.updatedAt),
                language = strings.language
            )
            if (dateLabel != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.testTag("animal_card_date_${animal.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "${if (isUpdated) strings.cardDateUpdatedPrefix else strings.cardDateAddedPrefix}: $dateLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Volunteer attribution ("Reported by Name (email)")
            if (animal.createdByName.isNotBlank() || animal.createdByEmail.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${strings.reportedByLabel}: ${animal.formattedVolunteerLabel()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("animal_card_volunteer_${animal.id}")
                )
            }
        }
    }
}
