package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DirectAnimalLookupResult
import com.example.data.TeamBadgeInfo
import com.example.localization.LocalAppStrings
import com.example.viewmodel.CatalogMode
import com.example.viewmodel.UndoArchiveBanner
import kotlinx.coroutines.launch

fun resolveTeamDisplayName(teamId: String, teamsMap: Map<String, TeamBadgeInfo>): String =
    teamsMap[teamId]?.name?.trim()?.takeIf { it.isNotEmpty() } ?: teamId

/**
 * Click/tap-triggered Material 3 PlainTooltip wrapper.
 * Ensures accessible 48dp minimum touch targets and opens immediately on tap (not long-press only).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun V1ClickTooltipBox(
    tooltipText: String,
    contentDescription: String,
    triggerTestTag: String,
    tooltipTestTag: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val tooltipState = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()

    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = {
            PlainTooltip(
                modifier = Modifier.testTag(tooltipTestTag)
            ) {
                Text(
                    text = tooltipText,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        state = tooltipState,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(50))
                .clickable(role = Role.Button) {
                    scope.launch {
                        if (tooltipState.isVisible) {
                            tooltipState.dismiss()
                        } else {
                            tooltipState.show()
                        }
                    }
                }
                .semantics {
                    this.contentDescription = contentDescription
                }
                .testTag(triggerTestTag)
        ) {
            content()
        }
    }
}

/**
 * Clickable `ⓘ` info button that opens a Material 3 PlainTooltip on tap.
 */
@Composable
fun InfoTooltipIconButton(
    tooltipText: String,
    contentDescription: String,
    triggerTestTag: String,
    tooltipTestTag: String,
    modifier: Modifier = Modifier
) {
    V1ClickTooltipBox(
        tooltipText = tooltipText,
        contentDescription = contentDescription,
        triggerTestTag = triggerTestTag,
        tooltipTestTag = tooltipTestTag,
        modifier = modifier
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Segmented `All` / `My team` switcher. Completely omitted when user has 0 teams.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogModeTabs(
    catalogMode: CatalogMode,
    onSelectMode: (CatalogMode) -> Unit,
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    if (!visible) return
    val strings = LocalAppStrings.current

    SingleChoiceSegmentedButtonRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("catalog_mode_tabs")
    ) {
        SegmentedButton(
            selected = catalogMode == CatalogMode.ALL,
            onClick = { onSelectMode(CatalogMode.ALL) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            modifier = Modifier.testTag("catalog_mode_all")
        ) {
            Text(
                text = strings.filterAll,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        SegmentedButton(
            selected = catalogMode == CatalogMode.MY_TEAM,
            onClick = { onSelectMode(CatalogMode.MY_TEAM) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            modifier = Modifier.testTag("catalog_mode_my_team")
        ) {
            Text(
                text = strings.filterMyTeam,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Displays team badge (including deactivated teams resolved via [teamsMap])
 * and optional `🔒 Team only` badge with a click-triggered PlainTooltip.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeamAndPrivateBadges(
    teamId: String?,
    isPrivate: Boolean,
    teamsMap: Map<String, TeamBadgeInfo>,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    val cleanTeamId = teamId?.trim()?.takeIf { it.isNotEmpty() }
    if (cleanTeamId == null && !isPrivate) return
    val strings = LocalAppStrings.current
    val teamName = cleanTeamId?.let { resolveTeamDisplayName(it, teamsMap) }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
    ) {
        if (teamName != null) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)),
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .testTag("${testTagPrefix}_team_badge")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = teamName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (isPrivate) {
            V1ClickTooltipBox(
                tooltipText = strings.privateBadgeTooltip,
                contentDescription = "${strings.privateBadgeLabel}: ${strings.privateBadgeTooltip}",
                triggerTestTag = "${testTagPrefix}_private_badge",
                tooltipTestTag = "${testTagPrefix}_private_badge_tooltip",
                modifier = Modifier.align(Alignment.CenterVertically)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = strings.privateBadgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-screen state renderer for fresh server direct animal lookup failures:
 * - PermissionDenied -> private_access_denied
 * - NotFound -> card_not_found
 * - Unavailable -> card_load_offline + Retry
 */
@Composable
fun DirectAnimalLookupStateView(
    result: DirectAnimalLookupResult?,
    isLoading: Boolean,
    onBackToMap: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            if (isLoading && result == null) {
                CircularProgressIndicator(modifier = Modifier.testTag("direct_lookup_loading"))
                Spacer(Modifier.height(12.dp))
                Text(
                    text = strings.loadingData,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val (icon, message, tag, showRetry) = when (result) {
                    is DirectAnimalLookupResult.PermissionDenied -> Quadruple(
                        Icons.Default.Lock,
                        strings.privateAccessDenied,
                        "direct_lookup_permission_denied",
                        false
                    )
                    is DirectAnimalLookupResult.Unavailable -> Quadruple(
                        Icons.Default.CloudOff,
                        strings.cardLoadOffline,
                        "direct_lookup_offline",
                        true
                    )
                    else -> Quadruple(
                        Icons.Default.SearchOff,
                        strings.cardNotFound,
                        "direct_lookup_not_found",
                        false
                    )
                }

                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag(tag)
                )
                Spacer(Modifier.height(20.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showRetry) {
                        OutlinedButton(
                            onClick = onRetry,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("direct_lookup_retry_btn")
                        ) {
                            Text(strings.retry)
                        }
                    }
                    Button(
                        onClick = onBackToMap,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("direct_lookup_back_to_map_btn")
                    ) {
                        Text(strings.backToMapAction)
                    }
                }
            }
        }
    }
}

/**
 * Floating bottom snackbar-style banner shown after archiving a duplicate card,
 * providing an accessible Undo action.
 */
@Composable
fun UndoArchiveToastBar(
    banner: UndoArchiveBanner,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("undo_archive_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
        ) {
            Text(
                text = strings.cardArchivedBanner,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onUndo,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("undo_archive_action")
            ) {
                Text(
                    text = strings.undoAction,
                    color = MaterialTheme.colorScheme.inversePrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("undo_archive_dismiss")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = strings.cancel,
                    tint = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
