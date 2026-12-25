package com.callguard.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callguard.app.R
import com.callguard.app.data.local.BlockedCallLogEntity
import com.callguard.app.data.repository.CarrierSpamAction
import com.callguard.app.data.repository.DeviceCallLogEntry
import com.callguard.app.ui.theme.JetBrainsMonoFontFamily
import com.callguard.app.ui.theme.PrefixMonoStyle
import com.callguard.app.ui.theme.ShieldActiveEmerald
import com.callguard.app.ui.theme.ShieldWarningAmber

/**
 * Dedicated Carrier Spam Activity sub-page under the Shield tab.
 * Shows every carrier-reported spam call treated by CallCalm, clearly distinguishing
 * Silenced vs. Blocked calls along with carrier labels and one-tap Trust / Block / Delete actions.
 */
@Composable
internal fun CarrierSpamActivityScreen(
    uiState: CallGuardUiState,
    onBack: () -> Unit,
    onSelectFilter: (CarrierSpamActivityFilter) -> Unit,
    onOpenSpamSettings: () -> Unit,
    onOpenPermissions: () -> Unit = {},
    onTrustCaller: (BlockedCallLogEntity) -> Unit,
    onBlockPermanently: (BlockedCallLogEntity) -> Unit,
    onDeleteLog: (BlockedCallLogEntity) -> Unit,
    onTrustCallLogCaller: (DeviceCallLogEntry) -> Unit = {},
    onBlockCallLogPermanently: (DeviceCallLogEntry) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val filteredLogs = remember(uiState.blockedCallLogs, uiState.carrierSpamActivityFilter) {
        CarrierSpamCallMatcher.filterCarrierSpamLogs(
            allLogs = uiState.blockedCallLogs,
            filter = uiState.carrierSpamActivityFilter
        )
    }
    val visibleDeviceCarrierLogs = remember(
        uiState.deviceCarrierSpamEntries,
        uiState.carrierSpamActivityFilter
    ) {
        if (uiState.carrierSpamActivityFilter == CarrierSpamActivityFilter.ALL) {
            uiState.deviceCarrierSpamEntries
        } else {
            emptyList()
        }
    }

    ShieldSubPageScaffold(
        title = stringResource(R.string.shield_subpage_carrier_activity_title),
        subtitle = stringResource(R.string.shield_subpage_carrier_activity_subtitle),
        onBack = onBack,
        modifier = modifier
    ) {
        item(key = "carrier_activity_summary_card") {
            CarrierSpamSummaryCard(
                totalCount = uiState.carrierSpamCombinedCount,
                blockedCount = uiState.carrierSpamBlockedCount,
                silencedCount = uiState.carrierSpamSilencedCount,
                isProtectionActive = uiState.spamBlockerSettings.isSpamBlockerEnabled &&
                    uiState.spamBlockerSettings.blockCarrierReportedSpam,
                isSilencingMode = uiState.spamBlockerSettings.silenceOnlyMode ||
                    uiState.spamBlockerSettings.carrierSpamAction == CarrierSpamAction.SILENCE,
                onAdjustPolicy = onOpenSpamSettings
            )
        }

        item(key = "carrier_activity_filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = uiState.carrierSpamActivityFilter == CarrierSpamActivityFilter.ALL,
                    onClick = { onSelectFilter(CarrierSpamActivityFilter.ALL) },
                    label = {
                        Text(
                            text = stringResource(
                                R.string.carrier_activity_filter_all,
                                uiState.carrierSpamCombinedCount
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("carrier_filter_all")
                )

                FilterChip(
                    selected = uiState.carrierSpamActivityFilter == CarrierSpamActivityFilter.SILENCED,
                    onClick = { onSelectFilter(CarrierSpamActivityFilter.SILENCED) },
                    label = {
                        Text(
                            text = stringResource(
                                R.string.carrier_activity_filter_silenced,
                                uiState.carrierSpamSilencedCount
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ShieldWarningAmber.copy(alpha = 0.22f),
                        selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                        selectedLeadingIconColor = ShieldWarningAmber
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("carrier_filter_silenced")
                )

                FilterChip(
                    selected = uiState.carrierSpamActivityFilter == CarrierSpamActivityFilter.BLOCKED,
                    onClick = { onSelectFilter(CarrierSpamActivityFilter.BLOCKED) },
                    label = {
                        Text(
                            text = stringResource(
                                R.string.carrier_activity_filter_blocked,
                                uiState.carrierSpamBlockedCount
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Block,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("carrier_filter_blocked")
                )
            }
        }

        if (filteredLogs.isEmpty() && visibleDeviceCarrierLogs.isEmpty()) {
            item(key = "carrier_activity_empty") {
                CarrierSpamEmptyStateCard(
                    hasAnyCarrierLogs = uiState.carrierSpamCombinedCount > 0,
                    isRoleHeld = uiState.screeningStatus.isRoleHeld,
                    isSpamBlockerEnabled = uiState.spamBlockerSettings.isSpamBlockerEnabled,
                    isCarrierToggleEnabled = uiState.spamBlockerSettings.blockCarrierReportedSpam,
                    onOpenPermissions = onOpenPermissions,
                    onOpenSpamSettings = onOpenSpamSettings
                )
            }
        } else {
            if (filteredLogs.isNotEmpty()) {
                item(key = "carrier_activity_screened_header") {
                    Text(
                        text = stringResource(
                            R.string.carrier_activity_section_screened,
                            filteredLogs.size
                        ),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
                items(
                    items = filteredLogs,
                    key = { "carrier_activity_${it.id}" }
                ) { log ->
                    CarrierSpamActivityRow(
                        log = log,
                        onTrust = { onTrustCaller(log) },
                        onBlockPermanently = { onBlockPermanently(log) },
                        onDelete = { onDeleteLog(log) },
                        modifier = Modifier.animateItem()
                    )
                }
            }

            if (visibleDeviceCarrierLogs.isNotEmpty()) {
                item(key = "carrier_activity_device_log_header") {
                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.carrier_activity_section_device_log,
                                visibleDeviceCarrierLogs.size
                            ),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.carrier_activity_section_device_log_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(
                    items = visibleDeviceCarrierLogs,
                    key = { "carrier_device_log_${it.id}" }
                ) { entry ->
                    DeviceCarrierSpamRow(
                        entry = entry,
                        onTrust = { onTrustCallLogCaller(entry) },
                        onBlockPermanently = { onBlockCallLogPermanently(entry) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }
}

@Composable
private fun CarrierSpamSummaryCard(
    totalCount: Int,
    blockedCount: Int,
    silencedCount: Int,
    isProtectionActive: Boolean,
    isSilencingMode: Boolean,
    onAdjustPolicy: () -> Unit
) {
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("carrier_activity_summary_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CarrierSummaryMetric(
                        value = totalCount.toString(),
                        label = stringResource(R.string.carrier_activity_stat_total),
                        valueColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    CarrierSummaryMetric(
                        value = blockedCount.toString(),
                        label = stringResource(R.string.carrier_activity_stat_blocked),
                        valueColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    CarrierSummaryMetric(
                        value = silencedCount.toString(),
                        label = stringResource(R.string.carrier_activity_stat_silenced),
                        valueColor = ShieldWarningAmber,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val policyIcon = when {
                        !isProtectionActive -> Icons.Outlined.GppBad
                        isSilencingMode -> Icons.Rounded.NotificationsOff
                        else -> Icons.Rounded.Block
                    }
                    val policyTint = when {
                        !isProtectionActive -> MaterialTheme.colorScheme.onSurfaceVariant
                        isSilencingMode -> ShieldWarningAmber
                        else -> MaterialTheme.colorScheme.error
                    }
                    val policyText = when {
                        !isProtectionActive -> stringResource(R.string.carrier_activity_policy_paused)
                        isSilencingMode -> stringResource(R.string.carrier_activity_policy_silencing)
                        else -> stringResource(R.string.carrier_activity_policy_blocking)
                    }
                    Icon(
                        imageVector = policyIcon,
                        contentDescription = null,
                        tint = policyTint,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = policyText,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(
                    onClick = onAdjustPolicy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("carrier_activity_change_policy_button")
                ) {
                    Text(
                        text = stringResource(R.string.carrier_activity_policy_adjust),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun CarrierSummaryMetric(
    value: String,
    label: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = valueColor,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CarrierSpamActivityRow(
    log: BlockedCallLogEntity,
    onTrust: () -> Unit,
    onBlockPermanently: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSilenced = log.isSilenced
    val formattedTimestamp = remember(log.blockedAt) { formatBlockedTimestamp(log.blockedAt) }
    val avatarBg = if (isSilenced) {
        ShieldWarningAmber.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val avatarTint = if (isSilenced) {
        ShieldWarningAmber
    } else {
        MaterialTheme.colorScheme.error
    }

    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("carrier_spam_row_${log.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isSilenced) {
                ShieldWarningAmber.copy(alpha = 0.40f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(avatarBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSilenced) {
                            Icons.Rounded.NotificationsOff
                        } else {
                            Icons.Rounded.PhoneDisabled
                        },
                        contentDescription = null,
                        tint = avatarTint,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = log.phoneNumber,
                        style = PrefixMonoStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CallTreatmentActionBadge(isSilenced = isSilenced)

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.GppBad,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = log.effectiveCarrierLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Text(
                        text = formattedTimestamp,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("carrier_spam_delete_${log.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete_blocked_log, log.phoneNumber),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (log.normalizedNumber.isNotBlank()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onTrust,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("carrier_spam_trust_${log.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = ShieldActiveEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.carrier_activity_action_trust),
                            style = MaterialTheme.typography.labelLarge,
                            color = ShieldActiveEmerald
                        )
                    }

                    if (isSilenced) {
                        TextButton(
                            onClick = onBlockPermanently,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("carrier_spam_block_perm_${log.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Block,
                                contentDescription = stringResource(
                                    R.string.carrier_activity_cd_block_perm,
                                    log.phoneNumber
                                ),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.carrier_activity_action_block_perm),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shared compact pill clearly distinguishing whether an intercepted call was Silenced or Blocked.
 */
@Composable
internal fun CallTreatmentActionBadge(
    isSilenced: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isSilenced) {
        ShieldWarningAmber.copy(alpha = 0.18f)
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val fgColor = if (isSilenced) {
        ShieldWarningAmber
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }
    val icon = if (isSilenced) Icons.Rounded.NotificationsOff else Icons.Rounded.Block
    val label = stringResource(
        if (isSilenced) R.string.treatment_badge_silenced else R.string.treatment_badge_blocked
    )

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = bgColor,
        border = if (isSilenced) BorderStroke(1.dp, ShieldWarningAmber.copy(alpha = 0.45f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = fgColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DeviceCarrierSpamRow(
    entry: DeviceCallLogEntry,
    onTrust: () -> Unit,
    onBlockPermanently: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formattedTimestamp = remember(entry.dateMillis) { formatBlockedTimestamp(entry.dateMillis) }
    val displayNumber = entry.number.ifBlank { entry.cachedName.orEmpty() }
    val carrierLabel = entry.cachedName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.treatment_badge_carrier_flagged)

    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("carrier_device_log_row_${entry.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ShieldWarningAmber.copy(alpha = 0.40f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(ShieldWarningAmber.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GppBad,
                        contentDescription = null,
                        tint = ShieldWarningAmber,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = displayNumber,
                        style = PrefixMonoStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ShieldWarningAmber.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, ShieldWarningAmber.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = stringResource(R.string.treatment_badge_carrier_flagged),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ShieldWarningAmber,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                        ) {
                            Text(
                                text = carrierLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = formattedTimestamp,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (entry.number.isNotBlank()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onTrust,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("carrier_device_trust_${entry.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = ShieldActiveEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.carrier_activity_action_trust),
                            style = MaterialTheme.typography.labelLarge,
                            color = ShieldActiveEmerald
                        )
                    }

                    TextButton(
                        onClick = onBlockPermanently,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("carrier_device_block_${entry.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Block,
                            contentDescription = stringResource(
                                R.string.carrier_activity_cd_block_perm,
                                entry.number
                            ),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.carrier_activity_action_block_perm),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CarrierSpamEmptyStateCard(
    hasAnyCarrierLogs: Boolean,
    isRoleHeld: Boolean,
    isSpamBlockerEnabled: Boolean,
    isCarrierToggleEnabled: Boolean,
    onOpenPermissions: () -> Unit,
    onOpenSpamSettings: () -> Unit
) {
    val (titleRes, bodyRes, ctaRes, onCtaClick) = when {
        hasAnyCarrierLogs -> Quad(
            R.string.carrier_activity_filter_empty_title,
            R.string.carrier_activity_filter_empty_body,
            null,
            null
        )
        !isRoleHeld -> Quad(
            R.string.carrier_activity_empty_role_missing_title,
            R.string.carrier_activity_empty_role_missing_body,
            R.string.carrier_activity_empty_role_missing_cta,
            onOpenPermissions
        )
        !isSpamBlockerEnabled -> Quad(
            R.string.carrier_activity_empty_blocker_paused_title,
            R.string.carrier_activity_empty_blocker_paused_body,
            R.string.carrier_activity_empty_blocker_paused_cta,
            onOpenSpamSettings
        )
        !isCarrierToggleEnabled -> Quad(
            R.string.carrier_activity_empty_carrier_toggle_off_title,
            R.string.carrier_activity_empty_carrier_toggle_off_body,
            R.string.carrier_activity_empty_blocker_paused_cta,
            onOpenSpamSettings
        )
        else -> Quad(
            R.string.carrier_activity_empty_title,
            R.string.carrier_activity_empty_body,
            null,
            null
        )
    }

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("carrier_activity_empty_state"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.GppBad,
                    contentDescription = null,
                    tint = if (ctaRes != null) ShieldWarningAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(bodyRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (ctaRes != null && onCtaClick != null) {
                Button(
                    onClick = onCtaClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .testTag("carrier_activity_empty_cta")
                ) {
                    Text(text = stringResource(ctaRes))
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
