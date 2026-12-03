package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
