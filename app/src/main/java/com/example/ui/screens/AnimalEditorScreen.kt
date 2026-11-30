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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.MediaProcessor
import com.example.localization.LocalAppStrings
import com.example.model.AnimalMedia
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.MediaType
import com.example.model.PendingMediaDraft
import com.example.ui.components.Base64PhotoBox
import com.example.ui.components.InteractiveRescueMap
import com.example.ui.components.StatusDropdownPill
import com.example.ui.components.isValidWebUrl
import com.example.ui.theme.StatusPlacedGreen
import com.example.viewmodel.AiParseState
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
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
    onShowMessage: (String) -> Unit = {}
) {
    BackHandler(onBack = onBack)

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
    var age by rememberSaveable { mutableStateOf(existingAnimal?.age ?: "") }
    var sexName by rememberSaveable { mutableStateOf((existingAnimal?.resolvedSex() ?: AnimalSex.UNKNOWN).name) }
    var tagNumber by rememberSaveable { mutableStateOf(existingAnimal?.tagNumber ?: "") }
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

    val species = AnimalSpecies.fromRaw(speciesName)
    val status = AnimalStatus.fromRaw(statusName)
    val sex = AnimalSex.fromRaw(sexName)
    val pickedMedicalUri = pickedMedicalUriStr?.let { runCatching { Uri.parse(it) }.getOrNull() }

    val localMediaDrafts = remember { mutableStateListOf<PendingMediaDraft>() }
    val activeMediaDrafts: List<PendingMediaDraft> = draftMedia ?: localMediaDrafts
    val existingPhotosCount = remember(existingMedia) {
        existingMedia.count { it.resolvedMediaType() == MediaType.PHOTO }
    }
    val existingVideosCount = remember(existingMedia) {
        existingMedia.count { it.resolvedMediaType() == MediaType.VIDEO }
    }

    fun addDraft(draft: PendingMediaDraft) {
        if (onAddDraftMedia != null) {
            onAddDraftMedia(draft, existingPhotosCount)
        } else {
            when (draft.mediaType) {
                MediaType.PHOTO -> {
                    if (localMediaDrafts.count { it.mediaType == MediaType.PHOTO } + existingPhotosCount < 12) {
                        localMediaDrafts.add(draft)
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

    fun removeDraft(draft: PendingMediaDraft) {
        if (onRemoveDraftMedia != null) {
            onRemoveDraftMedia(draft)
        } else {
            localMediaDrafts.remove(draft)
            if (draft.mediaType == MediaType.VIDEO) {
                MediaProcessor.deleteLocalVideoIfManaged(context, draft.localUri)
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
            if (parsed.tagNumber.isNotBlank()) tagNumber = parsed.tagNumber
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

    // Zero-permission Photo Picker (multiple photos — supports 3+ photos cleanly!)
    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        scope.launch {
            uris.forEach { uri ->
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

    // Zero-permission SAF Document Picker for PDF or Image medical card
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
                MediaProcessor.processMedicalCardThumbnail(context, uri, mime).onSuccess { draft ->
                    addDraft(draft)
                }
            }
        }
    }

    fun fetchEditorGps() {
        locatingGps = true
        fusedLocationClient.lastLocation
            .addOnSuccessListener { loc ->
                if (loc != null) {
                    locatingGps = false
                    latitude = loc.latitude
                    longitude = loc.longitude
                } else {
                    val tokenSource = CancellationTokenSource()
                    fusedLocationClient.getCurrentLocation(
                        Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                        tokenSource.token
                    ).addOnSuccessListener { fresh ->
                        locatingGps = false
                        if (fresh != null) {
                            latitude = fresh.latitude
                            longitude = fresh.longitude
                        } else {
                            onShowMessage(strings.locationUnavailable)
                        }
                    }.addOnFailureListener {
                        locatingGps = false
                        onShowMessage(strings.locationUnavailable)
                    }
                }
            }
            .addOnFailureListener {
                locatingGps = false
                onShowMessage(strings.locationUnavailable)
            }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            fetchEditorGps()
        } else {
            onShowMessage(strings.locationPermissionDenied)
        }
    }

    fun requestCurrentGps() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            fetchEditorGps()
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    val totalPhotoCount = existingPhotosCount + activeMediaDrafts.count { it.mediaType == MediaType.PHOTO }
    val draftPhotos = activeMediaDrafts.filter { it.mediaType == MediaType.PHOTO }
    val draftVideos = activeMediaDrafts.filter { it.mediaType == MediaType.VIDEO }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (existingAnimal == null) strings.addAnimal else strings.editAnimal)
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_btn")) {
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // 1. AI Medical Card Scanner Card (PDF / Image)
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
                            Text(strings.uploadMedicalCard, maxLines = 1)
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
                                    Text(strings.parsingMedicalCard, maxLines = 1)
                                } else {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.parseWithAi, maxLines = 1)
                                }
                            }
                        }
                    }

                    if (!medicalCardName.isNullOrBlank()) {
                        Text(
                            text = "📎 $medicalCardName",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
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
                            Text(
                                text = "${strings.aiParseErrorPrefix}${aiParseState.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        else -> Unit
                    }
                }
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
                    supportingText = validationError?.let { err -> { Text(err) } },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_name_input")
                )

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

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = age,
                        onValueChange = { age = it },
                        label = { Text(strings.fieldAge) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_age_input")
                    )
                    OutlinedTextField(
                        value = tagNumber,
                        onValueChange = { tagNumber = it },
                        label = { Text(strings.fieldTagNumber) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_tag_input")
                    )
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
                        .testTag("editor_gps_btn")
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
                        placeholder = { Text(strings.addVaccinationHint) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_vaccine_input")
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
                        modifier = Modifier.testTag("editor_add_vaccine_btn")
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

            // 5. Photos (3+ recommended) & Video Section
            SectionCard(title = strings.sectionMedia) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${strings.photosTitle} ($totalPhotoCount / 3+)",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (totalPhotoCount >= 3) StatusPlacedGreen else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = strings.photosRecommendedHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            multiPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("editor_add_photos_btn")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.addPhotos)
                    }
                }

                if (draftPhotos.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(draftPhotos, key = { it.id }) { draft ->
                            Box(modifier = Modifier.size(92.dp)) {
                                Base64PhotoBox(
                                    base64 = draft.dataBase64,
                                    contentDescription = draft.fileName,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(14.dp))
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .minimumInteractiveComponentSize()
                                        .clickable { removeDraft(draft) }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.7f))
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
                    val coverPhoto = existingAnimal?.coverPhotoBase64
                        ?: draftPhotos.firstOrNull()?.dataBase64
                    val record = AnimalRecord(
                        id = existingAnimal?.id ?: "",
                        name = name.trim(),
                        species = species.name,
                        status = status.name,
                        shelterName = if (status == AnimalStatus.IN_SHELTER) shelterName.trim() else "",
                        age = age.trim(),
                        sex = sex.name,
                        tagNumber = tagNumber.trim(),
                        healthNotes = healthNotes.trim(),
                        vaccinations = vaccinations.toList(),
                        urgentAdoption = urgentAdoption,
                        urgentReason = urgentReason.trim(),
                        latitude = latitude,
                        longitude = longitude,
                        locationLabel = locationLabel.trim(),
                        medicalCardName = medicalCardName,
                        medicalCardMimeType = medicalCardMimeType,
                        medicalCardSummary = medicalCardSummary,
                        coverPhotoBase64 = coverPhoto,
                        videoLink = trimmedVideoLink.takeIf { it.isNotBlank() }
                    )
                    onSave(record, activeMediaDrafts.toList(), existingPhotosCount, existingVideosCount)
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("editor_save_btn")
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

            Spacer(Modifier.height(24.dp))
        }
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
