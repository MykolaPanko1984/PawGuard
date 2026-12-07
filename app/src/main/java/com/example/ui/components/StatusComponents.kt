package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.MediaProcessor
import com.example.localization.AppLanguage
import com.example.localization.AppStrings
import com.example.localization.LocalAppStrings
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalStatus
import com.example.model.AccountAccessState
import com.example.model.SterilizationStatus
import com.example.model.SyncBadgeState
import com.example.ui.theme.SexFemaleBg
import com.example.ui.theme.SexFemaleRose
import com.example.ui.theme.SexMaleBg
import com.example.ui.theme.SexMaleBlue
import com.example.ui.theme.StatusFosterBg
import com.example.ui.theme.StatusFosterBlue
import com.example.ui.theme.StatusPlacedBg
import com.example.ui.theme.StatusPlacedGreen
import com.example.ui.theme.StatusShelterBg
import com.example.ui.theme.StatusShelterYellow
import com.example.ui.theme.StatusStreetBg
import com.example.ui.theme.StatusStreetRed
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Locale

private val base64BitmapCache = LruCache<String, Bitmap>(24)

private fun bitmapCacheKey(base64: String): String =
    "${base64.length}:${base64.hashCode()}:${base64.take(24)}:${base64.takeLast(24)}"

/**
 * Strict web URL validator allowing only http:// and https:// URLs with a non-blank host.
 * Prevents unsafe URI schemes (javascript:, file:, content:, intent:, tel:, etc.).
 */
