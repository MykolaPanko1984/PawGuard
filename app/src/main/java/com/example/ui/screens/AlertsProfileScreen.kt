package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.data.NotificationHelper
import com.example.localization.AppLanguage
import com.example.localization.LocalAppStrings
import com.example.model.InAppNotification
import com.example.model.SyncBadgeState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.UserStatus
import com.example.ui.components.AboutAppCard
import com.example.ui.components.AccountStatusPill
import com.example.ui.components.LanguageTogglePill
import com.example.ui.components.PendingApprovalBanner
import com.example.ui.components.SyncStatusChip
import com.example.ui.theme.StatusPlacedGreen
import com.example.ui.theme.StatusStreetBg
import com.example.ui.theme.StatusStreetRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlertsProfileScreen(
    userProfile: UserProfile?,
    userRole: UserRole,
    currentLanguage: AppLanguage,
    syncState: SyncBadgeState,
    notifications: List<InAppNotification>,
    onLanguageChange: (AppLanguage) -> Unit,
    onMarkAllRead: () -> Unit,
    onNotificationClick: (InAppNotification) -> Unit,
    onSignOut: () -> Unit,
    isPendingUser: Boolean = false
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var notifGranted by remember { mutableStateOf(NotificationHelper.hasNotificationPermission(context)) }
    val dateFmt = remember(strings.language) {
        SimpleDateFormat("dd MMM, HH:mm", Locale.forLanguageTag(strings.language.code))
    }

    LifecycleResumeEffect(Unit) {
        notifGranted = NotificationHelper.hasNotificationPermission(context)
        onPauseOrDispose { }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("alerts_profile_view")
    ) {
        item {
            Text(strings.alertsCenterTitle, style = MaterialTheme.typography.headlineMedium)
        }

        // Account & Settings Card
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Default.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userProfile?.displayName?.ifBlank { "Rescuer" } ?: "Rescuer",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = userProfile?.email ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("profile_user_email")
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 6.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = "${strings.accessLevelLabel}: ${userRole.label(strings)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                if (userRole == UserRole.ADMIN) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.testTag("profile_admin_also_volunteer_badge")
                                    ) {
                                        Text(
                                            text = "+ ${strings.roleVolunteer}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                AccountStatusPill(
                                    status = userProfile?.resolvedStatus()
                                        ?: if (isPendingUser) UserStatus.PENDING else UserStatus.APPROVED
                                )
                            }
                        }
                    }

                    if (isPendingUser) {
                        PendingApprovalBanner()
                    }

                    // Language Switcher Row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(strings.languageSetting, style = MaterialTheme.typography.bodyMedium)
                        }
                        LanguageTogglePill(
                            currentLanguage = currentLanguage,
                            onLanguageChange = onLanguageChange
                        )
                    }

                    // Sync Status Row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.syncStatusCardTitle, style = MaterialTheme.typography.bodyMedium)
                        SyncStatusChip(syncState = syncState)
                    }

                    // Notifications Permission Row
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
                                if (notifGranted) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                                contentDescription = null,
                                tint = if (notifGranted) StatusPlacedGreen else MaterialTheme.colorScheme.secondary
                            )
                            Text(strings.notificationsSetting, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (notifGranted) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = StatusPlacedGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = strings.notificationsEnabled,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusPlacedGreen
                                )
                            }
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            OutlinedButton(
                                onClick = {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("enable_notifications_btn")
                            ) {
                                Text(strings.enableNotifications)
                            }
                        }
                    }

                    Button(
                        onClick = onSignOut,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.signOut, fontWeight = FontWeight.SemiBold)
                    }

                    Text(
                        text = "${strings.appName} v${com.example.BuildConfig.VERSION_NAME} (${com.example.BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag("profile_app_version")
                    )
                }
            }
        }

        // Notifications List Header
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(strings.notificationsSetting, style = MaterialTheme.typography.titleMedium)
                if (notifications.any { !it.read }) {
                    TextButton(
                        onClick = onMarkAllRead,
                        modifier = Modifier.testTag("mark_all_read_btn")
                    ) {
                        Text(strings.markAllRead)
                    }
                }
            }
        }

        if (notifications.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.noAlertsYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(notifications, key = { it.id }) { alert ->
                Surface(
                    color = if (!alert.read) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = if (alert.urgent) BorderStroke(1.dp, StatusStreetRed.copy(alpha = 0.35f)) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNotificationClick(alert) }
                        .testTag("alert_item_${alert.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Surface(
                            color = if (alert.urgent) StatusStreetBg else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = if (alert.urgent) Icons.Default.Warning else Icons.Default.Notifications,
                                contentDescription = null,
                                tint = if (alert.urgent) StatusStreetRed else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = alert.message,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (!alert.read) FontWeight.Bold else FontWeight.Normal
                            )
                            Text(
                                text = dateFmt.format(Date(alert.timestampMillis)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // About PawGuard Card
        item {
            AboutAppCard()
        }
    }
}
