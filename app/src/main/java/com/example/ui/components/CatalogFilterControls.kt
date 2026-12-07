package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.localization.LocalAppStrings
import com.example.model.AnimalSex
import com.example.model.AnimalSortOption
import com.example.model.SterilizationStatus
import com.example.model.VolunteerOption
import com.example.ui.theme.SexFemaleBg
import com.example.ui.theme.SexFemaleRose
import com.example.ui.theme.SexMaleBg
import com.example.ui.theme.SexMaleBlue
import com.example.ui.theme.StatusPlacedBg
import com.example.ui.theme.StatusPlacedGreen
import com.example.ui.theme.StatusShelterBg
import com.example.ui.theme.StatusShelterYellow
import com.example.viewmodel.AnimalFilters

/**
 * Shared Volunteer Picker trigger + "My Pets" toggle + Sort selector row
 * used across both AnimalsListScreen and RescueMapScreen.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun VolunteerAndSortControlsRow(
    filters: AnimalFilters,
    availableVolunteers: List<VolunteerOption>,
    onOpenVolunteerPicker: () -> Unit,
    onToggleMyPetsOnly: () -> Unit,
    onSortChange: (AnimalSortOption) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    trailingContent: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}
) {
    val strings = LocalAppStrings.current
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val selectedVolunteer = remember(availableVolunteers, filters.selectedVolunteerUid) {
        filters.selectedVolunteerUid?.let { uid ->
            availableVolunteers.firstOrNull { it.uid == uid }
        }
    }
    val volunteerSelected = selectedVolunteer != null || filters.volunteerQuery.isNotBlank()
    val volunteerLabel = when {
        selectedVolunteer != null -> selectedVolunteer.formattedLabel
        filters.volunteerQuery.isNotBlank() -> "${strings.volunteerFilterLabel}: ${filters.volunteerQuery.trim()}"
        else -> strings.volunteerFilterLabel
    }

    val chipHeightModifier = if (compact) Modifier.height(30.dp) else Modifier
    val chipTextStyle = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge
    val iconSize = if (compact) 14.dp else 16.dp

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        FilterChip(
            selected = volunteerSelected,
            onClick = onOpenVolunteerPicker,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize)
                )
            },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize)
                )
            },
            label = {
                Text(
                    text = volunteerLabel,
                    style = chipTextStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = if (compact) 140.dp else 180.dp)
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            modifier = chipHeightModifier.testTag("volunteer_filter_button")
        )

        FilterChip(
            selected = filters.myPetsOnly,
            onClick = onToggleMyPetsOnly,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    modifier = Modifier.size(if (compact) 13.dp else 15.dp)
                )
            },
            label = {
                Text(
                    text = strings.myPetsToggle,
                    style = chipTextStyle,
                    maxLines = 1
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = chipHeightModifier.testTag("my_pets_filter_chip")
        )

        Box {
            FilterChip(
                selected = filters.sortBy != AnimalSortOption.NEWEST,
                onClick = { sortMenuExpanded = true },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = null,
                        modifier = Modifier.size(iconSize)
                    )
                },
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.size(iconSize)
                    )
                },
                label = {
                    Text(
                        text = filters.sortBy.label(strings),
                        style = chipTextStyle,
                        maxLines = 1
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                modifier = chipHeightModifier.testTag("sort_dropdown_button")
            )

            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false },
                modifier = Modifier.semantics { testTagsAsResourceId = true }
            ) {
                AnimalSortOption.entries.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = option.label(strings),
                                fontWeight = if (filters.sortBy == option) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        trailingIcon = if (filters.sortBy == option) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        onClick = {
                            sortMenuExpanded = false
                            onSortChange(option)
                        },
                        modifier = Modifier.testTag("sort_option_${option.wireValue}")
                    )
                }
            }
        }

        trailingContent()
    }
}

/**
 * 4-option Sterilization filter chips: All / Sterilized / Not Sterilized / Unknown.
 */
@Composable
fun SterilizationFilterChips(
    selectedStatus: SterilizationStatus?,
    onSelectStatus: (SterilizationStatus?) -> Unit,
    compact: Boolean = false
) {
    val strings = LocalAppStrings.current
    val chipHeightModifier = if (compact) Modifier.height(30.dp) else Modifier
    val chipTextStyle = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge

    FilterChip(
        selected = selectedStatus == null,
        onClick = { onSelectStatus(null) },
        label = { Text(text = strings.sterilizationAll, style = chipTextStyle, maxLines = 1) },
        modifier = chipHeightModifier.testTag("sterilization_filter_all")
    )
    SterilizationStatus.entries.forEach { option ->
        val (container, content) = when (option) {
            SterilizationStatus.STERILIZED -> StatusPlacedBg to StatusPlacedGreen
            SterilizationStatus.NOT_STERILIZED -> StatusShelterBg to StatusShelterYellow
            SterilizationStatus.UNKNOWN ->
                MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        }
        FilterChip(
            selected = selectedStatus == option,
            onClick = { onSelectStatus(if (selectedStatus == option) null else option) },
            label = { Text(text = option.label(strings), style = chipTextStyle, maxLines = 1) },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = container,
                selectedLabelColor = content
            ),
            modifier = chipHeightModifier.testTag("sterilization_filter_${option.wireValue}")
        )
    }
}