fun isValidWebUrl(raw: String?): Boolean {
    val trimmed = raw?.trim() ?: return false
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return false
    return try {
        val uri = URI(trimmed)
        val scheme = uri.scheme?.lowercase(Locale.US)
        (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
    } catch (_: Exception) {
        false
    }
}

fun AnimalStatus.accentColor(): Color = when (this) {
    AnimalStatus.PLACED -> StatusPlacedGreen
    AnimalStatus.IN_SHELTER -> StatusShelterYellow
    AnimalStatus.IN_FOSTER -> StatusFosterBlue
    AnimalStatus.ON_STREET -> StatusStreetRed
}

fun AnimalStatus.containerColor(): Color = when (this) {
    AnimalStatus.PLACED -> StatusPlacedBg
    AnimalStatus.IN_SHELTER -> StatusShelterBg
    AnimalStatus.IN_FOSTER -> StatusFosterBg
    AnimalStatus.ON_STREET -> StatusStreetBg
}

@Composable
fun StatusDropdownPill(
    status: AnimalStatus,
    enabled: Boolean,
    onStatusSelected: (AnimalStatus) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "status_dropdown"
) {
    val strings = LocalAppStrings.current
    var expanded by remember { mutableStateOf(false) }
    val accent = status.accentColor()
    val container = status.containerColor()

    Box(modifier = modifier) {
        Surface(
            color = container,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag)
                .clip(RoundedCornerShape(50))
                .clickable(enabled = enabled) { expanded = true }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = status.label(strings),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (enabled) {
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = strings.fieldStatus,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        @OptIn(ExperimentalComposeUiApi::class)
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.semantics { testTagsAsResourceId = true }
        ) {
            AnimalStatus.entries.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(option.accentColor())
                            )
                            Text(
                                text = option.label(strings),
                                fontWeight = if (option == status) FontWeight.Bold else FontWeight.Normal,
                                color = option.accentColor()
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onStatusSelected(option)
                    },
                    modifier = Modifier.testTag("status_option_${option.name.lowercase()}")
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ShelterNameDialog(
    initialShelterName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var shelterDraft by remember(initialShelterName) { mutableStateOf(initialShelterName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(strings.shelterDialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.shelterDialogHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = shelterDraft,
                    onValueChange = { shelterDraft = it.take(150) },
                    label = { Text(strings.fieldShelterName) },
                    placeholder = { Text(strings.shelterNamePlaceholder) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_shelter_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(shelterDraft.trim()) },
                modifier = Modifier.testTag("dialog_shelter_save_btn")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dialog_shelter_cancel_btn")
            ) {
                Text(strings.cancel)
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .widthIn(max = 420.dp)
            .semantics { testTagsAsResourceId = true }
            .testTag("shelter_name_dialog")
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AdopterInfoDialog(
    initialName: String,
    initialPhone: String,
    initialAddress: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, phone: String, address: String) -> Unit
) {
    val strings = LocalAppStrings.current
    var nameDraft by remember(initialName) { mutableStateOf(initialName) }
    var phoneDraft by remember(initialPhone) { mutableStateOf(initialPhone) }
    var addressDraft by remember(initialAddress) { mutableStateOf(initialAddress) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(strings.adopterDialogTitle) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = strings.adopterDialogHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it.take(120) },
                    label = { Text(strings.fieldAdopterName) },
                    placeholder = { Text(strings.adopterNamePlaceholder) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_adopter_name_input")
                )
                OutlinedTextField(
                    value = phoneDraft,
                    onValueChange = { phoneDraft = it.take(40) },
                    label = { Text(strings.fieldAdopterPhone) },
                    placeholder = { Text(strings.adopterPhonePlaceholder) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_adopter_phone_input")
                )
                OutlinedTextField(
                    value = addressDraft,
                    onValueChange = { addressDraft = it.take(250) },
                    label = { Text(strings.fieldAdopterAddress) },
                    placeholder = { Text(strings.adopterAddressPlaceholder) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_adopter_address_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        nameDraft.trim(),
                        phoneDraft.trim(),
                        addressDraft.trim()
                    )
                },
                modifier = Modifier.testTag("dialog_adopter_save_btn")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dialog_adopter_cancel_btn")
            ) {
                Text(strings.cancel)
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .widthIn(max = 440.dp)
            .semantics { testTagsAsResourceId = true }
            .testTag("adopter_info_dialog")
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FosterInfoDialog(
    initialName: String,
    initialPhone: String,
    initialAddress: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, phone: String, address: String) -> Unit
) {
    val strings = LocalAppStrings.current
    var nameDraft by remember(initialName) { mutableStateOf(initialName) }
    var phoneDraft by remember(initialPhone) { mutableStateOf(initialPhone) }
    var addressDraft by remember(initialAddress) { mutableStateOf(initialAddress) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(strings.fosterDialogTitle) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = strings.fosterDialogHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it.take(120) },
                    label = { Text(strings.fieldFosterName) },
                    placeholder = { Text(strings.fosterNamePlaceholder) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_foster_name_input")
                )
                OutlinedTextField(
                    value = phoneDraft,
                    onValueChange = { phoneDraft = it.take(40) },
                    label = { Text(strings.fieldFosterPhone) },
                    placeholder = { Text(strings.fosterPhonePlaceholder) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_foster_phone_input")
                )
                OutlinedTextField(
                    value = addressDraft,
                    onValueChange = { addressDraft = it.take(250) },
                    label = { Text(strings.fieldFosterAddress) },
                    placeholder = { Text(strings.fosterAddressPlaceholder) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_foster_address_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        nameDraft.trim(),
                        phoneDraft.trim(),
                        addressDraft.trim()
                    )
                },
                modifier = Modifier.testTag("dialog_foster_save_btn")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dialog_foster_cancel_btn")
            ) {
                Text(strings.cancel)
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .widthIn(max = 440.dp)
            .semantics { testTagsAsResourceId = true }
            .testTag("foster_info_dialog")
    )
}

@Composable
fun ApprovedAccountSyncStatusChip(
    accountStatus: AccountAccessState,
    syncState: SyncBadgeState,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    if (accountStatus == AccountAccessState.APPROVED) {
        SyncStatusChip(syncState = syncState, modifier = modifier, compact = compact)
    }
}

@Composable
fun SyncStatusChip(
    syncState: SyncBadgeState,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val strings = LocalAppStrings.current
    val (label, icon, tint, bg) = when (syncState) {
        SyncBadgeState.ONLINE_SYNCED -> Quad(
            strings.syncOnline,
            Icons.Default.CloudDone,
            StatusPlacedGreen,
            StatusPlacedBg
        )
        SyncBadgeState.SYNCING_PENDING -> Quad(
            strings.syncPending,
            Icons.Default.CloudSync,
            StatusShelterYellow,
            StatusShelterBg
        )
        SyncBadgeState.OFFLINE_QUEUED -> Quad(
            strings.syncOffline,
            Icons.Default.CloudOff,
            StatusStreetRed,
            StatusStreetBg
        )
    }

    val showText = !compact

    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        modifier = modifier.testTag("sync_status_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(
                horizontal = if (showText) 8.dp else 7.dp,
                vertical = if (showText) 4.dp else 6.dp
            )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(15.dp)
            )
            if (showText) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = tint,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun LanguageTogglePill(
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier,
    buttonTagPrefix: String? = null
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(50),
        modifier = modifier.testTag("language_toggle_pill")
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppLanguage.entries.forEach { lang ->
                val selected = lang == currentLanguage
                val itemTag = if (buttonTagPrefix != null) {
                    "${buttonTagPrefix}_${lang.code}_button"
                } else {
                    "lang_btn_${lang.code}"
                }
                Surface(
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .heightIn(min = 32.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { onLanguageChange(lang) }
                        .testTag(itemTag)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (lang == AppLanguage.EN) "EN" else "УКР",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun Base64PhotoBox(
    base64: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    onDimensions: ((Int, Int) -> Unit)? = null
) {
    val cachedBitmap = remember(base64) {
        if (base64.isNullOrBlank()) null else base64BitmapCache.get(bitmapCacheKey(base64))
    }
    val bitmap by produceState<Bitmap?>(initialValue = cachedBitmap, key1 = base64) {
        if (base64.isNullOrBlank()) {
            value = null
            return@produceState
        }
        val key = bitmapCacheKey(base64)
        val existing = base64BitmapCache.get(key)
        if (existing != null) {
            value = existing
            return@produceState
        }
        val decoded = withContext(Dispatchers.Default) {
            MediaProcessor.decodeBase64Bitmap(base64)
        }
        if (decoded != null) {
            base64BitmapCache.put(key, decoded)
        }
        value = decoded
    }

    LaunchedEffect(bitmap) {
        bitmap?.let { onDimensions?.invoke(it.width, it.height) }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Icon(
                imageVector = Icons.Default.Pets,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

fun buildUrgentAnimalShareIntent(animal: AnimalRecord, strings: AppStrings): Intent {
    val mapsUrl = String.format(
        Locale.US,
        "https://maps.google.com/?q=%.5f,%.5f",
        animal.latitude,
        animal.longitude
    )
    val text = buildString {
        if (animal.urgentAdoption) {
            appendLine("⚠️ ${strings.shareTemplateHeader} ⚠️")
        }
        appendLine("${animal.name} (${animal.resolvedSpecies().label(strings)}, ${animal.resolvedSex().label(strings)}, ${animal.age.ifBlank { "-" }})")
        appendLine("${strings.shareTemplateStatus}: ${animal.resolvedStatus().label(strings)}")
        if (animal.resolvedStatus() == AnimalStatus.IN_SHELTER && animal.shelterName.isNotBlank()) {
            appendLine("${strings.shelterLabelPrefix}: ${animal.shelterName}")
        }
        if (animal.tagNumber.isNotBlank()) {
            appendLine("${strings.shareTemplateTag}: ${animal.tagNumber}")
        }
        if (animal.urgentReason.isNotBlank()) {
            appendLine("${strings.shareTemplateNote}: ${animal.urgentReason}")
        }
        if (animal.healthNotes.isNotBlank()) {
            appendLine("${strings.shareTemplateHealth}: ${animal.healthNotes}")
        }
        appendLine("${strings.shareTemplateLocation}: ${animal.locationLabel.ifBlank { "${animal.latitude}, ${animal.longitude}" }}")
        appendLine("${strings.shareTemplateMap}: $mapsUrl")
        appendLine()
        append(strings.shareTemplateFooter)
    }

    return Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "${strings.appName}: ${animal.name}")
        putExtra(Intent.EXTRA_TEXT, text)
    }
}

fun shareUrgentAnimalIntent(context: Context, animal: AnimalRecord, strings: AppStrings): Boolean {
    val intent = buildUrgentAnimalShareIntent(animal, strings)
    val chooser = Intent.createChooser(intent, strings.shareUrgent).apply {
        if (context !is Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    return try {
        context.startActivity(chooser)
        true
    } catch (_: Exception) {
        false
    }
}

fun openInExternalMaps(context: Context, lat: Double, lon: Double, label: String): Boolean {
    val encoded = Uri.encode(label.ifBlank { "PawGuard Pin" })
    val geoUri = Uri.parse(String.format(Locale.US, "geo:%.5f,%.5f?q=%.5f,%.5f(%s)", lat, lon, lat, lon, encoded))
    val geoIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return try {
        context.startActivity(geoIntent)
        true
    } catch (_: Exception) {
        val webUri = Uri.parse(String.format(Locale.US, "https://maps.google.com/?q=%.5f,%.5f", lat, lon))
        val webIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(webIntent)
            true
        } catch (_: Exception) {
            false
        }
    }
}

fun formatRecordDateTime(timestamp: Timestamp?, language: AppLanguage, fallback: String): String {
    if (timestamp == null) return fallback
    val locale = if (language == AppLanguage.UK) Locale("uk", "UA") else Locale.US
    val pattern = if (language == AppLanguage.UK) "dd MMM yyyy, HH:mm" else "MMM dd, yyyy • HH:mm"
    return SimpleDateFormat(pattern, locale).format(timestamp.toDate())
}

fun formatRecordShortDate(timestamp: Timestamp?, language: AppLanguage): String? {
    if (timestamp == null) return null
    val locale = if (language == AppLanguage.UK) Locale("uk", "UA") else Locale.US
    val pattern = if (language == AppLanguage.UK) "dd MMM yyyy" else "MMM dd, yyyy"
    return SimpleDateFormat(pattern, locale).format(timestamp.toDate())
}

@Composable
fun AnimalTagBadge(
    tag: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false
) {
    val label = if (tag.startsWith("#") || tag.startsWith("+")) tag else "#$tag"
    Surface(
        color = if (emphasized) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(50),
        border = BorderStroke(
            width = 0.75.dp,
            color = if (emphasized) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Medium,
            color = if (emphasized) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun SterilizationStatusBadge(
    status: SterilizationStatus,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val (bg, fg, borderColor) = when (status) {
        SterilizationStatus.STERILIZED -> Triple(
            StatusPlacedBg,
            StatusPlacedGreen,
            StatusPlacedGreen.copy(alpha = 0.4f)
        )
        SterilizationStatus.NOT_STERILIZED -> Triple(
            StatusShelterBg,
            StatusShelterYellow,
            StatusShelterYellow.copy(alpha = 0.45f)
        )
        SterilizationStatus.UNKNOWN -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.outlineVariant
        )
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(0.75.dp, borderColor),
        modifier = modifier.testTag("sterilization_badge_${status.wireValue}")
    ) {
        Text(
            text = status.label(strings),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun AnimalSexBadge(
    sex: AnimalSex,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val (bg, fg, borderColor) = when (sex) {
        AnimalSex.MALE -> Triple(
            SexMaleBg,
            SexMaleBlue,
            SexMaleBlue.copy(alpha = 0.4f)
        )
        AnimalSex.FEMALE -> Triple(
            SexFemaleBg,
            SexFemaleRose,
            SexFemaleRose.copy(alpha = 0.4f)
        )
        AnimalSex.UNKNOWN -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.outlineVariant
        )
    }
    val prefix = when (sex) {
        AnimalSex.MALE -> "♂ "
        AnimalSex.FEMALE -> "♀ "
        AnimalSex.UNKNOWN -> ""
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(0.75.dp, borderColor),
        modifier = modifier.testTag("sex_badge_${sex.name.lowercase()}")
    ) {
        Text(
            text = "$prefix${sex.label(strings)}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

private val AGE_YEAR_PATTERN = Regex(
    pattern = "^([~≈]?\\s*\\d+(?:[.,]\\d+)?(?:\\s*\\+)?)\\s*(?:y|yr|yrs|year|years|р|рік|роки|років)?\\.?$",
    option = RegexOption.IGNORE_CASE
)

fun formatAnimalAgeCompact(rawAge: String?, yearShort: String): String {
    val trimmed = rawAge?.trim().orEmpty()
    if (trimmed.isEmpty()) return ""
    val match = AGE_YEAR_PATTERN.matchEntire(trimmed) ?: return trimmed
    val numericPart = match.groupValues[1].replace(Regex("\\s+"), "")
    return "$numericPart $yearShort"
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
