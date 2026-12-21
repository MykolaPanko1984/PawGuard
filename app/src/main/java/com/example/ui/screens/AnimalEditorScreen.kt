package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.MediaProcessor
import com.example.data.PreciseLocationHelper
import com.example.localization.LocalAppStrings
import com.example.model.AnimalMedia
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.FullScreenMediaPage
import com.example.model.MAX_ANIMAL_TAGS
import com.example.model.MAX_PET_PHOTOS
import com.example.model.MediaType
import com.example.model.PendingMediaDraft
import com.example.model.SterilizationStatus
import com.example.model.UserRole
import com.example.model.normalizeSingleTag
import com.example.model.parseTagInputBatch
import com.example.model.sanitizeAnimalTags
import com.example.model.syncSterilizationTags
import com.example.ui.components.AiParseErrorBanner
import com.example.ui.components.Base64PhotoBox
import com.example.ui.components.FullScreenMediaViewer
import com.example.ui.components.InteractiveRescueMap
import com.example.ui.components.StatusDropdownPill
import com.example.ui.components.VoiceIntakeSheet
import com.example.ui.components.isValidWebUrl
import com.example.ui.theme.StatusPlacedGreen
import com.example.ui.theme.adopterSectionColors
import com.example.ui.theme.fosterSectionColors
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.example.data.TeamBadgeInfo
import com.example.model.AnimalTeamPrivacyState
import com.example.model.MAX_TAG_NUMBER_LENGTH
import com.example.model.normalizeEarTagId
import com.example.model.resolveInitialTeamId
import com.example.ui.components.resolveTeamDisplayName
import com.example.viewmodel.AiParseState
import com.example.viewmodel.VoiceParseState
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.launch
import java.util.Locale

