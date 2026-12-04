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
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.StatusPlacedGreen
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
    onUnblockUser: (UserProfile) -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val total = animals.size
    val urgentCount = animals.count { it.urgentAdoption }
    val vaccinatedCount = animals.count { it.vaccinations.isNotEmpty() }
    val vaccinatedPct = if (total > 0) (vaccinatedCount * 100 / total) else 0
    val dogsCount = animals.count { it.resolvedSpecies() == AnimalSpecies.DOG }
    val catsCount = animals.count { it.resolvedSpecies() == AnimalSpecies.CAT }

    var userSearchQuery by remember { mutableStateOf("") }
    var userStatusFilter by remember { mutableStateOf<UserStatus?>(null) }
    var pendingBlockUser by remember { mutableStateOf<UserProfile?>(null) }
    var blockReasonDraft by remember { mutableStateOf("") }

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
                            onValueChange = { userSearchQuery = it },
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
                                    IconButton(onClick = { userSearchQuery = "" }) {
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

                        if (filteredUsers.isEmpty()) {
                            Text(
                                text = strings.noUsersMatchFilter,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            filteredUsers.forEach { user ->
                                UserModerationRow(
                                    user = user,
                                    isSelf = user.uid == currentUserId,
                                    dateFormatter = dateFormatter,
                                    onRoleSelected = { newRole -> onUpdateUserRole(user, newRole) },
                                    onApprove = { onApproveUser(user) },
                                    onRequestBlock = {
                                        pendingBlockUser = user
                                        blockReasonDraft = ""
                                    },
                                    onUnblock = { onUnblockUser(user) }
                                )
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
    dateFormatter: SimpleDateFormat,
    onRoleSelected: (UserRole) -> Unit,
    onApprove: () -> Unit,
    onRequestBlock: () -> Unit,
    onUnblock: () -> Unit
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
            }
        }
    }
}
