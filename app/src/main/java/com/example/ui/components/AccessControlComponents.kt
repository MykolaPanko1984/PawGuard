package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ADMIN_VERIFICATION_EMAIL
import com.example.data.WelcomeEmailDispatchStatus
import com.example.data.WelcomeVerificationModalState
import com.example.localization.LocalAppStrings
import com.example.model.UserStatus
import com.example.ui.theme.StatusPlacedBg
import com.example.ui.theme.StatusPlacedGreen
import com.example.ui.theme.StatusShelterBg
import com.example.ui.theme.StatusShelterYellow
import com.example.ui.theme.StatusStreetBg
import com.example.ui.theme.StatusStreetRed

@Composable
fun PendingApprovalBanner(
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Surface(
        color = StatusShelterBg,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, StatusShelterYellow.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("pending_approval_banner")
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Icon(
                imageVector = Icons.Default.HourglassTop,
                contentDescription = null,
                tint = StatusShelterYellow,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(22.dp)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = strings.pendingApprovalTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = StatusShelterYellow
                )
                Text(
                    text = subtitle ?: strings.pendingApprovalSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun UnverifiedSubmissionBadge(
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Surface(
        color = StatusShelterBg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, StatusShelterYellow.copy(alpha = 0.55f)),
        modifier = modifier.testTag("unverified_submission_badge")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = StatusShelterYellow,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = strings.unverifiedSubmissionBadge,
                style = MaterialTheme.typography.labelSmall,
                color = StatusShelterYellow,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun AccountStatusPill(
    status: UserStatus,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val (bg, fg) = when (status) {
        UserStatus.APPROVED -> StatusPlacedBg to StatusPlacedGreen
        UserStatus.PENDING -> StatusShelterBg to StatusShelterYellow
        UserStatus.BLOCKED -> StatusStreetBg to StatusStreetRed
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
        modifier = modifier.testTag("account_status_pill_${status.wireValue}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            if (status == UserStatus.APPROVED) {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = status.label(strings),
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun WelcomeVerificationModal(
    state: WelcomeVerificationModalState,
    onDismiss: () -> Unit
) {
    if (!state.visible) return
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    val awaitingConfirmation =
        state.requiresEmailConfirmation ||
            state.dispatchStatus == WelcomeEmailDispatchStatus.AWAITING_EMAIL_CONFIRMATION

    val bodyTemplate = if (awaitingConfirmation) {
        strings.welcomeVerificationBodyUnverified
    } else {
        strings.welcomeVerificationBodyVerified
    }
    val bodyText = bodyTemplate.replace("{email}", state.recipientEmail)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("welcome_verification_modal")
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    Text(
                        text = strings.welcomeVerificationTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = 2.dp)
                    )

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("welcome_verification_close_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.welcomeVerificationDismissCta,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Live status pill
                if (state.dispatchStatus != WelcomeEmailDispatchStatus.IDLE) {
                    val (pillBg, pillFg, pillText) = when (state.dispatchStatus) {
                        WelcomeEmailDispatchStatus.SENDING -> Triple(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.primary,
                            strings.welcomeVerificationStatusSending
                        )
                        WelcomeEmailDispatchStatus.SENT -> Triple(
                            StatusPlacedBg,
                            StatusPlacedGreen,
                            strings.welcomeVerificationStatusSent
                        )
                        WelcomeEmailDispatchStatus.AWAITING_EMAIL_CONFIRMATION -> Triple(
                            StatusShelterBg,
                            StatusShelterYellow,
                            strings.welcomeVerificationStatusConfirmFirst
                        )
                        WelcomeEmailDispatchStatus.FALLBACK -> Triple(
                            StatusShelterBg,
                            StatusShelterYellow,
                            strings.welcomeVerificationStatusFallback
                        )
                        WelcomeEmailDispatchStatus.IDLE -> Triple(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            ""
                        )
                    }

                    Surface(
                        color = pillBg,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, pillFg.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("welcome_verification_status_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            when (state.dispatchStatus) {
                                WelcomeEmailDispatchStatus.SENDING -> CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = pillFg,
                                    modifier = Modifier.size(14.dp)
                                )
                                WelcomeEmailDispatchStatus.SENT -> Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = pillFg,
                                    modifier = Modifier.size(15.dp)
                                )
                                WelcomeEmailDispatchStatus.AWAITING_EMAIL_CONFIRMATION -> Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = pillFg,
                                    modifier = Modifier.size(15.dp)
                                )
                                else -> Icon(
                                    imageVector = Icons.Default.MailOutline,
                                    contentDescription = null,
                                    tint = pillFg,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = pillText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = pillFg
                            )
                        }
                    }
                }

                // Recipient email chip
                if (state.recipientEmail.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MailOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = state.recipientEmail,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("welcome_verification_email")
                            )
                        }
                    }
                }

                // Main reassuring copy
                Text(
                    text = bodyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Helper hint + clickable admin email
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(
                            text = strings.welcomeVerificationHelperHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clickable {
                                    runCatching {
                                        val intent = Intent(
                                            Intent.ACTION_SENDTO,
                                            Uri.parse("mailto:$ADMIN_VERIFICATION_EMAIL")
                                        )
                                        context.startActivity(intent)
                                    }
                                }
                                .padding(vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MailOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = ADMIN_VERIFICATION_EMAIL,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                textDecoration = TextDecoration.Underline
                            )
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))

                // Primary 48dp+ dismiss CTA
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("welcome_verification_dismiss_button")
                ) {
                    Text(
                        text = strings.welcomeVerificationDismissCta,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