/**
 * Toggleable Sex filter chips: Male / Female / Unknown (tap active chip to clear back to All).
 */
@Composable
fun SexFilterChips(
    selectedSex: AnimalSex?,
    onSelectSex: (AnimalSex?) -> Unit,
    compact: Boolean = false
) {
    val strings = LocalAppStrings.current
    val chipHeightModifier = if (compact) Modifier.height(30.dp) else Modifier
    val chipTextStyle = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge

    AnimalSex.entries.forEach { option ->
        val (container, content) = when (option) {
            AnimalSex.MALE -> SexMaleBg to SexMaleBlue
            AnimalSex.FEMALE -> SexFemaleBg to SexFemaleRose
            AnimalSex.UNKNOWN ->
                MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        }
        val prefix = when (option) {
            AnimalSex.MALE -> "♂ "
            AnimalSex.FEMALE -> "♀ "
            AnimalSex.UNKNOWN -> ""
        }
        FilterChip(
            selected = selectedSex == option,
            onClick = { onSelectSex(if (selectedSex == option) null else option) },
            label = { Text(text = "$prefix${option.label(strings)}", style = chipTextStyle, maxLines = 1) },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = container,
                selectedLabelColor = content
            ),
            modifier = chipHeightModifier.testTag("sex_filter_${option.name.lowercase()}")
        )
    }
}

/**
 * 4-option Sterilization filter strip: All / Sterilized / Not Sterilized / Unknown.
 */
@Composable
fun SterilizationFilterRow(
    selectedStatus: SterilizationStatus?,
    onSelectStatus: (SterilizationStatus?) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        SterilizationFilterChips(
            selectedStatus = selectedStatus,
            onSelectStatus = onSelectStatus
        )
    }
}

/**
 * Synchronized result counter ("Showing X of Y") and one-tap Reset Filters CTA.
 */
@Composable
fun ActiveFilterSummaryBar(
    filteredCount: Int,
    totalCount: Int,
    filters: AnimalFilters,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
    showResetAction: Boolean = true,
    compact: Boolean = false
) {
    val strings = LocalAppStrings.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = "${strings.showingResultsPrefix} $filteredCount ${strings.showingResultsOf} $totalCount",
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("filter_results_count")
        )

        if (showResetAction && filters.hasActiveFilters()) {
            if (compact) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .clickable(onClick = onClearFilters)
                        .testTag("clear_filters_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = strings.resetFiltersAction,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            } else {
                TextButton(
                    onClick = onClearFilters,
                    modifier = Modifier.testTag("clear_filters_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(strings.resetFiltersAction)
                }
            }
        }
    }
}

/**
 * Searchable bottom sheet listing unique volunteers formatted as "Name (email)" with pet counts.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun VolunteerFilterSheet(
    volunteers: List<VolunteerOption>,
    totalAnimalsCount: Int,
    selectedVolunteerUid: String?,
    volunteerQuery: String,
    onVolunteerQueryChange: (String) -> Unit,
    onSelectVolunteer: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val filteredVolunteers = remember(volunteers, volunteerQuery) {
        val q = volunteerQuery.trim().lowercase()
        if (q.isEmpty()) {
            volunteers
        } else {
            volunteers.filter { v ->
                v.displayName.lowercase().contains(q) ||
                    v.email.lowercase().contains(q) ||
                    v.formattedLabel.lowercase().contains(q)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.semantics { testTagsAsResourceId = true }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("volunteer_picker_sheet")
        ) {
            Text(
                text = strings.volunteerFilterLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = volunteerQuery,
                onValueChange = onVolunteerQueryChange,
                placeholder = {
                    Text(
                        text = strings.volunteerSearchPlaceholder,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (volunteerQuery.isNotEmpty()) {
                        IconButton(onClick = { onVolunteerQueryChange("") }) {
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
                    .testTag("volunteer_search_input")
            )

            Spacer(Modifier.height(10.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
            ) {
                item(key = "all_volunteers") {
                    val isAllSelected = selectedVolunteerUid == null && volunteerQuery.isBlank()
                    Surface(
                        color = if (isAllSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectVolunteer(null)
                                onDismiss()
                            }
                            .testTag("volunteer_option_all")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = strings.allVolunteersOption,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isAllSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isAllSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = totalAnimalsCount.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (filteredVolunteers.isEmpty()) {
                    item(key = "no_volunteers") {
                        Text(
                            text = strings.noVolunteersFound,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp)
                        )
                    }
                } else {
                    items(filteredVolunteers, key = { it.uid }) { volunteer ->
                        val isSelected = selectedVolunteerUid == volunteer.uid
                        Surface(
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp),
                            tonalElevation = if (isSelected) 0.dp else 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectVolunteer(volunteer.uid)
                                    onDismiss()
                                }
                                .testTag("volunteer_option_${volunteer.uid}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = volunteer.formattedLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = volunteer.petCount.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
