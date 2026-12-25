package com.callguard.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callguard.app.BuildConfig
import com.callguard.app.R
import com.callguard.app.data.repository.WhitelistTrustMode
import com.callguard.app.ui.theme.JetBrainsMonoFontFamily
import com.callguard.app.ui.theme.ShieldActiveEmerald
import com.callguard.app.ui.theme.ShieldWarningAmber

/**
 * Compact Shield Command Hub replacing the long single-page stack of cards.
 * Keeps quick protection metrics & master toggles immediately accessible while organizing
 * detailed controls into clean, 1-tap sub-pages.
 */
@Composable
internal fun CompactShieldHubScreen(
    uiState: CallGuardUiState,
    onOpenDestination: (ShieldDestination) -> Unit,
    onToggleSpamBlocker: (Boolean) -> Unit,
    onToggleDoNotDisturb: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = uiState.spamBlockerSettings
    val isSystemReady = uiState.screeningStatus.hasFullTelecomControl &&
        uiState.batteryOptimizationStatus.isUnrestricted

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .testTag("shield_hub_lazy_column"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Compact Header with live protection pill
            item(key = "shield_hub_header") {
                CompactShieldHeader(
                    isFullyProtected = uiState.screeningStatus.hasFullTelecomControl,
                    onStatusClick = { onOpenDestination(ShieldDestination.PERMISSIONS_SYSTEM) }
                )
            }

            // 2. Compact Overview Card: 3 tappable metrics + 2 quick master toggles
            item(key = "shield_hub_overview_card") {
                CompactShieldOverviewCard(
                    blocked7d = uiState.last7DaysSummary.totalLast7Days,
                    activeBlockRules = uiState.activePrefixCount,
                    activeWhitelist = uiState.activeWhitelistCount,
                    spamBlockerEnabled = settings.isSpamBlockerEnabled,
                    doNotDisturbEnabled = settings.doNotDisturbEnabled,
                    onOpenHistory = { onOpenDestination(ShieldDestination.BLOCKED_HISTORY) },
                    onOpenBlockedList = { onOpenDestination(ShieldDestination.BLOCKED_LIST) },
                    onOpenWhitelist = { onOpenDestination(ShieldDestination.WHITELIST) },
                    onToggleSpamBlocker = onToggleSpamBlocker,
                    onToggleDoNotDisturb = onToggleDoNotDisturb
                )
            }

            // 3. Slim Setup Alert Banner (only visible when roles or battery need attention)
            if (!isSystemReady) {
                item(key = "shield_hub_setup_banner") {
                    CompactSetupAttentionBanner(
                        onClick = { onOpenDestination(ShieldDestination.PERMISSIONS_SYSTEM) }
                    )
                }
            }

            // 4. Protection & Rules 2x2 Compact Feature Grid
            item(key = "shield_hub_protection_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.shield_hub_section_protection),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ShieldFeatureTile(
                            title = stringResource(R.string.shield_tile_spam_title),
                            subtitle = stringResource(
                                if (settings.isSpamBlockerEnabled) {
                                    R.string.shield_tile_spam_active
                                } else {
                                    R.string.shield_tile_spam_paused
                                }
                            ),
                            icon = Icons.Rounded.Shield,
                            accentColor = if (settings.isSpamBlockerEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            onClick = { onOpenDestination(ShieldDestination.SPAM_PROTECTION) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shield_tile_spam_protection")
                        )

                        ShieldFeatureTile(
                            title = stringResource(R.string.shield_tile_blocked_title),
                            subtitle = stringResource(
                                R.string.shield_tile_blocked_sub,
                                uiState.activePrefixCount,
                                uiState.prefixes.size
                            ),
                            icon = Icons.Rounded.Block,
                            accentColor = MaterialTheme.colorScheme.error,
                            onClick = { onOpenDestination(ShieldDestination.BLOCKED_LIST) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_blocked_list_card")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val trustModeShort = stringResource(
                            if (settings.whitelistTrustMode == WhitelistTrustMode.VERIFIED_CONTACT_ONLY) {
                                R.string.shield_tile_whitelist_mode_contacts
                            } else {
                                R.string.shield_tile_whitelist_mode_attested
                            }
                        )
                        ShieldFeatureTile(
                            title = stringResource(R.string.shield_tile_whitelist_title),
                            subtitle = stringResource(
                                R.string.shield_tile_whitelist_sub,
                                uiState.activeWhitelistCount,
                                trustModeShort
                            ),
                            icon = Icons.Rounded.VerifiedUser,
                            accentColor = ShieldActiveEmerald,
                            onClick = { onOpenDestination(ShieldDestination.WHITELIST) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_whitelist_card")
                        )

                        ShieldFeatureTile(
                            title = stringResource(R.string.shield_tile_history_title),
                            subtitle = stringResource(
                                R.string.shield_tile_history_sub,
                                uiState.blockedCallCount
                            ),
                            icon = Icons.Outlined.History,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            onClick = { onOpenDestination(ShieldDestination.BLOCKED_HISTORY) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shield_tile_blocked_history")
                        )
                    }

                    // Compact Carrier Spam Activity bar showing Blocked vs. Silenced counts
                    OutlinedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        val carrierDeviceLogCount = uiState.deviceCarrierSpamEntries.size
                        val carrierCombinedCount = uiState.carrierSpamCombinedCount
                        val carrierSub = when {
                            carrierDeviceLogCount > 0 -> stringResource(
                                R.string.shield_row_carrier_activity_sub_with_log,
                                uiState.carrierSpamBlockedCount,
                                uiState.carrierSpamSilencedCount,
                                carrierDeviceLogCount
                            )
                            uiState.carrierSpamTotalCount > 0 -> stringResource(
                                R.string.shield_row_carrier_activity_sub,
                                uiState.carrierSpamBlockedCount,
                                uiState.carrierSpamSilencedCount
                            )
                            else -> stringResource(R.string.shield_row_carrier_activity_empty_sub)
                        }
                        CompactShieldMenuRow(
                            icon = Icons.Rounded.GppBad,
                            iconTint = if (
                                (uiState.carrierSpamSilencedCount > 0 || carrierDeviceLogCount > 0) &&
                                uiState.carrierSpamBlockedCount == 0
                            ) {
                                ShieldWarningAmber
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            title = stringResource(R.string.shield_row_carrier_activity_title),
                            subtitle = carrierSub,
                            trailingBadgeText = if (carrierCombinedCount > 0) {
                                carrierCombinedCount.toString()
                            } else {
                                null
                            },
                            trailingBadgeColor = MaterialTheme.colorScheme.error,
                            onClick = { onOpenDestination(ShieldDestination.CARRIER_SPAM_ACTIVITY) },
                            modifier = Modifier.testTag("shield_row_carrier_spam_activity")
                        )
                    }
                }
            }

            // 5. Call Tools & System Compact Grouped Menu
            item(key = "shield_hub_tools_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.shield_hub_section_tools),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    OutlinedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val recordingStatus = stringResource(
                                if (settings.callRecordingEnabled) R.string.dnd_status_on else R.string.dnd_status_off
                            )
                            CompactShieldMenuRow(
                                icon = Icons.Outlined.Mic,
                                iconTint = if (settings.callRecordingEnabled) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                title = stringResource(R.string.shield_row_recording_title),
                                subtitle = stringResource(
                                    R.string.shield_row_recording_sub,
                                    recordingStatus,
                                    uiState.callRecordingCount
                                ),
                                onClick = { onOpenDestination(ShieldDestination.CALL_RECORDING) },
                                modifier = Modifier.testTag("shield_row_call_recording")
                            )

                            ShieldMenuDivider()

                            CompactShieldMenuRow(
                                icon = Icons.Outlined.NotificationsActive,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = stringResource(R.string.shield_row_alerts_title),
                                subtitle = stringResource(R.string.shield_row_alerts_sub),
                                onClick = { onOpenDestination(ShieldDestination.CALL_ALERTS) },
                                modifier = Modifier.testTag("shield_row_call_alerts")
                            )

                            ShieldMenuDivider()

                            CompactShieldMenuRow(
                                icon = Icons.Outlined.Tune,
                                iconTint = if (isSystemReady) ShieldActiveEmerald else ShieldWarningAmber,
                                title = stringResource(R.string.shield_row_permissions_title),
                                subtitle = stringResource(
                                    if (isSystemReady) {
                                        R.string.shield_row_permissions_ready
                                    } else {
                                        R.string.shield_row_permissions_action
                                    }
                                ),
                                trailingBadgeText = if (isSystemReady) {
                                    stringResource(R.string.shield_hub_status_protected)
                                } else {
                                    stringResource(R.string.shield_hub_status_setup)
                                },
                                trailingBadgeColor = if (isSystemReady) ShieldActiveEmerald else ShieldWarningAmber,
                                onClick = { onOpenDestination(ShieldDestination.PERMISSIONS_SYSTEM) },
                                modifier = Modifier.testTag("shield_row_permissions")
                            )

                            ShieldMenuDivider()

                            CompactShieldMenuRow(
                                icon = Icons.Outlined.Backup,
                                iconTint = MaterialTheme.colorScheme.secondary,
                                title = stringResource(R.string.shield_row_backup_title),
                                subtitle = stringResource(R.string.shield_row_backup_sub),
                                onClick = { onOpenDestination(ShieldDestination.BACKUP_RESTORE) },
                                modifier = Modifier.testTag("shield_row_backup_restore")
                            )

                            ShieldMenuDivider()

                            CompactShieldMenuRow(
                                icon = Icons.Outlined.Info,
                                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                                title = stringResource(R.string.shield_row_about_title),
                                subtitle = stringResource(
                                    R.string.shield_row_about_sub,
                                    BuildConfig.VERSION_NAME,
                                    stringResource(R.string.about_developer_value)
                                ),
                                trailingBadgeText = stringResource(
                                    R.string.about_total_versions_pill,
                                    AppReleaseCatalog.totalVersions
                                ),
                                trailingBadgeColor = MaterialTheme.colorScheme.primary,
                                onClick = { onOpenDestination(ShieldDestination.ABOUT) },
                                modifier = Modifier.testTag("shield_row_about")
                            )
                        }
                    }
                }
            }

            item(key = "shield_hub_bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

/**
 * Reusable sub-page container for Shield tab drill-down screens with consistent Back handling,
 * responsive width cap, and clean top navigation bar.
 */
@Composable
internal fun ShieldSubPageScaffold(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit
) {
    BackHandler(onBack = onBack)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .testTag("shield_subpage_lazy_column"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "shield_subpage_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("shield_subpage_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.shield_subpage_back_cd),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            content()

            item(key = "shield_subpage_bottom_spacer") {
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun CompactShieldHeader(
    isFullyProtected: Boolean,
    onStatusClick: () -> Unit
) {
    val badgeColor = if (isFullyProtected) ShieldActiveEmerald else ShieldWarningAmber

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_callcalm_badge),
                contentDescription = stringResource(R.string.about_app_icon_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.app_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(999.dp),
            color = badgeColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f)),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable(role = Role.Button, onClick = onStatusClick)
                .testTag("shield_header_status_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (isFullyProtected) Icons.Rounded.GppGood else Icons.Rounded.GppBad,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = stringResource(
                        if (isFullyProtected) R.string.shield_hub_status_protected else R.string.shield_hub_status_setup
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = badgeColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun CompactShieldOverviewCard(
    blocked7d: Int,
    activeBlockRules: Int,
    activeWhitelist: Int,
    spamBlockerEnabled: Boolean,
    doNotDisturbEnabled: Boolean,
    onOpenHistory: () -> Unit,
    onOpenBlockedList: () -> Unit,
    onOpenWhitelist: () -> Unit,
    onToggleSpamBlocker: (Boolean) -> Unit,
    onToggleDoNotDisturb: (Boolean) -> Unit
) {
    val spamSwitchCd = stringResource(R.string.spam_blocker_title)
    val dndSwitchCd = stringResource(R.string.dnd_cd_switch)

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shield_hub_overview_card"),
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
            // 3 compact clickable summary metrics
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactMetricCell(
                        value = blocked7d.toString(),
                        label = stringResource(R.string.shield_hub_stat_blocked_7d),
                        valueColor = MaterialTheme.colorScheme.error,
                        onClick = onOpenHistory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("shield_stat_blocked_7d")
                    )
                    CompactMetricCell(
                        value = activeBlockRules.toString(),
                        label = stringResource(R.string.shield_hub_stat_rules),
                        valueColor = MaterialTheme.colorScheme.primary,
                        onClick = onOpenBlockedList,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("shield_stat_rules")
                    )
                    CompactMetricCell(
                        value = activeWhitelist.toString(),
                        label = stringResource(R.string.shield_hub_stat_trusted),
                        valueColor = ShieldActiveEmerald,
                        onClick = onOpenWhitelist,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("shield_stat_trusted")
                    )
                }
            }

            // Quick Master Switch 1: Spam Call Blocker
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = if (spamBlockerEnabled) ShieldActiveEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.spam_blocker_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(
                            if (spamBlockerEnabled) R.string.spam_blocker_status_on else R.string.spam_blocker_status_off
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (spamBlockerEnabled) ShieldActiveEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = spamBlockerEnabled,
                    onCheckedChange = onToggleSpamBlocker,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .semantics { contentDescription = spamSwitchCd }
                        .testTag("hub_spam_blocker_switch")
                )
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )

            // Quick Master Switch 2: Do Not Disturb (Contacts Only)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DoNotDisturbOn,
                    contentDescription = null,
                    tint = if (doNotDisturbEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.dnd_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(
                            if (doNotDisturbEnabled) R.string.dnd_status_on else R.string.dnd_status_off
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (doNotDisturbEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = doNotDisturbEnabled,
                    onCheckedChange = onToggleDoNotDisturb,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .semantics { contentDescription = dndSwitchCd }
                        .testTag("hub_dnd_switch")
                )
            }
        }
    }
}

@Composable
private fun CompactMetricCell(
    value: String,
    label: String,
    valueColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 4.dp),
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
private fun CompactSetupAttentionBanner(
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ShieldWarningAmber.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, ShieldWarningAmber.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("shield_hub_setup_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(ShieldWarningAmber.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.GppBad,
                    contentDescription = null,
                    tint = ShieldWarningAmber,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.shield_hub_setup_banner_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.shield_hub_setup_banner_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = ShieldWarningAmber
            )
        }
    }
}

@Composable
private fun ShieldFeatureTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedCard(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CompactShieldMenuRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingBadgeText: String? = null,
    trailingBadgeColor: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!trailingBadgeText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = trailingBadgeColor.copy(alpha = 0.15f)
            ) {
                Text(
                    text = trailingBadgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = trailingBadgeColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ShieldMenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 64.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    )
}
