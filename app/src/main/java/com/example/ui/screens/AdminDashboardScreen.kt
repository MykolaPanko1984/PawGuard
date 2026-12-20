package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Vaccines
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.localization.LocalAppStrings
import com.example.model.ActivityLog
import com.example.model.AnimalRecord
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.UserStatus
import com.example.ui.components.AccountStatusPill
import com.example.ui.components.accentColor
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import com.example.data.TeamBadgeInfo
import com.example.model.MAX_TEAMS_LIMIT
import com.example.model.isValidTeamId
import com.example.model.normalizeTeamIdForSubmit
import com.example.model.sanitizeTeamIdInput
import com.example.model.suggestTeamIdFromName
import com.example.ui.components.resolveTeamDisplayName
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.StatusPlacedGreen
import com.example.ui.theme.StatusShelterBg
import com.example.ui.theme.StatusShelterYellow
import com.example.ui.theme.StatusStreetRed
import com.example.ui.theme.Terracotta
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun AdminDashboardScreen(
    animals: List<AnimalRecord>,
    users: List<UserProfile>,
    activityLogs: List<ActivityLog>,
    currentUserRole: UserRole,
    currentUserId: String,
    isExporting: Boolean,
    onUpdateUserRole: (UserProfile, UserRole) -> Unit,
    onExportPdf: () -> Unit,
    onExportCsv: () -> Unit,
    onApproveUser: (UserProfile) -> Unit = {},
    onBlockUser: (UserProfile, String) -> Unit = { _, _ -> },
    onUnblockUser: (UserProfile) -> Unit = {},
    teams: List<TeamBadgeInfo> = emptyList(),
    archivedAnimals: List<AnimalRecord> = emptyList(),
    archivedLoading: Boolean = false,
    showArchived: Boolean = false,
    emailLookupResult: UserProfile? = null,
    emailLookupPerformed: Boolean = false,
    onCreateTeam: ((String, String) -> Unit)? = null,
    onCreateTeamWithResult: ((String, String, (Boolean) -> Unit) -> Unit)? = null,
    onUpdateTeam: ((String, String, Boolean) -> Unit)? = null,
    onUpdateUserTeams: ((UserProfile, List<String>) -> Unit)? = null,
    onToggleShowArchived: (() -> Unit)? = null,
    onRestoreArchivedAnimal: ((AnimalRecord) -> Unit)? = null,
    onLookupUserByEmail: ((String) -> Unit)? = null,
    onClearEmailLookup: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val total = animals.size
    val urgentCount = animals.count { it.urgentAdoption }
    val vaccinatedCount = animals.count { it.vaccinations.isNotEmpty() }
    val vaccinatedPct = if (total > 0) (vaccinatedCount * 100 / total) else 0
    val dogsCount = animals.count { it.resolvedSpecies() == AnimalSpecies.DOG }
    val catsCount = animals.count { it.resolvedSpecies() == AnimalSpecies.CAT }

    val focusManager = LocalFocusManager.current
    val teamsMap = remember(teams) { teams.associateBy { it.id } }
    var userSearchQuery by remember { mutableStateOf("") }
    var userStatusFilter by remember { mutableStateOf<UserStatus?>(null) }
    var pendingBlockUser by remember { mutableStateOf<UserProfile?>(null) }
    var blockReasonDraft by remember { mutableStateOf("") }
    var newTeamIdDraft by remember { mutableStateOf("") }
    var newTeamIdManuallyEdited by remember { mutableStateOf(false) }
    var newTeamNameDraft by remember { mutableStateOf("") }
    var isCreatingTeam by remember { mutableStateOf(false) }
    var renamingTeam by remember { mutableStateOf<TeamBadgeInfo?>(null) }
    var renameTeamNameDraft by remember { mutableStateOf("") }
    var editingTeamsUser by remember { mutableStateOf<UserProfile?>(null) }
    var editingTeamsSelection by remember { mutableStateOf<Set<String>>(emptySet()) }
    val teamLimitReached = teams.size >= MAX_TEAMS_LIMIT

    val pendingUsersCount = remember(users) { users.count { it.resolvedStatus() == UserStatus.PENDING } }
    val approvedUsersCount = remember(users) { users.count { it.resolvedStatus() == UserStatus.APPROVED } }
    val blockedUsersCount = remember(users) { users.count { it.resolvedStatus() == UserStatus.BLOCKED } }
    val filteredUsers = remember(users, userSearchQuery, userStatusFilter) {
        val q = userSearchQuery.trim().lowercase()
        users.filter { user ->
            val matchesStatus = userStatusFilter == null || user.resolvedStatus() == userStatusFilter
            val matchesQuery = q.isEmpty() ||
                user.displayName.lowercase().contains(q) ||
                user.email.lowercase().contains(q)
            matchesStatus && matchesQuery
        }.sortedWith(
            compareBy<UserProfile>(
                {
                    when (it.resolvedStatus()) {
                        UserStatus.PENDING -> 0
                        UserStatus.APPROVED -> 1
                        UserStatus.BLOCKED -> 2
                    }
                },
                { it.displayName.lowercase() }
            )
        )
    }

    val statusCounts = remember(animals) {
        AnimalStatus.entries.associateWith { st ->
            animals.count { it.resolvedStatus() == st }
        }
    }

    val dateFormatter = remember(strings.language) {
        SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag(strings.language.code))
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_dashboard_screen")
    ) {
        // Header + Export Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.adminDashboardTitle,
                    style = MaterialTheme.typography.headlineMedium
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onExportPdf,
                        enabled = !isExporting,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_export_pdf_btn")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.exportPdf, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onExportCsv,
                        enabled = !isExporting,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_export_csv_btn")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.exportCsv, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // KPI Grid (2x2)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = strings.totalAnimals,
                        value = total.toString(),
                        icon = Icons.Default.Pets,
                        tint = ForestGreen,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = strings.urgentNeeds,
                        value = urgentCount.toString(),
                        icon = Icons.Default.Warning,
                        tint = StatusStreetRed,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = strings.vaccinatedRate,
                        value = "$vaccinatedPct%",
                        icon = Icons.Default.Vaccines,
                        tint = StatusPlacedGreen,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = strings.activeTeam,
                        value = if (currentUserRole == UserRole.ADMIN) users.size.toString() else "1",
                        icon = Icons.Default.People,
                        tint = Terracotta,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Status Distribution Donut & Bar Analytics Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(strings.statusDistribution, style = MaterialTheme.typography.titleMedium)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Donut Chart via Compose Canvas
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(120.dp)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val strokeWidth = 18.dp.toPx()
                                val inset = strokeWidth / 2f
                                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                                val topLeft = Offset(inset, inset)
                                if (total == 0) {
                                    drawArc(
                                        color = Color(0xFFE0D7C9),
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokeWidth)
                                    )
                                } else {
                                    var startAngle = -90f
                                    AnimalStatus.entries.forEach { st ->
                                        val count = statusCounts[st] ?: 0
                                        if (count > 0) {
                                            val sweep = (count.toFloat() / total.toFloat()) * 360f
                                            drawArc(
                                                color = st.accentColor(),
                                                startAngle = startAngle,
                                                sweepAngle = sweep,
                                                useCenter = false,
                                                topLeft = topLeft,
                                                size = arcSize,
                                                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                            )
                                            startAngle += sweep
                                        }
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = total.toString(),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = strings.navAnimals,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Legend breakdown
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            AnimalStatus.entries.forEach { st ->
                                val count = statusCounts[st] ?: 0
                                val pct = if (total > 0) (count * 100 / total) else 0
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(st.accentColor())
                                        )
                                        Text(
                                            text = st.label(strings),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Text(
                                        text = "$count ($pct%)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Dogs vs Cats ratio bar
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${strings.speciesDog}: $dogsCount",
                                style = MaterialTheme.typography.labelMedium,
                                color = ForestGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${strings.speciesCat}: $catsCount",
                                style = MaterialTheme.typography.labelMedium,
                                color = Terracotta,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            if (total > 0) {
                                val dogWeight = (dogsCount.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                Row(modifier = Modifier.fillMaxSize()) {
                                    if (dogWeight > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(dogWeight)
                                                .fillMaxSize()
                                                .background(ForestGreen)
                                        )
                                    }
                                    if (1f - dogWeight > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f - dogWeight)
                                                .fillMaxSize()
                                                .background(Terracotta)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // PawGuard v1 Teams Management Section (Admin only)
        if (currentUserRole == UserRole.ADMIN) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_teams_section")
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
                                    Icons.Default.Groups,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(strings.adminTeamsTitle, style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "${teams.size}/$MAX_TEAMS_LIMIT",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (teamLimitReached) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (teamLimitReached) {
                            Surface(
                                color = StatusShelterBg,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, StatusShelterYellow.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_teams_limit_warning")
                            ) {
                                Text(
                                    text = strings.adminTeamsLimitWarning,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = StatusShelterYellow,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (onCreateTeam != null || onCreateTeamWithResult != null) {
                            val trimmedName = newTeamNameDraft.trim()
                            val resolvedTeamId = normalizeTeamIdForSubmit(newTeamIdDraft)
                            val nameTooShort = newTeamNameDraft.isNotBlank() && trimmedName.length < 2
                            val idInvalid = newTeamIdDraft.isNotBlank() && !isValidTeamId(resolvedTeamId)
                            val idDuplicate = resolvedTeamId.isNotEmpty() && teamsMap.containsKey(resolvedTeamId)
                            val canSubmitNewTeam = !teamLimitReached &&
                                !isCreatingTeam &&
                                trimmedName.length in 2..80 &&
                                isValidTeamId(resolvedTeamId) &&
                                !idDuplicate

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = newTeamNameDraft,
                                    onValueChange = { updated ->
                                        newTeamNameDraft = updated.take(80)
                                        if (!newTeamIdManuallyEdited) {
                                            newTeamIdDraft = suggestTeamIdFromName(newTeamNameDraft)
                                        }
                                    },
                                    label = { Text(strings.adminTeamNameLabel) },
                                    singleLine = true,
                                    enabled = !teamLimitReached && !isCreatingTeam,
                                    isError = nameTooShort,
                                    supportingText = if (nameTooShort) {
                                        { Text(strings.adminTeamNameInvalidError) }
                                    } else {
                                        null
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_new_team_name_input")
                                )
                                OutlinedTextField(
                                    value = newTeamIdDraft,
                                    onValueChange = { updated ->
                                        val sanitized = sanitizeTeamIdInput(updated)
                                        newTeamIdDraft = sanitized
                                        newTeamIdManuallyEdited = sanitized.isNotEmpty()
                                    },
                                    label = { Text(strings.adminTeamIdLabel) },
                                    singleLine = true,
                                    enabled = !teamLimitReached && !isCreatingTeam,
                                    isError = idInvalid || idDuplicate,
                                    supportingText = {
                                        Text(
                                            when {
                                                idDuplicate -> strings.adminTeamAlreadyExistsError
                                                idInvalid -> strings.adminTeamIdInvalidError
                                                else -> strings.adminTeamIdHelper
                                            }
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_new_team_id_input")
                                )
                                Button(
                                    onClick = {
                                        if (canSubmitNewTeam) {
                                            val submitId = resolvedTeamId
                                            val submitName = trimmedName
                                            if (onCreateTeamWithResult != null) {
                                                isCreatingTeam = true
                                                onCreateTeamWithResult(submitId, submitName) { succeeded ->
                                                    isCreatingTeam = false
                                                    if (succeeded) {
                                                        newTeamNameDraft = ""
                                                        newTeamIdDraft = ""
                                                        newTeamIdManuallyEdited = false
                                                    }
                                                }
                                            } else {
                                                focusManager.clearFocus()
                                                onCreateTeam?.invoke(submitId, submitName)
                                                newTeamNameDraft = ""
                                                newTeamIdDraft = ""
                                                newTeamIdManuallyEdited = false
                                            }
                                        }
                                    },
                                    enabled = canSubmitNewTeam,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_create_team_btn")
                                ) {
                                    if (isCreatingTeam) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp),
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    } else {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.adminCreateTeamAction)
                                }
                            }
                        }

                        if (teams.isEmpty()) {
                            Text(
                                text = strings.teamNone,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            teams.forEach { team ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_team_row_${team.id}")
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
                                                    text = team.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.testTag("admin_team_name_${team.id}")
                                                )
                                                if (!team.isActive) {
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.errorContainer,
                                                        shape = RoundedCornerShape(50),
                                                        modifier = Modifier.testTag("admin_team_inactive_badge_${team.id}")
                                                    ) {
                                                        Text(
                                                            text = strings.adminTeamInactiveBadge,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = team.id,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (onUpdateTeam != null) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                IconButton(
                                                    onClick = {
                                                        focusManager.clearFocus()
                                                        renamingTeam = team
                                                        renameTeamNameDraft = team.name
                                                    },
                                                    modifier = Modifier.testTag("admin_rename_team_${team.id}")
                                                ) {
                                                    Icon(
                                                        Icons.Default.Edit,
                                                        contentDescription = strings.adminRenameAction,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                TextButton(
                                                    onClick = {
                                                        onUpdateTeam(team.id, team.name, !team.isActive)
                                                    },
                                                    modifier = Modifier.testTag("admin_toggle_team_${team.id}")
                                                ) {
                                                    Text(
                                                        text = if (team.isActive) strings.adminTeamDeactivateAction else strings.adminTeamReactivateAction,
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // User Directory & Moderation Section (Admin only)
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_user_directory_section")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.AdminPanelSettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(strings.userDirectoryTitle, style = MaterialTheme.typography.titleMedium)
                    }

                    if (currentUserRole != UserRole.ADMIN) {
                        Text(
                            text = "${strings.accessLevelLabel}: ${currentUserRole.label(strings)}. ${strings.adminOnlyHint}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        OutlinedTextField(
                            value = userSearchQuery,
                            onValueChange = {
                                userSearchQuery = it
                                if (it.isBlank() && emailLookupPerformed) {
                                    onClearEmailLookup?.invoke()
                                }
                            },
                            placeholder = {
                                Text(
                                    text = strings.searchUsersPlaceholder,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (userSearchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            userSearchQuery = ""
                                            onClearEmailLookup?.invoke()
                                        }
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = strings.cancel)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_user_search_input")
                        )

                        if (onLookupUserByEmail != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onLookupUserByEmail(userSearchQuery) },
                                    enabled = userSearchQuery.trim().contains("@"),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("admin_email_lookup_btn")
                                ) {
                                    Text(strings.adminFindUserAction)
                                }
                                if (emailLookupPerformed) {
                                    TextButton(
                                        onClick = { onClearEmailLookup?.invoke() },
                                        modifier = Modifier.testTag("admin_email_lookup_reset_btn")
                                    ) {
                                        Text(strings.adminShowAllUsersAction)
                                    }
                                }
                            }
                            if (emailLookupPerformed && emailLookupResult == null) {
                                Text(
                                    text = strings.noUsersMatchFilter,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("admin_email_lookup_empty")
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            FilterChip(
                                selected = userStatusFilter == null,
                                onClick = { userStatusFilter = null },
                                label = { Text("${strings.filterAllUsers} (${users.size})") },
                                modifier = Modifier.testTag("admin_user_filter_all")
                            )
                            FilterChip(
                                selected = userStatusFilter == UserStatus.PENDING,
                                onClick = {
                                    userStatusFilter = if (userStatusFilter == UserStatus.PENDING) null else UserStatus.PENDING
                                },
                                label = { Text("${strings.filterPendingUsers} ($pendingUsersCount)") },
                                modifier = Modifier.testTag("admin_user_filter_pending")
                            )
                            FilterChip(
                                selected = userStatusFilter == UserStatus.APPROVED,
                                onClick = {
                                    userStatusFilter = if (userStatusFilter == UserStatus.APPROVED) null else UserStatus.APPROVED
                                },
                                label = { Text("${strings.filterApprovedUsers} ($approvedUsersCount)") },
                                modifier = Modifier.testTag("admin_user_filter_approved")
                            )
                            FilterChip(
                                selected = userStatusFilter == UserStatus.BLOCKED,
                                onClick = {
                                    userStatusFilter = if (userStatusFilter == UserStatus.BLOCKED) null else UserStatus.BLOCKED
                                },
                                label = { Text("${strings.filterBlockedUsers} ($blockedUsersCount)") },
                                modifier = Modifier.testTag("admin_user_filter_blocked")
                            )
                        }

                        val displayedUsers = if (emailLookupPerformed) {
                            listOfNotNull(emailLookupResult)
                        } else {
                            filteredUsers
                        }

                        if (displayedUsers.isEmpty()) {
                            Text(
                                text = strings.noUsersMatchFilter,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            displayedUsers.forEach { user ->
                                UserModerationRow(
                                    user = user,
                                    isSelf = user.uid == currentUserId,
                                    teamsMap = teamsMap,
                                    dateFormatter = dateFormatter,
                                    onRoleSelected = { newRole -> onUpdateUserRole(user, newRole) },
                                    onApprove = { onApproveUser(user) },
                                    onRequestBlock = {
                                        pendingBlockUser = user
                                        blockReasonDraft = ""
                                    },
                                    onUnblock = { onUnblockUser(user) },
                                    onEditTeams = if (onUpdateUserTeams != null) {
                                        {
                                            focusManager.clearFocus()
                                            editingTeamsUser = user
                                            editingTeamsSelection = user.teamIds.toSet()
                                        }
                                    } else null
                                )
                            }
                        }
                    }
                }
            }
        }

        // PawGuard v1 Archived Animals Section (Admin only)
        if (currentUserRole == UserRole.ADMIN && onToggleShowArchived != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_archived_section")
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
                                    Icons.Default.Archive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(strings.adminArchivedFilter, style = MaterialTheme.typography.titleMedium)
                            }
                            FilterChip(
                                selected = showArchived,
                                onClick = onToggleShowArchived,
                                label = { Text(strings.adminArchivedFilter) },
                                modifier = Modifier.testTag("admin_archived_filter_toggle")
                            )
                        }

                        if (showArchived) {
                            if (archivedLoading) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(strings.loadingData, style = MaterialTheme.typography.bodySmall)
                                }
                            } else if (archivedAnimals.isEmpty()) {
                                Text(
                                    text = strings.adminArchivedEmpty,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("admin_archived_empty")
                                )
                            } else {
                                archivedAnimals.forEach { archived ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_archived_card_${archived.id}")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.padding(12.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = archived.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val teamLabel = archived.teamId?.let { resolveTeamDisplayName(it, teamsMap) }
                                                    ?: strings.teamNone
                                                Text(
                                                    text = "${archived.resolvedSpecies().label(strings)} • $teamLabel",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (onRestoreArchivedAnimal != null) {
                                                OutlinedButton(
                                                    onClick = { onRestoreArchivedAnimal(archived) },
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier.testTag("admin_restore_animal_${archived.id}")
                                                ) {
                                                    Icon(
                                                        Icons.Default.Restore,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(strings.adminRestoreAction)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Activity Audit Log Header
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = if (currentUserRole == UserRole.ADMIN) strings.activityLogTitle else strings.yourActivityTitle,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        if (activityLogs.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.noActivityYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(activityLogs, key = { it.id }) { log ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${log.actorName} (${log.resolvedRole().label(strings)})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = log.createdAt?.toDate()?.let { dateFormatter.format(it) } ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${strings.actionLabel(log.action)} • ${log.targetName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (log.details.isNotBlank()) {
                            Text(
                                text = log.details,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    pendingBlockUser?.let { target ->
        @OptIn(ExperimentalComposeUiApi::class)
        AlertDialog(
            onDismissRequest = { pendingBlockUser = null },
            modifier = Modifier.semantics { testTagsAsResourceId = true },
            title = { Text(strings.blockUserDialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${target.displayName} (${target.email})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = strings.blockUserDialogBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = blockReasonDraft,
                        onValueChange = { if (it.length <= 300) blockReasonDraft = it },
                        placeholder = { Text(strings.blockReasonPlaceholder) },
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("block_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val reason = blockReasonDraft.trim()
                        pendingBlockUser = null
                        onBlockUser(target, reason)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_block_user_btn")
                ) {
                    Text(strings.blockAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBlockUser = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    renamingTeam?.let { target ->
        @OptIn(ExperimentalComposeUiApi::class)
        AlertDialog(
            onDismissRequest = { renamingTeam = null },
            modifier = Modifier
                .semantics { testTagsAsResourceId = true }
                .testTag("admin_rename_team_dialog"),
            title = { Text(strings.adminRenameAction) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.adminTeamNameLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = renameTeamNameDraft,
                        onValueChange = { renameTeamNameDraft = it.replace("\n", " ").take(80) },
                        placeholder = { Text(strings.adminTeamNameLabel) },
                        maxLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_rename_team_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanName = renameTeamNameDraft.trim()
                        if (cleanName.length in 2..80) {
                            onUpdateTeam?.invoke(target.id, cleanName, target.isActive)
                            renamingTeam = null
                        }
                    },
                    enabled = renameTeamNameDraft.trim().length in 2..80,
                    modifier = Modifier.testTag("admin_rename_team_save_btn")
                ) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingTeam = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    editingTeamsUser?.let { target ->
        val selectableTeams = remember(teams, target.teamIds) {
            val active = teams.filter { it.isActive }
            val assignedInactive = target.teamIds.mapNotNull { id ->
                teamsMap[id]?.takeIf { !it.isActive }
            }
            (active + assignedInactive).distinctBy { it.id }
        }
        @OptIn(ExperimentalComposeUiApi::class)
        AlertDialog(
            onDismissRequest = { editingTeamsUser = null },
            modifier = Modifier
                .semantics { testTagsAsResourceId = true }
                .testTag("admin_edit_teams_modal"),
            title = { Text(strings.adminEditTeamsAction) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "${target.displayName.ifBlank { target.email }} (${target.email})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = strings.adminTeamsHelper,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("admin_teams_helper_text")
                    )
                    if (selectableTeams.isEmpty()) {
                        Text(
                            text = strings.teamNone,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        selectableTeams.forEach { team ->
                            val checked = team.id in editingTeamsSelection
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        editingTeamsSelection = if (checked) {
                                            editingTeamsSelection - team.id
                                        } else {
                                            editingTeamsSelection + team.id
                                        }
                                    }
                                    .testTag("admin_team_checkbox_${team.id}")
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { wantChecked ->
                                        editingTeamsSelection = if (wantChecked) {
                                            editingTeamsSelection + team.id
                                        } else {
                                            editingTeamsSelection - team.id
                                        }
                                    }
                                )
                                Text(
                                    text = if (team.isActive) team.name else "${team.name} (${strings.adminTeamInactiveBadge})",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = editingTeamsSelection.toList().sorted()
                        editingTeamsUser = null
                        onUpdateUserTeams?.invoke(target, updated)
                    },
                    modifier = Modifier.testTag("admin_save_user_teams_btn")
                ) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingTeamsUser = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserModerationRow(
    user: UserProfile,
    isSelf: Boolean,
    teamsMap: Map<String, TeamBadgeInfo> = emptyMap(),
    dateFormatter: SimpleDateFormat,
    onRoleSelected: (UserRole) -> Unit,
    onApprove: () -> Unit,
    onRequestBlock: () -> Unit,
    onUnblock: () -> Unit,
    onEditTeams: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    var expanded by remember { mutableStateOf(false) }
    val currentRole = user.resolvedRole()
    val currentStatus = user.resolvedStatus()
    val isProtected = user.isProtectedAdmin()
    val canChangeRole = !isSelf && !isProtected && currentStatus == UserStatus.APPROVED
    val canBlock = !isSelf && !isProtected && currentRole == UserRole.VOLUNTEER && currentStatus != UserStatus.BLOCKED

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_user_card_${user.uid}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = user.displayName.ifBlank { user.email },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isSelf) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = strings.currentYouBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = user.email,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                AccountStatusPill(status = currentStatus)
            }

            if (isProtected) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = strings.protectedAdminBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (!user.blockReason.isNullOrBlank()) {
                Text(
                    text = "${strings.blockedReasonLabel}: ${user.blockReason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            user.statusUpdatedAt?.toDate()?.let { updatedDate ->
                Text(
                    text = "${strings.statusUpdatedByPrefix}: ${dateFormatter.format(updatedDate)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (user.teamIds.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("admin_user_teams_${user.uid}")
                ) {
                    user.teamIds.forEach { tid ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = resolveTeamDisplayName(tid, teamsMap),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                                    .testTag("admin_user_team_badge_${user.uid}_${tid}")
                            )
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Role selector (enabled only for approved non-self, non-protected users)
                Box {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = canChangeRole) { expanded = true }
                            .testTag("user_role_dropdown_${user.uid}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = currentRole.label(strings),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (canChangeRole) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (canChangeRole) {
                                Icon(
                                    Icons.Default.ArrowDropDown,
                                    contentDescription = strings.accessLevelLabel,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        UserRole.entries.forEach { roleOpt ->
                            DropdownMenuItem(
                                text = { Text(roleOpt.label(strings)) },
                                onClick = {
                                    expanded = false
                                    onRoleSelected(roleOpt)
                                }
                            )
                        }
                    }
                }

                if (currentRole == UserRole.ADMIN) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .testTag("admin_also_volunteer_badge_${user.uid}")
                    ) {
                        Text(
                            text = "+ ${strings.roleVolunteer}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                if (currentStatus == UserStatus.PENDING && !isSelf && !isProtected) {
                    Button(
                        onClick = onApprove,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StatusPlacedGreen,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_approve_user_${user.uid}")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.approveAction, style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (canBlock) {
                    OutlinedButton(
                        onClick = onRequestBlock,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_block_user_${user.uid}")
                    ) {
                        Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.blockAction, style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (currentStatus == UserStatus.BLOCKED && !isSelf && !isProtected) {
                    Button(
                        onClick = onUnblock,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_unblock_user_${user.uid}")
                    ) {
                        Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.unblockAction, style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (onEditTeams != null) {
                    OutlinedButton(
                        onClick = onEditTeams,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_edit_teams_btn_${user.uid}")
                    ) {
                        Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.adminEditTeamsAction, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