@SuppressLint("MissingPermission")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnimalEditorScreen(
    existingAnimal: AnimalRecord?,
    existingMedia: List<AnimalMedia>,
    initialLat: Double,
    initialLon: Double,
    aiParseState: AiParseState,
    isSaving: Boolean,
    onParseMedicalCard: (Uri, String, String) -> Unit,
    onResetAiState: () -> Unit,
    onSave: (AnimalRecord, List<PendingMediaDraft>, Int, Int) -> Unit,
    onBack: () -> Unit,
    draftMedia: List<PendingMediaDraft>? = null,
    onAddDraftMedia: ((PendingMediaDraft, Int) -> Unit)? = null,
    onRemoveDraftMedia: ((PendingMediaDraft) -> Unit)? = null,
    onShowMessage: (String) -> Unit = {},
    voiceParseState: VoiceParseState = VoiceParseState.Idle,
    onParseVoiceTranscript: ((String) -> Unit)? = null,
    onResetVoiceState: (() -> Unit)? = null,
    onReplaceMedicalCardDrafts: ((List<PendingMediaDraft>) -> Unit)? = null,
    onSaveWithRemovals: ((AnimalRecord, List<PendingMediaDraft>, Int, Int, List<String>, List<String>) -> Unit)? = null,
    userRole: UserRole = UserRole.VOLUNTEER,
    currentUserId: String = "",
    saveError: String? = null,
    snackbarHostState: SnackbarHostState? = null,
    isPendingUser: Boolean = false,
    userTeamIds: List<String> = emptyList(),
    teamsMap: Map<String, TeamBadgeInfo> = emptyMap()
) {
    BackHandler(enabled = !isSaving, onBack = onBack)

    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fusedLocationClient = remember(context) {
        LocationServices.getFusedLocationProviderClient(context)
    }

    var name by rememberSaveable { mutableStateOf(existingAnimal?.name ?: "") }
    var speciesName by rememberSaveable { mutableStateOf((existingAnimal?.resolvedSpecies() ?: AnimalSpecies.DOG).name) }
    var statusName by rememberSaveable { mutableStateOf((existingAnimal?.resolvedStatus() ?: AnimalStatus.ON_STREET).name) }
    var shelterName by rememberSaveable { mutableStateOf(existingAnimal?.shelterName ?: "") }
    var adopterName by rememberSaveable { mutableStateOf(existingAnimal?.adopterName ?: "") }
    var adopterPhone by rememberSaveable { mutableStateOf(existingAnimal?.adopterPhone ?: "") }
    var adopterAddress by rememberSaveable { mutableStateOf(existingAnimal?.adopterAddress ?: "") }
    var fosterName by rememberSaveable { mutableStateOf(existingAnimal?.fosterName ?: "") }
    var fosterPhone by rememberSaveable { mutableStateOf(existingAnimal?.fosterPhone ?: "") }
    var fosterAddress by rememberSaveable { mutableStateOf(existingAnimal?.fosterAddress ?: "") }
    var age by rememberSaveable { mutableStateOf(existingAnimal?.age ?: "") }
    var sexName by rememberSaveable { mutableStateOf((existingAnimal?.resolvedSex() ?: AnimalSex.UNKNOWN).name) }
    var sterilizationWire by rememberSaveable {
        mutableStateOf((existingAnimal?.resolvedSterilizationStatus() ?: SterilizationStatus.UNKNOWN).wireValue)
    }
    var tagNumber by rememberSaveable { mutableStateOf(existingAnimal?.tagNumber ?: "") }
    val customTags = rememberSaveable(
        saver = listSaver(
            save = { it.toList() },
            restore = { restored -> mutableStateListOf<String>().apply { addAll(restored) } }
        )
    ) {
        mutableStateListOf<String>().apply {
            addAll(sanitizeAnimalTags(existingAnimal?.tags ?: emptyList()))
        }
    }
    var newTagInput by rememberSaveable { mutableStateOf("") }
    var tagInputError by remember { mutableStateOf<String?>(null) }
    var healthNotes by rememberSaveable { mutableStateOf(existingAnimal?.healthNotes ?: "") }
    val vaccinations = rememberSaveable(
        saver = listSaver(
            save = { it.toList() },
            restore = { restored -> mutableStateListOf<String>().apply { addAll(restored) } }
        )
    ) {
        mutableStateListOf<String>().apply {
            addAll(existingAnimal?.vaccinations ?: emptyList())
        }
    }
    var newVaccineInput by rememberSaveable { mutableStateOf("") }
    var urgentAdoption by rememberSaveable { mutableStateOf(existingAnimal?.urgentAdoption ?: false) }
    var urgentReason by rememberSaveable { mutableStateOf(existingAnimal?.urgentReason ?: "") }
    var latitude by rememberSaveable { mutableDoubleStateOf(existingAnimal?.latitude ?: initialLat) }
    var longitude by rememberSaveable { mutableDoubleStateOf(existingAnimal?.longitude ?: initialLon) }
    var locationLabel by rememberSaveable { mutableStateOf(existingAnimal?.locationLabel ?: "") }
    var medicalCardName by rememberSaveable { mutableStateOf(existingAnimal?.medicalCardName) }
    var medicalCardMimeType by rememberSaveable { mutableStateOf(existingAnimal?.medicalCardMimeType) }
    var medicalCardSummary by rememberSaveable { mutableStateOf(existingAnimal?.medicalCardSummary) }
    var pickedMedicalUriStr by rememberSaveable { mutableStateOf<String?>(null) }
    var videoLink by rememberSaveable { mutableStateOf(existingAnimal?.videoLink ?: "") }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }
    var videoLinkError by rememberSaveable { mutableStateOf<String?>(null) }
    var locatingGps by remember { mutableStateOf(false) }

    var showVoiceSheet by remember { mutableStateOf(false) }
    var voiceAppliedSuccess by rememberSaveable { mutableStateOf(false) }
    var viewerPages by remember { mutableStateOf<List<FullScreenMediaPage>?>(null) }
    var viewerInitialIndex by remember { mutableStateOf(0) }

    // PawGuard v1 team & privacy state
    val isAdmin = userRole == UserRole.ADMIN
    val userActiveTeams = remember(userTeamIds, teamsMap, isAdmin) {
        if (isAdmin) {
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
    val initialTeamId = remember(existingAnimal?.id, userTeamIds, userActiveTeams, isPendingUser, isAdmin) {
        if (isPendingUser) {
            null
        } else if (isAdmin && existingAnimal != null) {
            existingAnimal.teamId?.takeIf { it.isNotBlank() }
        } else {
            resolveInitialTeamId(
                userTeamIds = userTeamIds,
                activeTeamIds = userActiveTeams.map { it.id },
                selectedTeamId = existingAnimal?.teamId,
                hasExplicitSelection = existingAnimal != null
            )
        }
    }
    var selectedTeamId by rememberSaveable(existingAnimal?.id) {
        mutableStateOf(initialTeamId)
    }
    var isPrivate by rememberSaveable(existingAnimal?.id) {
        mutableStateOf(if (initialTeamId != null) existingAnimal?.isPrivate == true else false)
    }
    var didInitializeAutoTeam by rememberSaveable(existingAnimal?.id) {
        mutableStateOf(existingAnimal != null || initialTeamId != null)
    }
    LaunchedEffect(initialTeamId, existingAnimal?.id, isPendingUser) {
        if (isPendingUser) {
            selectedTeamId = null
            isPrivate = false
        } else if (existingAnimal == null && !didInitializeAutoTeam && initialTeamId != null) {
            selectedTeamId = initialTeamId
            didInitializeAutoTeam = true
        }
    }
    var showMakePublicConfirm by remember { mutableStateOf(false) }
    var detailsExpanded by rememberSaveable(existingAnimal?.id) {
        mutableStateOf(tagNumber.isNotBlank())
    }

    val teamPrivacyState = AnimalTeamPrivacyState(
        teamId = selectedTeamId,
        isPrivate = if (selectedTeamId == null) false else isPrivate
    )
    val updateTeamSelection: (String?) -> Unit = { nextTeamId ->
        val next = teamPrivacyState.withTeamId(nextTeamId)
        selectedTeamId = next.teamId
        isPrivate = next.isPrivate
    }
    val selectableEditTeams = remember(userActiveTeams, existingAnimal?.teamId, userTeamIds, teamsMap, isAdmin) {
        val list = userActiveTeams.toMutableList()
        val existingTeam = existingAnimal?.teamId?.takeIf { it.isNotBlank() }
        if (existingTeam != null && (isAdmin || existingTeam in userTeamIds) && list.none { it.id == existingTeam }) {
            val badge = teamsMap[existingTeam] ?: TeamBadgeInfo(existingTeam, existingTeam, isActive = false)
            list.add(0, badge)
        }
        list.toList()
    }
    val isSingleActiveTeamCreate = !isPendingUser && !isAdmin && existingAnimal == null && userActiveTeams.size == 1
    val showMainTeamSelector = !isPendingUser && (
        (isAdmin && selectableEditTeams.isNotEmpty()) ||
            (userTeamIds.isNotEmpty() && (
                (existingAnimal == null && userActiveTeams.size >= 2) ||
                    (existingAnimal != null && selectableEditTeams.isNotEmpty())
                ))
        )
    val showTeamOnlyToggle = !isPendingUser && (isAdmin || userTeamIds.isNotEmpty()) && teamPrivacyState.teamId != null

    val removedExistingMediaIds = rememberSaveable(
        saver = listSaver(
            save = { it.toList() },
            restore = { restored -> mutableStateListOf<String>().apply { addAll(restored) } }
        )
    ) {
        mutableStateListOf<String>()
    }

    var legacyCoverRemoved by rememberSaveable { mutableStateOf(false) }

    val species = AnimalSpecies.fromRaw(speciesName)
    val status = AnimalStatus.fromRaw(statusName)
    val sex = AnimalSex.fromRaw(sexName)
    val sterilizationStatus = SterilizationStatus.fromRawOrNull(sterilizationWire) ?: SterilizationStatus.UNKNOWN
    val pickedMedicalUri = pickedMedicalUriStr?.let { runCatching { Uri.parse(it) }.getOrNull() }

    val localMediaDrafts = remember { mutableStateListOf<PendingMediaDraft>() }
    val activeMediaDrafts: List<PendingMediaDraft> = draftMedia ?: localMediaDrafts

    val remainingExistingPhotos = remember(
        existingMedia,
        removedExistingMediaIds.toList(),
        existingAnimal?.coverPhotoBase64,
        legacyCoverRemoved
    ) {
        val subPhotos = existingMedia.filter {
            it.resolvedMediaType() == MediaType.PHOTO && it.id !in removedExistingMediaIds
        }
        if (subPhotos.isNotEmpty()) {
            subPhotos
        } else if (
            existingMedia.none { it.resolvedMediaType() == MediaType.PHOTO } &&
            !existingAnimal?.coverPhotoBase64.isNullOrBlank() &&
            !legacyCoverRemoved
        ) {
            listOf(
                AnimalMedia(
                    id = "cover",
                    animalId = existingAnimal.id,
                    mediaType = MediaType.PHOTO.name,
                    fileName = "cover.jpg",
                    mimeType = "image/jpeg",
                    dataBase64 = existingAnimal.coverPhotoBase64
                )
            )
        } else {
            emptyList()
        }
    }
    val existingMedicalDocs = remember(existingMedia, removedExistingMediaIds.toList()) {
        existingMedia
            .filter { it.resolvedMediaType() == MediaType.MEDICAL_CARD && it.id !in removedExistingMediaIds }
            .sortedWith(compareBy<AnimalMedia> { it.createdAt?.seconds ?: 0L }.thenBy { it.id })
    }
    val existingPhotosCount = remainingExistingPhotos.size
    val existingVideosCount = remember(existingMedia) {
        existingMedia.count { it.resolvedMediaType() == MediaType.VIDEO }
    }

    fun canDeleteExistingMedia(media: AnimalMedia): Boolean {
        if (media.id.isBlank()) return false
        return userRole == UserRole.ADMIN ||
            (userRole.canWrite() && existingAnimal?.resolvedStatus() != AnimalStatus.PLACED)
    }

    fun addDraft(draft: PendingMediaDraft) {
        if (onAddDraftMedia != null) {
            onAddDraftMedia(draft, existingPhotosCount)
        } else {
            when (draft.mediaType) {
                MediaType.PHOTO -> {
                    val count = localMediaDrafts.count { it.mediaType == MediaType.PHOTO } + existingPhotosCount
                    if (count < MAX_PET_PHOTOS) {
                        localMediaDrafts.add(draft)
                    } else {
                        onShowMessage(strings.photoLimitReached)
                    }
                }
                MediaType.MEDICAL_CARD -> {
                    localMediaDrafts.removeAll { it.mediaType == MediaType.MEDICAL_CARD }
                    localMediaDrafts.add(draft)
                }
                MediaType.VIDEO -> {
                    localMediaDrafts.add(draft)
                }
            }
        }
    }

    fun replaceMedicalCardDrafts(pages: List<PendingMediaDraft>) {
        if (onReplaceMedicalCardDrafts != null) {
            onReplaceMedicalCardDrafts(pages)
        } else {
            localMediaDrafts.removeAll { it.mediaType == MediaType.MEDICAL_CARD }
            localMediaDrafts.addAll(pages)
        }
        // Mark any removable previous medical card documents on this animal for clean replacement
        existingMedicalDocs
            .filter { canDeleteExistingMedia(it) }
            .forEach { oldDoc ->
                if (oldDoc.id !in removedExistingMediaIds) {
                    removedExistingMediaIds.add(oldDoc.id)
                }
            }
    }

    fun removeDraft(draft: PendingMediaDraft) {
        if (onRemoveDraftMedia != null) {
            onRemoveDraftMedia(draft)
        } else {
            localMediaDrafts.remove(draft)
            if (draft.mediaType == MediaType.VIDEO) {
                MediaProcessor.deleteLocalVideoIfManaged(context, draft.localUri)
            } else if (draft.mediaType == MediaType.MEDICAL_CARD) {
                MediaProcessor.deleteLocalMedicalDocIfManaged(context, draft.localUri)
            }
        }
    }

    // Apply AI parsed medical card result automatically when ready
    LaunchedEffect(aiParseState) {
        if (aiParseState is AiParseState.Success) {
            val parsed = aiParseState.result
            if (parsed.name.isNotBlank() && name.isBlank()) name = parsed.name
            if (parsed.species != null) speciesName = parsed.species.name
            if (parsed.age.isNotBlank()) age = parsed.age
            if (parsed.sex != AnimalSex.UNKNOWN) sexName = parsed.sex.name
            if (parsed.tagNumber.isNotBlank()) {
                tagNumber = parsed.tagNumber
                detailsExpanded = true
            }
            if (parsed.healthNotes.isNotBlank()) {
                healthNotes = if (healthNotes.isBlank()) parsed.healthNotes
                else "$healthNotes\n${parsed.healthNotes}"
            }
            parsed.vaccinations.forEach { vac ->
                if (!vaccinations.contains(vac) && vaccinations.size < 30) {
                    vaccinations.add(vac)
                }
            }
            if (parsed.urgentCareNeeded) urgentAdoption = true
            if (parsed.summary.isNotBlank()) medicalCardSummary = parsed.summary
        }
    }

    // Apply AI parsed voice intake result automatically for review before saving
    LaunchedEffect(voiceParseState) {
        if (voiceParseState is VoiceParseState.Success) {
            val parsed = voiceParseState.result
            if (parsed.name.isNotBlank() && name.isBlank()) name = parsed.name
            if (parsed.species != null) speciesName = parsed.species.name
            if (parsed.age.isNotBlank()) age = parsed.age
            if (parsed.sex != AnimalSex.UNKNOWN) sexName = parsed.sex.name
            if (parsed.tagNumber.isNotBlank()) {
                tagNumber = parsed.tagNumber
                detailsExpanded = true
            }
            if (parsed.healthNotes.isNotBlank()) {
                healthNotes = if (healthNotes.isBlank()) parsed.healthNotes
                else "$healthNotes\n${parsed.healthNotes}"
            }
            parsed.vaccinations.forEach { vac ->
                if (!vaccinations.contains(vac) && vaccinations.size < 30) {
                    vaccinations.add(vac)
                }
            }
            if (parsed.urgentAdoption) {
                urgentAdoption = true
                if (parsed.urgentReason.isNotBlank()) {
                    urgentReason = parsed.urgentReason
                }
            }
            if (parsed.locationLabel.isNotBlank() && locationLabel.isBlank()) {
                locationLabel = parsed.locationLabel
            }
            if (parsed.status != null) {
                statusName = parsed.status.name
            }
            if (parsed.shelterName.isNotBlank()) {
                shelterName = parsed.shelterName
            }
            voiceAppliedSuccess = true
            showVoiceSheet = false
            onResetVoiceState?.invoke()
        }
    }

    val draftPhotos = activeMediaDrafts.filter { it.mediaType == MediaType.PHOTO }
    val draftVideos = activeMediaDrafts.filter { it.mediaType == MediaType.VIDEO }
    val draftMedicalDocs = activeMediaDrafts.filter { it.mediaType == MediaType.MEDICAL_CARD }
    val totalPhotoCount = existingPhotosCount + draftPhotos.size
    val remainingPhotoSlots = (MAX_PET_PHOTOS - totalPhotoCount).coerceAtLeast(0)

    // Zero-permission Photo Pickers strictly capped to MAX_PET_PHOTOS (3)
    val singlePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val slotsNow = (MAX_PET_PHOTOS - (existingPhotosCount + activeMediaDrafts.count { it.mediaType == MediaType.PHOTO })).coerceAtLeast(0)
            if (slotsNow <= 0) {
                onShowMessage(strings.photoLimitReached)
                return@rememberLauncherForActivityResult
            }
            scope.launch {
                MediaProcessor.processPhotoUri(context, uri).onSuccess { draft ->
                    addDraft(draft)
                }
            }
        }
    }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_PET_PHOTOS)
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val slotsNow = (MAX_PET_PHOTOS - (existingPhotosCount + activeMediaDrafts.count { it.mediaType == MediaType.PHOTO })).coerceAtLeast(0)
        if (slotsNow <= 0) {
            onShowMessage(strings.photoLimitReached)
            return@rememberLauncherForActivityResult
        }
        val acceptedUris = uris.take(slotsNow)
        if (uris.size > slotsNow) {
            onShowMessage(strings.photoLimitReached)
        }
        scope.launch {
            acceptedUris.forEach { uri ->
                MediaProcessor.processPhotoUri(context, uri).onSuccess { draft ->
                    addDraft(draft)
                }
            }
        }
    }

    // Zero-permission Video Picker
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaProcessor.processVideoUri(context, uri).onSuccess { draft ->
                    addDraft(draft)
                }
            }
        }
    }

    // Zero-permission SAF Document Picker for PDF or Image medical card (up to 3 full-size pages)
    val medicalDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedMedicalUriStr = uri.toString()
            val mime = context.contentResolver.getType(uri) ?: "application/pdf"
            val fName = MediaProcessor.resolveFileName(context, uri)
                ?: if (mime.contains("pdf")) "medical_card.pdf" else "medical_card.jpg"
            medicalCardName = fName
            medicalCardMimeType = mime
            onResetAiState()
            scope.launch {
                MediaProcessor.processMedicalCardPages(context, uri, mime).onSuccess { pages ->
                    replaceMedicalCardDrafts(pages)
                }
            }
        }
    }

    fun fetchEditorGps() {
        locatingGps = true
        PreciseLocationHelper.fetchAccurateLocation(
            context = context,
            fusedLocationClient = fusedLocationClient,
            onSuccess = { lat, lon ->
                locatingGps = false
                latitude = lat
                longitude = lon
            },
            onUnavailable = {
                locatingGps = false
                onShowMessage(strings.locationUnavailable)
            }
        )
    }

    var requestedFineLocationUpgrade by rememberSaveable { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val grantedAny = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            PreciseLocationHelper.hasAnyLocationPermission(context)
        if (grantedAny) {
            fetchEditorGps()
        } else {
            onShowMessage(strings.locationPermissionDenied)
        }
    }

    fun requestCurrentGps() {
        val hasFine = PreciseLocationHelper.hasFineLocationPermission(context)
        val hasAny = PreciseLocationHelper.hasAnyLocationPermission(context)
        when {
            hasFine -> fetchEditorGps()
            hasAny && requestedFineLocationUpgrade -> fetchEditorGps()
            else -> {
                requestedFineLocationUpgrade = true
                locationPermissionLauncher.launch(PreciseLocationHelper.LOCATION_PERMISSIONS)
            }
        }
    }

    // Combined list of all pet photos currently attached to this animal (existing + new drafts)
    val allEditorPhotoPages = remember(remainingExistingPhotos, draftPhotos, name) {
        val title = name.ifBlank { strings.photosTitle }
        val existingPages = remainingExistingPhotos.map { media ->
            FullScreenMediaPage(
                id = media.id,
                title = title,
                subtitle = media.fileName,
                dataBase64 = media.dataBase64,
                mimeType = media.mimeType.ifBlank { "image/jpeg" }
            )
        }
        val draftPages = draftPhotos.map { draft ->
            FullScreenMediaPage(
                id = draft.id,
                title = title,
                subtitle = draft.fileName,
                dataBase64 = draft.dataBase64,
                mimeType = draft.mimeType
            )
        }
        existingPages + draftPages
    }

    val activeMedicalCardPages = remember(draftMedicalDocs, existingMedicalDocs, medicalCardName) {
        val totalPages = existingMedicalDocs.size + draftMedicalDocs.size
        val existingPages = existingMedicalDocs.mapIndexed { idx, doc ->
            FullScreenMediaPage(
                id = doc.id,
                title = medicalCardName ?: doc.fileName.ifBlank { strings.medicalCardTitle },
                subtitle = if (totalPages > 1) "${strings.pageLabel} ${idx + 1}/$totalPages" else doc.fileName,
                dataBase64 = doc.dataBase64,
                mimeType = doc.mimeType,
                localPdfPath = doc.localUri
            )
        }
        val draftPages = draftMedicalDocs.mapIndexed { idx, doc ->
            val pageNum = existingMedicalDocs.size + idx + 1
            FullScreenMediaPage(
                id = doc.id,
                title = medicalCardName ?: doc.fileName.ifBlank { strings.medicalCardTitle },
                subtitle = if (totalPages > 1) "${strings.pageLabel} $pageNum/$totalPages" else doc.fileName,
                dataBase64 = doc.dataBase64,
                mimeType = doc.mimeType,
                localPdfPath = doc.localUri
            )
        }
        existingPages + draftPages
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(saveError) {
        if (!saveError.isNullOrBlank()) {
            scrollState.animateScrollTo(0)
        }
    }

    Scaffold(
        modifier = Modifier.testTag("animal_editor_view"),
        snackbarHost = { snackbarHostState?.let { SnackbarHost(it) } },
        topBar = {
            TopAppBar(
                title = {
                    Text(if (existingAnimal == null) strings.addAnimal else strings.editAnimal)
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("editor_cancel_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.cancel)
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
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            if (!saveError.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = saveError,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("editor_form_error")
                            )
                        }
                        OutlinedButton(
                            onClick = onBack,
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("editor_error_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(strings.backKeepPreviousData)
                        }
                    }
                }
            }

            // 0. Bilingual Voice Intake Mode Card (EN / UK)
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)),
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
                            imageVector = Icons.Default.Mic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = strings.voiceModeTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = strings.voiceModeSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            onResetVoiceState?.invoke()
                            showVoiceSheet = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("editor_voice_mode_btn")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.voiceModeButton, fontWeight = FontWeight.SemiBold)
                    }

                    if (voiceAppliedSuccess) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.testTag("editor_voice_success_banner")
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = StatusPlacedGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = strings.voiceParsedSuccess,
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusPlacedGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // 1. Pet Photos (strict max 3) & Video Section — placed prominently above Medical Card
            // so users adding or replacing pet photos never accidentally upload into Medical Card.
            SectionCard(title = strings.sectionMedia) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${strings.photosTitle} ($totalPhotoCount / $MAX_PET_PHOTOS)",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (totalPhotoCount >= MAX_PET_PHOTOS) StatusPlacedGreen else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("editor_photo_counter")
                        )
                        Text(
                            text = if (totalPhotoCount >= MAX_PET_PHOTOS) strings.photoLimitReached else strings.photosRecommendedHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (remainingPhotoSlots <= 0) {
                                onShowMessage(strings.photoLimitReached)
                            } else if (remainingPhotoSlots == 1) {
                                singlePhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            } else {
                                multiPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        },
                        enabled = remainingPhotoSlots > 0,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("editor_add_photos_button")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.addPhotos)
                    }
                }

                if (remainingExistingPhotos.isNotEmpty() || draftPhotos.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(remainingExistingPhotos, key = { _, it -> "existing_${it.id}" }) { index, existingPhoto ->
                            Box(modifier = Modifier.size(96.dp)) {
                                Base64PhotoBox(
                                    base64 = existingPhoto.dataBase64,
                                    contentDescription = existingPhoto.fileName,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(14.dp))
                                        .testTag("editor_existing_photo_$index")
                                        .clickable {
                                            viewerPages = allEditorPhotoPages
                                            viewerInitialIndex = index
                                        }
                                )
                                if (canDeleteExistingMedia(existingPhoto)) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .minimumInteractiveComponentSize()
                                            .testTag("editor_remove_existing_photo_$index")
                                            .clickable {
                                                if (existingPhoto.id == "cover") {
                                                    legacyCoverRemoved = true
                                                } else if (existingPhoto.id !in removedExistingMediaIds) {
                                                    removedExistingMediaIds.add(existingPhoto.id)
                                                }
                                            }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.72f))
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = strings.cancel,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        itemsIndexed(draftPhotos, key = { _, it -> "draft_${it.id}" }) { index, draft ->
                            val viewerIdx = remainingExistingPhotos.size + index
                            Box(modifier = Modifier.size(96.dp)) {
                                Base64PhotoBox(
                                    base64 = draft.dataBase64,
                                    contentDescription = draft.fileName,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(14.dp))
                                        .testTag("editor_draft_photo_$index")
                                        .clickable {
                                            viewerPages = allEditorPhotoPages
                                            viewerInitialIndex = viewerIdx
                                        }
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .minimumInteractiveComponentSize()
                                        .testTag("editor_remove_draft_photo_$index")
                                        .clickable { removeDraft(draft) }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.72f))
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = strings.cancel,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${strings.videosTitle} (${existingVideosCount + draftVideos.size})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    OutlinedButton(
                        onClick = {
                            videoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("editor_add_video_btn")
                    ) {
                        Icon(Icons.Default.VideoCall, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.addVideo)
                    }
                }

                draftVideos.forEach { vid ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "🎬 ${vid.fileName} (${vid.durationSec ?: 0}s)",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { removeDraft(vid) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = strings.cancel, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = videoLink,
                    onValueChange = {
                        videoLink = it
                        videoLinkError = null
                    },
                    label = { Text(strings.videoLinkLabel) },
                    isError = videoLinkError != null,
                    supportingText = videoLinkError?.let { err -> { Text(err) } },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_video_link_input")
                )
            }

            // 2. Basic Info & Status Section
            SectionCard(title = strings.sectionBasicInfo) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    label = { Text(strings.fieldName) },
                    isError = validationError != null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_name_input")
                )
                validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .testTag("editor_name_error")
                    )
                }

                // Species & Status Row
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AnimalSpecies.entries.forEach { sp ->
                            FilterChip(
                                selected = species == sp,
                                onClick = { speciesName = sp.name },
                                label = { Text(sp.label(strings)) },
                                modifier = Modifier.testTag("editor_species_${sp.name.lowercase()}")
                            )
                        }
                    }
                    StatusDropdownPill(
                        status = status,
                        enabled = true,
                        onStatusSelected = { statusName = it.name },
                        testTag = "editor_status_dropdown"
                    )
                }

                if (status == AnimalStatus.IN_SHELTER) {
                    OutlinedTextField(
                        value = shelterName,
                        onValueChange = { shelterName = it.take(150) },
                        label = { Text(strings.fieldShelterName) },
                        placeholder = { Text(strings.shelterNamePlaceholder) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_shelter_name_input")
                    )
                }

                if (status == AnimalStatus.PLACED) {
                    val adopterColors = adopterSectionColors()
                    val adopterFieldColors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = adopterColors.accentColor,
                        focusedLabelColor = adopterColors.accentColor,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = adopterColors.containerColor,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, adopterColors.borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_adopter_section")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = null,
                                    tint = adopterColors.accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = strings.sectionNewOwner,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = adopterColors.accentColor
                                )
                            }
                            OutlinedTextField(
                                value = adopterName,
                                onValueChange = { adopterName = it.take(120) },
                                label = { Text(strings.fieldAdopterName) },
                                placeholder = { Text(strings.adopterNamePlaceholder) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null
                                    )
                                },
                                colors = adopterFieldColors,
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_adopter_name_input")
                            )
                            OutlinedTextField(
                                value = adopterPhone,
                                onValueChange = { adopterPhone = it.take(40) },
                                label = { Text(strings.fieldAdopterPhone) },
                                placeholder = { Text(strings.adopterPhonePlaceholder) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Phone,
                                        contentDescription = null
                                    )
                                },
                                colors = adopterFieldColors,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_adopter_phone_input")
                            )
                            OutlinedTextField(
                                value = adopterAddress,
                                onValueChange = { adopterAddress = it.take(250) },
                                label = { Text(strings.fieldAdopterAddress) },
                                placeholder = { Text(strings.adopterAddressPlaceholder) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Home,
                                        contentDescription = null
                                    )
                                },
                                colors = adopterFieldColors,
                                minLines = 2,
                                maxLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_adopter_address_input")
                            )
                        }
                    }
                }

                if (status == AnimalStatus.IN_FOSTER) {
                    val fosterColors = fosterSectionColors()
                    val fosterFieldColors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = fosterColors.accentColor,
                        focusedLabelColor = fosterColors.accentColor,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = fosterColors.containerColor,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, fosterColors.borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_foster_section")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = null,
                                    tint = fosterColors.accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = strings.sectionFosterContact,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = fosterColors.accentColor
                                )
                            }
                            OutlinedTextField(
                                value = fosterName,
                                onValueChange = { fosterName = it.take(120) },
                                label = { Text(strings.fieldFosterName) },
                                placeholder = { Text(strings.fosterNamePlaceholder) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null
                                    )
                                },
                                colors = fosterFieldColors,
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_foster_name_input")
                            )
                            OutlinedTextField(
                                value = fosterPhone,
                                onValueChange = { fosterPhone = it.take(40) },
                                label = { Text(strings.fieldFosterPhone) },
                                placeholder = { Text(strings.fosterPhonePlaceholder) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Phone,
                                        contentDescription = null
                                    )
                                },
                                colors = fosterFieldColors,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_foster_phone_input")
                            )
                            OutlinedTextField(
                                value = fosterAddress,
                                onValueChange = { fosterAddress = it.take(250) },
                                label = { Text(strings.fieldFosterAddress) },
                                placeholder = { Text(strings.fosterAddressPlaceholder) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Home,
                                        contentDescription = null
                                    )
                                },
                                colors = fosterFieldColors,
                                minLines = 2,
                                maxLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_foster_address_input")
                            )
                        }
                    }
                }

                // Sex Chips
                Text(strings.fieldSex, style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnimalSex.entries.forEach { sx ->
                        FilterChip(
                            selected = sex == sx,
                            onClick = { sexName = sx.name },
                            label = { Text(sx.label(strings)) },
                            modifier = Modifier.testTag("editor_sex_${sx.name.lowercase()}")
                        )
                    }
                }

                // Sterilization Status Chips
                Text(strings.fieldSterilization, style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SterilizationStatus.entries.forEach { st ->
                        FilterChip(
                            selected = sterilizationStatus == st,
                            onClick = {
                                sterilizationWire = st.wireValue
                                if (st == SterilizationStatus.NOT_STERILIZED) {
                                    customTags.removeAll { it.equals("sterilized", ignoreCase = true) }
                                }
                            },
                            label = { Text(st.label(strings)) },
                            modifier = Modifier.testTag("editor_sterilization_${st.wireValue}")
                        )
                    }
                }

                OutlinedTextField(
                    value = age,
                    onValueChange = { age = it },
                    label = {
                        Text(
                            text = strings.fieldAge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_age_input")
                )

                // PawGuard v1 Team selector (for 2+ active teams in create mode, or edit mode)
                if (showMainTeamSelector) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_team_selector")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = strings.teamLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = teamPrivacyState.teamId == null,
                                onClick = { updateTeamSelection(null) },
                                label = { Text(strings.teamNone) },
                                modifier = Modifier.testTag("editor_team_option_none")
                            )
                            selectableEditTeams.forEach { team ->
                                FilterChip(
                                    selected = teamPrivacyState.teamId == team.id,
                                    onClick = { updateTeamSelection(team.id) },
                                    label = {
                                        Text(
                                            text = if (team.isActive) team.name else "${team.name} (${strings.adminTeamInactiveBadge})",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("editor_team_option_${team.id}")
                                )
                            }
                        }
                    }
                }

                // PawGuard v1 "Team only" toggle (strictly omitted when 0 teams, pending, or teamId == null)
                if (showTeamOnlyToggle) {
                    val activeTeamName = teamPrivacyState.teamId?.let { resolveTeamDisplayName(it, teamsMap) }.orEmpty()
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_team_only_section")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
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
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = strings.teamOnlyToggle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Switch(
                                    checked = teamPrivacyState.isPrivate,
                                    onCheckedChange = { wantPrivate ->
                                        if (teamPrivacyState.isPrivate && !wantPrivate) {
                                            showMakePublicConfirm = true
                                        } else {
                                            isPrivate = teamPrivacyState.withPrivacy(wantPrivate).isPrivate
                                        }
                                    },
                                    modifier = Modifier.testTag("editor_team_only_toggle")
                                )
                            }
                            Text(
                                text = if (teamPrivacyState.isPrivate) {
                                    strings.teamOnlyHintOn.replace("{team}", activeTeamName)
                                } else {
                                    strings.teamOnlyHintOff
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("editor_team_only_hint")
                            )
                        }
                    }
                }

                // PawGuard v1 collapsible "Details" section (ear tag max 32 chars + optional No team override for 1-team create)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable { detailsExpanded = !detailsExpanded }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("editor_details_toggle")
                        ) {
                            Text(
                                text = strings.detailsSectionTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = if (detailsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = strings.detailsSectionTitle,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (detailsExpanded) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                            ) {
                                OutlinedTextField(
                                    value = tagNumber,
                                    onValueChange = { tagNumber = it.take(MAX_TAG_NUMBER_LENGTH) },
                                    label = {
                                        Text(
                                            text = strings.fieldTagNumber,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    placeholder = {
                                        Text(
                                            text = "${strings.tagPrefix} UA-00142",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("editor_microchip_input")
                                )
                                if (isSingleActiveTeamCreate) {
                                    val onlyTeam = userActiveTeams.first()
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.testTag("editor_single_team_override")
                                    ) {
                                        Text(
                                            text = strings.teamLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            FilterChip(
                                                selected = teamPrivacyState.teamId == onlyTeam.id,
                                                onClick = { updateTeamSelection(onlyTeam.id) },
                                                label = { Text(onlyTeam.name) },
                                                modifier = Modifier.testTag("editor_team_option_${onlyTeam.id}")
                                            )
                                            FilterChip(
                                                selected = teamPrivacyState.teamId == null,
                                                onClick = { updateTeamSelection(null) },
                                                label = { Text(strings.teamNone) },
                                                modifier = Modifier.testTag("editor_team_option_none")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Multi-value custom tags section
                val commitTagInput: (String) -> Unit = { raw ->
                    val parsed = parseTagInputBatch(raw)
                    var hadDuplicate = false
                    var hitLimit = false
                    var addedAny = false
                    for (candidate in parsed) {
                        val exists = customTags.any { it.equals(candidate, ignoreCase = true) }
                        if (exists) {
                            hadDuplicate = true
                        } else if (customTags.size >= MAX_ANIMAL_TAGS) {
                            hitLimit = true
                            break
                        } else {
                            customTags.add(candidate)
                            addedAny = true
                        }
                    }
                    tagInputError = when {
                        hitLimit -> strings.tagLimitError
                        hadDuplicate && !addedAny -> strings.tagDuplicateError
                        else -> null
                    }
                    if (addedAny || parsed.isEmpty()) {
                        newTagInput = ""
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tag,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = strings.fieldCustomTags,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Text(
                            text = "${customTags.size}/$MAX_ANIMAL_TAGS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("editor_tags_counter")
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = newTagInput,
                            onValueChange = { updated ->
                                tagInputError = null
                                if (updated.contains(",") || updated.contains("\n")) {
                                    commitTagInput(updated)
                                } else {
                                    newTagInput = updated
                                }
                            },
                            placeholder = {
                                Text(
                                    text = strings.customTagPlaceholder,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            isError = tagInputError != null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { commitTagInput(newTagInput) }),
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(min = 0.dp)
                                .testTag("editor_custom_tag_input")
                        )
                        Button(
                            onClick = { commitTagInput(newTagInput) },
                            enabled = newTagInput.isNotBlank() && customTags.size < MAX_ANIMAL_TAGS,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("editor_add_tag_button")
                        ) {
                            Text(
                                text = strings.addBtn,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    tagInputError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("editor_tag_error")
                        )
                    }

                    // Quick-add preset suggestion chips
                    Text(
                        text = strings.tagSuggestionsLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        strings.presetTags.forEach { preset ->
                            val cleanPreset = normalizeSingleTag(preset)
                            val alreadySelected = customTags.any { it.equals(cleanPreset, ignoreCase = true) }
                            FilterChip(
                                selected = alreadySelected,
                                onClick = {
                                    tagInputError = null
                                    if (alreadySelected) {
                                        customTags.removeAll { it.equals(cleanPreset, ignoreCase = true) }
                                    } else if (customTags.size >= MAX_ANIMAL_TAGS) {
                                        tagInputError = strings.tagLimitError
                                    } else {
                                        customTags.add(cleanPreset)
                                    }
                                },
                                label = {
                                    Text(
                                        text = if (alreadySelected) "#$cleanPreset" else "+ #$cleanPreset",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag("editor_preset_tag_${cleanPreset.lowercase()}")
                            )
                        }
                    }

                    if (customTags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.testTag("editor_selected_tags_list")
                        ) {
                            customTags.forEach { tag ->
                                InputChip(
                                    selected = true,
                                    onClick = {
                                        customTags.remove(tag)
                                        tagInputError = null
                                    },
                                    label = { Text("#$tag") },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = strings.cancel,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("editor_tag_chip_${tag.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // Urgent Adoption toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.fieldUrgentAdoption,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = urgentAdoption,
                        onCheckedChange = { urgentAdoption = it },
                        modifier = Modifier.testTag("editor_urgent_switch")
                    )
                }

                if (urgentAdoption) {
                    OutlinedTextField(
                        value = urgentReason,
                        onValueChange = { urgentReason = it },
                        label = { Text(strings.fieldUrgentReason) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_urgent_reason_input")
                    )
                }
            }

            // 3. Location Picker Section
            SectionCard(title = strings.sectionLocation) {
                Text(
                    text = strings.tapMapToPinHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FilledTonalButton(
                    onClick = { requestCurrentGps() },
                    enabled = !locatingGps,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("editor_gps_button")
                ) {
                    if (locatingGps) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            Icons.Default.MyLocation,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (locatingGps) strings.locatingGps else strings.useMyLocation,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                InteractiveRescueMap(
                    animals = emptyList(),
                    selectedAnimalId = null,
                    centerLat = latitude,
                    centerLon = longitude,
                    initialZoom = 14,
                    pickerMode = true,
                    pickedLat = latitude,
                    pickedLon = longitude,
                    onMapTap = { lat, lon ->
                        latitude = lat
                        longitude = lon
                    },
                    onRequestMyLocation = { requestCurrentGps() },
                    enablePanGestures = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                )

                Text(
                    text = "${strings.fieldCoordinates}: ${String.format(Locale.US, "%.5f, %.5f", latitude, longitude)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = locationLabel,
                    onValueChange = { locationLabel = it },
                    label = { Text(strings.fieldLocationLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_location_label_input")
                )
            }

            // 4. Health & Vaccinations Section
            SectionCard(title = strings.sectionHealthAndMedical) {
                OutlinedTextField(
                    value = healthNotes,
                    onValueChange = { healthNotes = it },
                    label = { Text(strings.fieldHealthNotes) },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_health_input")
                )

                Text(strings.fieldVaccinations, style = MaterialTheme.typography.titleSmall)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = newVaccineInput,
                        onValueChange = { newVaccineInput = it },
                        placeholder = {
                            Text(
                                text = strings.addVaccinationHint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_vaccinations_input")
                    )
                    Button(
                        onClick = {
                            val clean = newVaccineInput.trim()
                            if (clean.isNotEmpty() && vaccinations.size < 30) {
                                vaccinations.add(clean.take(100))
                                newVaccineInput = ""
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("editor_add_vaccine_btn")
                    ) {
                        Text(strings.addBtn)
                    }
                }

                if (vaccinations.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        vaccinations.forEach { vac ->
                            InputChip(
                                selected = true,
                                onClick = { vaccinations.remove(vac) },
                                label = { Text(vac) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = strings.cancel,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // 5. AI Veterinary Medical Card Scanner Card (PDF / Scan — vet documents only)
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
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
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = strings.medicalCardTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Text(
                        text = strings.medicalCardSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                medicalDocPicker.launch(arrayOf("application/pdf", "image/*"))
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_pick_medical_card_btn")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.uploadMedicalCard, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        if (pickedMedicalUri != null) {
                            Button(
                                onClick = {
                                    onParseMedicalCard(
                                        pickedMedicalUri,
                                        medicalCardMimeType ?: "application/pdf",
                                        medicalCardName ?: "medical_card"
                                    )
                                },
                                enabled = aiParseState !is AiParseState.Parsing,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("editor_parse_ai_btn")
                            ) {
                                if (aiParseState is AiParseState.Parsing) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.parsingMedicalCard, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                } else {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.parseWithAi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    fun clearMedicalCardMetadata() {
                        medicalCardName = null
                        medicalCardMimeType = null
                        medicalCardSummary = null
                        pickedMedicalUriStr = null
                        onResetAiState()
                    }

                    if (!medicalCardName.isNullOrBlank() ||
                        !medicalCardSummary.isNullOrBlank() ||
                        existingMedicalDocs.isNotEmpty() ||
                        draftMedicalDocs.isNotEmpty()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "📎 ${medicalCardName ?: strings.medicalCardTitle}" + if (activeMedicalCardPages.size > 1) {
                                    " (${activeMedicalCardPages.size} ${strings.pagesCountSuffix})"
                                } else "",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (activeMedicalCardPages.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        viewerPages = activeMedicalCardPages
                                        viewerInitialIndex = 0
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("editor_preview_medcard_btn")
                                ) {
                                    Icon(Icons.Default.OpenInFull, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(strings.viewFullSize, maxLines = 1)
                                }
                            }
                            if (existingMedicalDocs.isEmpty() && draftMedicalDocs.isEmpty()) {
                                IconButton(
                                    onClick = { clearMedicalCardMetadata() },
                                    modifier = Modifier.testTag("editor_clear_medcard_btn")
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = strings.removeMedicalDoc,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (existingMedicalDocs.isNotEmpty() || draftMedicalDocs.isNotEmpty()) {
                        val totalMedDocs = existingMedicalDocs.size + draftMedicalDocs.size
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.testTag("editor_medcard_docs_row")
                        ) {
                            itemsIndexed(existingMedicalDocs, key = { _, it -> "existing_med_${it.id}" }) { index, existingDoc ->
                                Box(modifier = Modifier.size(96.dp)) {
                                    if (!existingDoc.dataBase64.isNullOrBlank()) {
                                        Base64PhotoBox(
                                            base64 = existingDoc.dataBase64,
                                            contentDescription = existingDoc.fileName.ifBlank { strings.medicalCardTitle },
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(14.dp))
                                                .testTag("editor_existing_medcard_$index")
                                                .clickable {
                                                    viewerPages = activeMedicalCardPages
                                                    viewerInitialIndex = index
                                                }
                                        )
                                    } else {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surface,
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .testTag("editor_existing_medcard_$index")
                                                .clickable {
                                                    viewerPages = activeMedicalCardPages
                                                    viewerInitialIndex = index
                                                }
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                                modifier = Modifier.padding(8.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Description,
                                                    contentDescription = existingDoc.fileName.ifBlank { strings.medicalCardTitle },
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = existingDoc.fileName.ifBlank { "PDF" },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    if (totalMedDocs > 1) {
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.65f),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(6.dp)
                                        ) {
                                            Text(
                                                text = "${index + 1}/$totalMedDocs",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }

                                    if (canDeleteExistingMedia(existingDoc)) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .minimumInteractiveComponentSize()
                                                .testTag("editor_remove_existing_medcard_$index")
                                                .clickable {
                                                    if (existingDoc.id !in removedExistingMediaIds) {
                                                        removedExistingMediaIds.add(existingDoc.id)
                                                    }
                                                    val remainingExisting = existingMedicalDocs.count { it.id != existingDoc.id }
                                                    if (remainingExisting == 0 && draftMedicalDocs.isEmpty()) {
                                                        clearMedicalCardMetadata()
                                                    }
                                                }
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.72f))
                                            ) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = strings.removeMedicalDoc,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            itemsIndexed(draftMedicalDocs, key = { _, it -> "draft_med_${it.id}" }) { index, draftDoc ->
                                val viewerIdx = existingMedicalDocs.size + index
                                Box(modifier = Modifier.size(96.dp)) {
                                    if (!draftDoc.dataBase64.isNullOrBlank()) {
                                        Base64PhotoBox(
                                            base64 = draftDoc.dataBase64,
                                            contentDescription = draftDoc.fileName.ifBlank { strings.medicalCardTitle },
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(14.dp))
                                                .testTag("editor_draft_medcard_$index")
                                                .clickable {
                                                    viewerPages = activeMedicalCardPages
                                                    viewerInitialIndex = viewerIdx
                                                }
                                        )
                                    } else {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surface,
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .testTag("editor_draft_medcard_$index")
                                                .clickable {
                                                    viewerPages = activeMedicalCardPages
                                                    viewerInitialIndex = viewerIdx
                                                }
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                                modifier = Modifier.padding(8.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Description,
                                                    contentDescription = draftDoc.fileName.ifBlank { strings.medicalCardTitle },
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = draftDoc.fileName.ifBlank { "PDF" },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    if (totalMedDocs > 1) {
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.65f),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(6.dp)
                                        ) {
                                            Text(
                                                text = "${viewerIdx + 1}/$totalMedDocs",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }

                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .minimumInteractiveComponentSize()
                                            .testTag("editor_remove_draft_medcard_$index")
                                            .clickable {
                                                removeDraft(draftDoc)
                                                val remainingDrafts = draftMedicalDocs.count { it.id != draftDoc.id }
                                                if (existingMedicalDocs.isEmpty() && remainingDrafts == 0) {
                                                    clearMedicalCardMetadata()
                                                }
                                            }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.72f))
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = strings.removeMedicalDoc,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    when (aiParseState) {
                        is AiParseState.Success -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = StatusPlacedGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = strings.aiParsedSuccess,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusPlacedGreen,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        is AiParseState.Error -> {
                            AiParseErrorBanner(
                                rawMessage = aiParseState.message,
                                errorPrefix = strings.aiParseErrorPrefix,
                                onRetry = if (pickedMedicalUri != null) {
                                    {
                                        onParseMedicalCard(
                                            pickedMedicalUri,
                                            medicalCardMimeType ?: "application/pdf",
                                            medicalCardName ?: "medical_card"
                                        )
                                    }
                                } else null,
                                messageTestTag = "editor_ai_error_message",
                                retryButtonTestTag = "editor_ai_retry_btn"
                            )
                        }
                        else -> Unit
                    }
                }
            }

            // Save Button
            Button(
                onClick = {
                    if (name.trim().isEmpty()) {
                        validationError = strings.nameRequiredError
                        return@Button
                    }
                    val trimmedVideoLink = videoLink.trim()
                    if (trimmedVideoLink.isNotEmpty() && !isValidWebUrl(trimmedVideoLink)) {
                        videoLinkError = strings.invalidVideoUrlError
                        return@Button
                    }
                    val removedPhotoIds = existingMedia
                        .filter { it.resolvedMediaType() == MediaType.PHOTO && it.id in removedExistingMediaIds }
                    val coverPhoto = remainingExistingPhotos.firstOrNull()?.dataBase64
                        ?: draftPhotos.firstOrNull()?.dataBase64
                        ?: if (removedPhotoIds.isEmpty() && !legacyCoverRemoved) existingAnimal?.coverPhotoBase64 else null
                    val finalTags = syncSterilizationTags(
                        sanitizeAnimalTags(customTags.toList() + parseTagInputBatch(newTagInput)),
                        sterilizationStatus
                    )
                    val record = AnimalRecord(
                        id = existingAnimal?.id ?: "",
                        name = name.trim(),
                        species = species.name,
                        status = status.name,
                        shelterName = if (status == AnimalStatus.IN_SHELTER) shelterName.trim() else "",
                        adopterName = if (status == AnimalStatus.PLACED) adopterName.trim() else "",
                        adopterPhone = if (status == AnimalStatus.PLACED) adopterPhone.trim() else "",
                        adopterAddress = if (status == AnimalStatus.PLACED) adopterAddress.trim() else "",
                        fosterName = if (status == AnimalStatus.IN_FOSTER) fosterName.trim() else "",
                        fosterPhone = if (status == AnimalStatus.IN_FOSTER) fosterPhone.trim() else "",
                        fosterAddress = if (status == AnimalStatus.IN_FOSTER) fosterAddress.trim() else "",
                        age = age.trim(),
                        sex = sex.name,
                        sterilizationStatus = sterilizationStatus.wireValue,
                        tagNumber = normalizeEarTagId(tagNumber).orEmpty(),
                        tags = finalTags,
                        healthNotes = healthNotes.trim(),
                        vaccinations = vaccinations.toList(),
                        urgentAdoption = urgentAdoption,
                        urgentReason = urgentReason.trim(),
                        latitude = latitude,
                        longitude = longitude,
                        locationLabel = locationLabel.trim(),
                        teamId = if (isPendingUser) null else teamPrivacyState.teamId,
                        isPrivate = if (isPendingUser || teamPrivacyState.teamId == null) false else teamPrivacyState.isPrivate,
                        isArchived = existingAnimal?.isArchived ?: false,
                        medicalCardName = medicalCardName,
                        medicalCardMimeType = medicalCardMimeType,
                        medicalCardSummary = medicalCardSummary,
                        coverPhotoBase64 = coverPhoto,
                        videoLink = trimmedVideoLink.takeIf { it.isNotBlank() },
                        createdByUid = existingAnimal?.createdByUid ?: "",
                        createdByName = existingAnimal?.createdByName ?: "",
                        createdByEmail = existingAnimal?.createdByEmail ?: "",
                        updatedByUid = existingAnimal?.updatedByUid ?: "",
                        updatedByName = existingAnimal?.updatedByName ?: "",
                        createdAt = existingAnimal?.createdAt,
                        updatedAt = existingAnimal?.updatedAt,
                        updateHistory = existingAnimal?.updateHistory ?: emptyList()
                    )
                    val removedIds = removedExistingMediaIds.toList()
                    val removedPaths = existingMedia
                        .filter { it.id in removedIds }
                        .mapNotNull { it.localUri }
                    if (onSaveWithRemovals != null) {
                        onSaveWithRemovals(
                            record,
                            activeMediaDrafts.toList(),
                            existingPhotosCount,
                            existingVideosCount,
                            removedIds,
                            removedPaths
                        )
                    } else {
                        onSave(record, activeMediaDrafts.toList(), existingPhotosCount, existingVideosCount)
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("editor_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(strings.saving)
                } else {
                    Text(strings.save, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(84.dp))
        }
    }

    if (showVoiceSheet) {
        VoiceIntakeSheet(
            voiceParseState = voiceParseState,
            onParseTranscript = { spoken ->
                onParseVoiceTranscript?.invoke(spoken)
            },
            onDismiss = {
                showVoiceSheet = false
                onResetVoiceState?.invoke()
            }
        )
    }

    viewerPages?.let { pages ->
        FullScreenMediaViewer(
            pages = pages,
            initialPage = viewerInitialIndex,
            onDismiss = { viewerPages = null },
            onShowMessage = onShowMessage
        )
    }

    if (showMakePublicConfirm) {
        AlertDialog(
            onDismissRequest = { showMakePublicConfirm = false },
            modifier = Modifier.testTag("editor_public_confirm_dialog"),
            title = { Text(strings.teamOnlyToggle) },
            text = { Text(strings.teamOnlyConfirmPublic) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showMakePublicConfirm = false
                        isPrivate = false
                    },
                    modifier = Modifier.testTag("editor_public_confirm_btn")
                ) {
                    Text(strings.makePublicAction)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showMakePublicConfirm = false },
                    modifier = Modifier.testTag("editor_public_cancel_btn")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}
