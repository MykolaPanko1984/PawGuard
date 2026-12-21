package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Vaccines
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.localization.AppStrings
import com.example.localization.LocalAppStrings
import com.example.model.AnimalMedia
import com.example.model.AnimalRecord
import com.example.model.AnimalStatus
import com.example.model.FullScreenMediaPage
import com.example.model.MediaType
import com.example.model.RecordTimelineKind
import com.example.model.RecordTimelineNode
import com.example.model.UserRole
import com.example.model.buildRecordTimeline
import com.example.ui.components.AdopterInfoDialog
import com.example.ui.components.Base64PhotoBox
import com.example.ui.components.FosterInfoDialog
import com.example.ui.components.FullScreenMediaViewer
import com.example.ui.components.InteractiveRescueMap
import com.example.ui.components.ShelterNameDialog
import com.example.ui.components.StatusDropdownPill
import com.example.ui.components.SterilizationStatusBadge
import com.example.ui.components.UnverifiedSubmissionBadge
import com.example.ui.components.formatRecordDateTime
import com.example.ui.components.isValidWebUrl
import com.example.ui.components.openInExternalMaps
import com.example.ui.components.shareUrgentAnimalIntent
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.example.data.TeamBadgeInfo
import com.example.ui.components.InfoTooltipIconButton
import com.example.ui.components.TeamAndPrivateBadges
import com.example.ui.theme.StatusShelterBg
import com.example.ui.theme.StatusShelterYellow
import com.example.ui.theme.StatusStreetBg
import com.example.ui.theme.StatusStreetRed
import com.example.ui.theme.adopterSectionColors
import com.example.ui.theme.fosterSectionColors
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun AnimalDetailScreen(
    animal: AnimalRecord,
    mediaItems: List<AnimalMedia>,
    userRole: UserRole,
    currentUserId: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStatusChange: (AnimalStatus) -> Unit,
    onShowMessage: (String) -> Unit = {},
    onStatusWithShelterChange: ((AnimalStatus, String?) -> Unit)? = null,
    onStatusWithAdopterChange: ((AnimalStatus, String?, String?, String?) -> Unit)? = null,
    onStatusWithFosterChange: ((AnimalStatus, String?, String?, String?) -> Unit)? = null,
    onShareAnimal: ((AnimalRecord, AppStrings) -> Boolean)? = null,
    onTagClick: ((String) -> Unit)? = null,
    snackbarHostState: SnackbarHostState? = null,
    userTeamIds: List<String> = emptyList(),
    teamsMap: Map<String, TeamBadgeInfo> = emptyMap(),
    onClaimToTeam: ((String) -> Unit)? = null,
    onReleaseFromTeam: (() -> Unit)? = null,
    onMarkDuplicate: (() -> Unit)? = null
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showShelterDialog by remember { mutableStateOf(false) }
    var showAdopterDialog by remember { mutableStateOf(false) }
    var showFosterDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showClaimTeamDialog by remember { mutableStateOf(false) }
    var showDuplicateConfirmDialog by remember { mutableStateOf(false) }
    var playingVideoPath by remember { mutableStateOf<String?>(null) }
    var viewerPages by remember { mutableStateOf<List<FullScreenMediaPage>?>(null) }
    var viewerInitialIndex by remember { mutableStateOf(0) }

    val userActiveTeams = remember(userTeamIds, teamsMap, userRole) {
        if (userRole == UserRole.ADMIN) {
            val activeFromDir = teamsMap.values.filter { it.isActive }
            val fallbackOwn = if (teamsMap.isEmpty()) {
                userTeamIds.map { id -> TeamBadgeInfo(id = id, name = id, isActive = true) }
            } else {
                emptyList()
            }
            (activeFromDir + fallbackOwn)
                .distinctBy { it.id }
                .sortedBy { it.name.lowercase(Locale.ROOT) }
        } else {
            userTeamIds.mapNotNull { id ->
                val info = teamsMap[id]
                when {
                    info != null -> info.takeIf { it.isActive }
                    teamsMap.isEmpty() -> TeamBadgeInfo(id = id, name = id, isActive = true)
                    else -> null
                }
            }.sortedBy { it.name.lowercase(Locale.ROOT) }
        }
    }
    val canEdit = userRole.canWrite() &&
        (animal.resolvedStatus() != AnimalStatus.PLACED || userRole == UserRole.ADMIN)
    // Physical deletion is strictly admin-only per v1 Firestore rules; volunteers use Mark as duplicate.
    val canDelete = userRole == UserRole.ADMIN
    val canClaimToTeam = !animal.isArchived &&
        animal.teamId.isNullOrBlank() &&
        userRole.canWrite() &&
        userActiveTeams.isNotEmpty() &&
        onClaimToTeam != null
    val canReleaseFromTeam = !animal.isArchived &&
        !animal.teamId.isNullOrBlank() &&
        onReleaseFromTeam != null &&
        (userRole == UserRole.ADMIN || (userRole.canWrite() && animal.teamId in userTeamIds))
    val canMarkDuplicate = !animal.isArchived && canEdit && onMarkDuplicate != null
    val showOverflowButton = canReleaseFromTeam || canMarkDuplicate

    val photos = remember(mediaItems, animal.coverPhotoBase64) {
        val fromSub = mediaItems.filter { it.resolvedMediaType() == MediaType.PHOTO }
        if (fromSub.isNotEmpty()) fromSub
        else if (!animal.coverPhotoBase64.isNullOrBlank()) {
            listOf(
                AnimalMedia(
                    id = "cover",
                    animalId = animal.id,
                    mediaType = MediaType.PHOTO.name,
                    fileName = "cover.jpg",
                    dataBase64 = animal.coverPhotoBase64
                )
            )
        } else emptyList()
    }
    val videos = remember(mediaItems) {
        mediaItems.filter { it.resolvedMediaType() == MediaType.VIDEO }
    }
    val medicalDocs = remember(mediaItems) {
        mediaItems
            .filter { it.resolvedMediaType() == MediaType.MEDICAL_CARD }
            .sortedWith(compareBy<AnimalMedia> { it.createdAt?.seconds ?: 0L }.thenBy { it.id })
    }

    Scaffold(
        modifier = Modifier.testTag("animal_detail_view"),
        snackbarHost = { snackbarHostState?.let { SnackbarHost(it) } },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = animal.name,
                        maxLines = 1,
                        modifier = Modifier.testTag("detail_animal_name")
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.cancel)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val shared = onShareAnimal?.invoke(animal, strings)
                                ?: shareUrgentAnimalIntent(context, animal, strings)
                            if (!shared) {
                                onShowMessage(strings.noAppToOpenError)
                            } else if (animal.isPrivate) {
                                onShowMessage(strings.privateShareToast)
                            }
                        },
                        modifier = Modifier.testTag("detail_share_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = strings.shareUrgent)
                    }
                    if (canEdit) {
                        IconButton(onClick = onEdit, modifier = Modifier.testTag("detail_edit_button")) {
                            Icon(Icons.Default.Edit, contentDescription = strings.editAnimal)
                        }
                    }
                    if (canDelete) {
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier.testTag("detail_delete_button")
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = strings.deleteAnimal,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    if (showOverflowButton) {
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.testTag("detail_more_menu_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = strings.moreActionsLabel
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                                modifier = Modifier.semantics { testTagsAsResourceId = true }
                            ) {
                                if (canReleaseFromTeam) {
                                    DropdownMenuItem(
                                        text = { Text(strings.releaseTeamAction) },
                                        onClick = {
                                            showOverflowMenu = false
                                            onReleaseFromTeam?.invoke()
                                        },
                                        modifier = Modifier.testTag("detail_release_team_action")
                                    )
                                }
                                if (canMarkDuplicate) {
                                    DropdownMenuItem(
                                        text = { Text(strings.markDuplicateAction) },
                                        onClick = {
                                            showOverflowMenu = false
                                            showDuplicateConfirmDialog = true
                                        },
                                        modifier = Modifier.testTag("detail_mark_duplicate_action")
                                    )
                                }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp)
        ) {
            // Photo Gallery Carousel (tap any photo to open full-size zoomable viewer)
            if (photos.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(photos, key = { _, it -> it.id }) { index, photo ->
                        var isPortrait by remember(photo.id, photo.dataBase64) { mutableStateOf(false) }
                        val cardWidth = if (isPortrait) 180.dp else 280.dp
                        val cardHeight = if (isPortrait) 240.dp else 210.dp
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .size(width = cardWidth, height = cardHeight)
                                .testTag("detail_photo_$index")
                                .clickable {
                                    viewerPages = photos.mapIndexed { idx, item ->
                                        FullScreenMediaPage(
                                            id = item.id,
                                            title = animal.name,
                                            subtitle = item.fileName.ifBlank { "${strings.photosTitle} ${idx + 1}" },
                                            dataBase64 = item.dataBase64,
                                            mimeType = item.mimeType.ifBlank { "image/jpeg" }
                                        )
                                    }
                                    viewerInitialIndex = index
                                }
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Base64PhotoBox(
                                    base64 = photo.dataBase64,
                                    contentDescription = photo.fileName,
                                    onDimensions = { w, h -> isPortrait = h > w },
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.58f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.OpenInFull,
                                        contentDescription = strings.viewFullSize,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                // Archived Card Banner (PawGuard v1)
                if (animal.isArchived) {
                    Surface(
                        color = StatusShelterBg,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, StatusShelterYellow.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_archived_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = StatusShelterYellow
                            )
                            Text(
                                text = strings.cardArchivedBanner,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = StatusShelterYellow
                            )
                        }
                    }
                }

                // Urgent Banner
                if (animal.urgentAdoption) {
                    Surface(
                        color = StatusStreetBg,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, StatusStreetRed.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = StatusStreetRed)
                                Column {
                                    Text(
                                        text = strings.urgentBadge,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = StatusStreetRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (animal.urgentReason.isNotBlank()) {
                                        Text(
                                            text = animal.urgentReason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = StatusStreetRed
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    val shared = onShareAnimal?.invoke(animal, strings)
                                        ?: shareUrgentAnimalIntent(context, animal, strings)
                                    if (!shared) {
                                        onShowMessage(strings.noAppToOpenError)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = StatusStreetRed),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("detail_urgent_share_btn")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Identity & Status Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Text(animal.name, style = MaterialTheme.typography.headlineMedium)
                                Text(
                                    text = "${animal.resolvedSpecies().label(strings)} • ${animal.resolvedSex().label(strings)} • ${animal.age.ifBlank { "-" }}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusDropdownPill(
                                status = animal.resolvedStatus(),
                                enabled = canEdit,
                                onStatusSelected = { newSt ->
                                    if (newSt == AnimalStatus.IN_SHELTER && onStatusWithShelterChange != null) {
                                        showShelterDialog = true
                                    } else if (newSt == AnimalStatus.PLACED && onStatusWithAdopterChange != null) {
                                        showAdopterDialog = true
                                    } else if (newSt == AnimalStatus.IN_FOSTER && onStatusWithFosterChange != null) {
                                        showFosterDialog = true
                                    } else if (onStatusWithShelterChange != null) {
                                        onStatusWithShelterChange(newSt, null)
                                    } else {
                                        onStatusChange(newSt)
                                    }
                                },
                                testTag = "detail_status_dropdown"
                            )
                        }

                        if (!animal.createdByApprovedUser) {
                            UnverifiedSubmissionBadge()
                        }

                        if (!animal.teamId.isNullOrBlank() || animal.isPrivate) {
                            TeamAndPrivateBadges(
                                teamId = animal.teamId,
                                isPrivate = animal.isPrivate,
                                teamsMap = teamsMap,
                                testTagPrefix = "detail"
                            )
                        }

                        if (canClaimToTeam) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (userActiveTeams.size == 1) {
                                            onClaimToTeam?.invoke(userActiveTeams.first().id)
                                        } else {
                                            showClaimTeamDialog = true
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("detail_claim_team_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Groups,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.claimTeamBtn)
                                }
                                InfoTooltipIconButton(
                                    tooltipText = strings.claimTeamTooltip,
                                    contentDescription = strings.claimTeamTooltip,
                                    triggerTestTag = "detail_claim_team_info",
                                    tooltipTestTag = "detail_claim_team_tooltip"
                                )
                            }
                        }

                        if (animal.resolvedStatus() == AnimalStatus.PLACED && userRole != UserRole.ADMIN) {
                            Text(
                                text = strings.placedLockNotice,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SterilizationStatusBadge(status = animal.resolvedSterilizationStatus())
                            if (animal.resolvedStatus() == AnimalStatus.IN_SHELTER && animal.shelterName.isNotBlank()) {
                                MetaChip("${strings.shelterLabelPrefix}: ${animal.shelterName}")
                            }
                            if (animal.tagNumber.isNotBlank()) {
                                MetaChip("${strings.tagPrefix}${animal.tagNumber}")
                            }
                            MetaChip("${photos.size} ${strings.photosCountSuffix}")
                            if (videos.isNotEmpty() || !animal.videoLink.isNullOrBlank()) {
                                MetaChip("${maxOf(videos.size, 1)} ${strings.videosCountSuffix}")
                            }
                            val volunteerLabel = animal.formattedVolunteerLabel()
                            if (volunteerLabel.isNotBlank()) {
                                MetaChip("${strings.createdByLabel}: $volunteerLabel")
                            }
                        }

                        if (animal.tags.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.testTag("detail_tags_section")
                            ) {
                                animal.tags.forEach { tag ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(50))
                                            .clickable(enabled = onTagClick != null) {
                                                onTagClick?.invoke(tag)
                                            }
                                            .testTag("detail_tag_chip_${tag.lowercase()}")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Tag,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = tag,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (animal.resolvedStatus() == AnimalStatus.PLACED && animal.hasAdopterInfo()) {
                    val adopterColors = adopterSectionColors()
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = adopterColors.containerColor,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, adopterColors.borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_adopter_card")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = null,
                                    tint = adopterColors.accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = strings.sectionNewOwner,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = adopterColors.accentColor
                                )
                            }
                            if (animal.adopterName.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = strings.fieldAdopterName,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = animal.adopterName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.testTag("detail_adopter_name")
                                    )
                                }
                            }
                            if (animal.adopterPhone.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            try {
                                                val dialIntent = Intent(
                                                    Intent.ACTION_DIAL,
                                                    Uri.parse("tel:${animal.adopterPhone.trim()}")
                                                )
                                                context.startActivity(dialIntent)
                                            } catch (_: Exception) {
                                                onShowMessage(strings.noAppToOpenError)
                                            }
                                        }
                                        .minimumInteractiveComponentSize()
                                        .padding(vertical = 4.dp, horizontal = 2.dp)
                                        .testTag("detail_adopter_phone")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Phone,
                                        contentDescription = strings.fieldAdopterPhone,
                                        tint = adopterColors.accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = animal.adopterPhone,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        textDecoration = TextDecoration.Underline,
                                        color = adopterColors.accentColor
                                    )
                                }
                            }
                            if (animal.adopterAddress.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocationOn,
                                        contentDescription = strings.fieldAdopterAddress,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(18.dp)
                                    )
                                    Text(
                                        text = animal.adopterAddress,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.testTag("detail_adopter_address")
                                    )
                                }
                            }
                        }
                    }
                }

                if (animal.resolvedStatus() == AnimalStatus.IN_FOSTER && animal.hasFosterInfo()) {
                    val fosterColors = fosterSectionColors()
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = fosterColors.containerColor,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, fosterColors.borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_foster_card")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = null,
                                    tint = fosterColors.accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = strings.sectionFosterContact,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = fosterColors.accentColor
                                )
                            }
                            if (animal.fosterName.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = strings.fieldFosterName,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = animal.fosterName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.testTag("detail_foster_name")
                                    )
                                }
                            }
                            if (animal.fosterPhone.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            try {
                                                val dialIntent = Intent(
                                                    Intent.ACTION_DIAL,
                                                    Uri.parse("tel:${animal.fosterPhone.trim()}")
                                                )
                                                context.startActivity(dialIntent)
                                            } catch (_: Exception) {
                                                onShowMessage(strings.noAppToOpenError)
                                            }
                                        }
                                        .minimumInteractiveComponentSize()
                                        .padding(vertical = 4.dp, horizontal = 2.dp)
                                        .testTag("detail_foster_phone")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Phone,
                                        contentDescription = strings.fieldFosterPhone,
                                        tint = fosterColors.accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = animal.fosterPhone,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        textDecoration = TextDecoration.Underline,
                                        color = fosterColors.accentColor
                                    )
                                }
                            }
                            if (animal.fosterAddress.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocationOn,
                                        contentDescription = strings.fieldFosterAddress,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(18.dp)
                                    )
                                    Text(
                                        text = animal.fosterAddress,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.testTag("detail_foster_address")
                                    )
                                }
                            }
                        }
                    }
                }

                // Health & Vaccinations Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.MedicalServices,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(strings.sectionHealthAndMedical, style = MaterialTheme.typography.titleMedium)
                        }

                        Text(
                            text = animal.healthNotes.ifBlank { "-" },
                            style = MaterialTheme.typography.bodyMedium
                        )

                        if (animal.vaccinations.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.Vaccines,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(strings.fieldVaccinations, style = MaterialTheme.typography.titleSmall)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                animal.vaccinations.forEach { vac ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = vac,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (!animal.medicalCardName.isNullOrBlank() ||
                            !animal.medicalCardSummary.isNullOrBlank() ||
                            medicalDocs.isNotEmpty()
                        ) {
                            val openMedicalCardViewer: (Int) -> Unit = { startIndex ->
                                if (medicalDocs.isNotEmpty()) {
                                    viewerPages = medicalDocs.mapIndexed { idx, doc ->
                                        FullScreenMediaPage(
                                            id = doc.id,
                                            title = animal.medicalCardName ?: doc.fileName.ifBlank { strings.medicalCardTitle },
                                            subtitle = if (medicalDocs.size > 1) {
                                                "${strings.pageLabel} ${idx + 1}/${medicalDocs.size}"
                                            } else {
                                                doc.fileName
                                            },
                                            dataBase64 = doc.dataBase64,
                                            mimeType = doc.mimeType.ifBlank { animal.medicalCardMimeType ?: "application/pdf" },
                                            localPdfPath = doc.localUri
                                        )
                                    }
                                    viewerInitialIndex = startIndex
                                }
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                Icons.Default.Description,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = animal.medicalCardName ?: strings.medicalCardTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (medicalDocs.size > 1) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(50)
                                            ) {
                                                Text(
                                                    text = "${medicalDocs.size} ${strings.pagesCountSuffix}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (!animal.medicalCardSummary.isNullOrBlank()) {
                                        Text(
                                            text = animal.medicalCardSummary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    val firstPreviewDoc = medicalDocs.firstOrNull { !it.dataBase64.isNullOrBlank() }
                                    if (firstPreviewDoc != null) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(175.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .testTag("detail_medcard_preview")
                                                .clickable { openMedicalCardViewer(0) }
                                        ) {
                                            Base64PhotoBox(
                                                base64 = firstPreviewDoc.dataBase64,
                                                contentDescription = animal.medicalCardName ?: strings.medicalCardTitle,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Surface(
                                                color = Color.Black.copy(alpha = 0.65f),
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(8.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.OpenInFull,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = strings.viewFullSize,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color.White,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (medicalDocs.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = { openMedicalCardViewer(0) },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("detail_open_medcard_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.OpenInFull,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(strings.viewFullSize)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Videos Section
                if (videos.isNotEmpty() || !animal.videoLink.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(strings.videosTitle, style = MaterialTheme.typography.titleMedium)

                            videos.forEach { vid ->
                                val localExists = !vid.localUri.isNullOrBlank() && File(vid.localUri).exists()
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = localExists) {
                                            playingVideoPath = vid.localUri
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(10.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(72.dp, 54.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        ) {
                                            Base64PhotoBox(
                                                base64 = vid.dataBase64,
                                                contentDescription = vid.fileName,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.6f))
                                            ) {
                                                Icon(
                                                    Icons.Default.PlayArrow,
                                                    contentDescription = strings.watchVideo,
                                                    tint = Color.White
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(vid.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                            val dur = vid.durationSec?.let { "${it}s" } ?: ""
                                            Text(
                                                text = if (localExists) "${strings.watchVideo} $dur" else strings.videoLocalMissing,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            if (!animal.videoLink.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        val link = animal.videoLink.trim()
                                        if (!isValidWebUrl(link)) {
                                            onShowMessage(strings.invalidVideoUrlError)
                                        } else {
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                                            } catch (_: Exception) {
                                                onShowMessage(strings.noAppToOpenError)
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("detail_open_video_link_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(strings.openVideoLink)
                                }
                            }
                        }
                    }
                }

                // Location Mini-Map Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Column {
                                    Text(
                                        text = animal.locationLabel.ifBlank { strings.sectionLocation },
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.5f, %.5f", animal.latitude, animal.longitude),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    if (!openInExternalMaps(context, animal.latitude, animal.longitude, animal.name)) {
                                        onShowMessage(strings.noAppToOpenError)
                                    }
                                }
                            ) {
                                Text(strings.openInMaps)
                            }
                        }

                        InteractiveRescueMap(
                            animals = listOf(animal),
                            selectedAnimalId = animal.id,
                            centerLat = animal.latitude,
                            centerLon = animal.longitude,
                            initialZoom = 14,
                            enablePanGestures = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    }
                }

                // Record History Chronological Date Timeline Card
                val timelineNodes = remember(
                    animal.createdAt,
                    animal.updatedAt,
                    animal.createdByName,
                    animal.updatedByName,
                    animal.updateHistory
                ) {
                    buildRecordTimeline(animal)
                }
                if (timelineNodes.isNotEmpty()) {
                    RecordHistoryCard(nodes = timelineNodes)
                }
            }
        }
    }

    if (showShelterDialog) {
        ShelterNameDialog(
            initialShelterName = animal.shelterName,
            onDismiss = { showShelterDialog = false },
            onConfirm = { shelter ->
                showShelterDialog = false
                onStatusWithShelterChange?.invoke(AnimalStatus.IN_SHELTER, shelter)
            }
        )
    }

    if (showAdopterDialog) {
        AdopterInfoDialog(
            initialName = animal.adopterName,
            initialPhone = animal.adopterPhone,
            initialAddress = animal.adopterAddress,
            onDismiss = { showAdopterDialog = false },
            onConfirm = { name, phone, address ->
                showAdopterDialog = false
                onStatusWithAdopterChange?.invoke(AnimalStatus.PLACED, name, phone, address)
            }
        )
    }

    if (showFosterDialog) {
        FosterInfoDialog(
            initialName = animal.fosterName,
            initialPhone = animal.fosterPhone,
            initialAddress = animal.fosterAddress,
            onDismiss = { showFosterDialog = false },
            onConfirm = { name, phone, address ->
                showFosterDialog = false
                onStatusWithFosterChange?.invoke(AnimalStatus.IN_FOSTER, name, phone, address)
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            modifier = Modifier.semantics { testTagsAsResourceId = true },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.deleteConfirmBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("detail_delete_confirm_button")
                ) {
                    Text(strings.confirm, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false },
                    modifier = Modifier.testTag("detail_delete_cancel_button")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }

    playingVideoPath?.let { path ->
        Dialog(onDismissRequest = { playingVideoPath = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
            ) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoPath(path)
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            start()
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    viewerPages?.let { pages ->
        FullScreenMediaViewer(
            pages = pages,
            initialPage = viewerInitialIndex,
            onDismiss = { viewerPages = null },
            onShowMessage = onShowMessage
        )
    }

    if (showClaimTeamDialog) {
        AlertDialog(
            onDismissRequest = { showClaimTeamDialog = false },
            modifier = Modifier
                .semantics { testTagsAsResourceId = true }
                .testTag("detail_claim_team_dialog"),
            title = { Text(strings.chooseTeamTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    userActiveTeams.forEach { team ->
                        OutlinedButton(
                            onClick = {
                                showClaimTeamDialog = false
                                onClaimToTeam?.invoke(team.id)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_claim_team_choice_${team.id}")
                        ) {
                            Text(team.name)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showClaimTeamDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showDuplicateConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDuplicateConfirmDialog = false },
            modifier = Modifier
                .semantics { testTagsAsResourceId = true }
                .testTag("detail_duplicate_confirm_dialog"),
            title = { Text(strings.markDuplicateAction) },
            text = { Text(strings.markDuplicateConfirm) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDuplicateConfirmDialog = false
                        onMarkDuplicate?.invoke()
                    },
                    modifier = Modifier.testTag("detail_duplicate_confirm_btn")
                ) {
                    Text(strings.confirm, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDuplicateConfirmDialog = false },
                    modifier = Modifier.testTag("detail_duplicate_cancel_btn")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun RecordHistoryCard(nodes: List<RecordTimelineNode>) {
    val strings = LocalAppStrings.current
    var showAllPrevious by remember { mutableStateOf(false) }

    val latestNode = nodes.firstOrNull { it.kind == RecordTimelineKind.LATEST_UPDATE }
    val previousNodes = nodes.filter { it.kind == RecordTimelineKind.PREVIOUS_UPDATE }
    val createdNode = nodes.firstOrNull { it.kind == RecordTimelineKind.CREATED }

    val visiblePrevious = if (showAllPrevious || previousNodes.size <= 3) {
        previousNodes
    } else {
        previousNodes.take(3)
    }

    val displayList = buildList {
        latestNode?.let { add(it) }
        addAll(visiblePrevious)
        createdNode?.let { add(it) }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail_history_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = strings.recordHistoryTitle,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = nodes.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                displayList.forEachIndexed { index, node ->
                    val isLast = index == displayList.lastIndex
                    val title = when (node.kind) {
                        RecordTimelineKind.LATEST_UPDATE -> strings.historyLatestUpdate
                        RecordTimelineKind.PREVIOUS_UPDATE -> strings.historyPreviousUpdate
                        RecordTimelineKind.CREATED -> strings.historyCreated
                    }
                    val dotColor = when (node.kind) {
                        RecordTimelineKind.LATEST_UPDATE -> MaterialTheme.colorScheme.primary
                        RecordTimelineKind.PREVIOUS_UPDATE -> MaterialTheme.colorScheme.outline
                        RecordTimelineKind.CREATED -> MaterialTheme.colorScheme.secondary
                    }
                    val formattedDate = formatRecordDateTime(
                        timestamp = node.timestamp,
                        language = strings.language,
                        fallback = strings.historyDatePending
                    )
                    val rowTag = when (node.kind) {
                        RecordTimelineKind.LATEST_UPDATE -> "detail_history_latest"
                        RecordTimelineKind.CREATED -> "detail_history_created"
                        RecordTimelineKind.PREVIOUS_UPDATE -> "detail_history_entry_$index"
                    }

                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(rowTag)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (node.kind == RecordTimelineKind.LATEST_UPDATE) 12.dp else 10.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            if (!isLast) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .width(2.dp)
                                        .height(26.dp)
                                        .background(MaterialTheme.colorScheme.outlineVariant)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (node.kind == RecordTimelineKind.LATEST_UPDATE) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.SemiBold
                                    },
                                    color = if (node.kind == RecordTimelineKind.LATEST_UPDATE) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Text(
                                    text = formattedDate,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (node.actorName.isNotBlank()) {
                                Text(
                                    text = node.actorName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (previousNodes.size > 3) {
                TextButton(
                    onClick = { showAllPrevious = !showAllPrevious },
                    modifier = Modifier.testTag("detail_history_expand_button")
                ) {
                    Text(
                        text = if (showAllPrevious) {
                            strings.historyShowLess
                        } else {
                            "${strings.historyShowAllPrefix} ${previousNodes.size} ${strings.historyUpdatesSuffix}"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MetaChip(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
