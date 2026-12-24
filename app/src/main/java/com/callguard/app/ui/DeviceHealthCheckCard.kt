package com.callguard.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PermPhoneMsg
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callguard.app.R
import com.callguard.app.telecom.DeviceCompatibilityInfo
import com.callguard.app.telecom.SystemHealthSnapshot
import com.callguard.app.ui.theme.ShieldActiveEmerald
import com.callguard.app.ui.theme.ShieldWarningAmber

/**
 * Live Android 13–16 setup readiness checklist inside Shield -> Permissions & System.
 */
@Composable
fun DeviceHealthCheckCard(
    deviceInfo: DeviceCompatibilityInfo,
    health: SystemHealthSnapshot,
    onRequestDefaultDialer: () -> Unit,
    onRequestCallScreening: () -> Unit,
    onRequestPhonePermissions: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestFullScreenIntent: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = health.requiredReadyCount.toFloat() / health.requiredTotalCount.toFloat()

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("device_health_check_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header: Device Name + Android Version + Compatibility Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (health.allRequiredReady) {
                                ShieldActiveEmerald.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhoneAndroid,
                        contentDescription = null,
                        tint = if (health.allRequiredReady) {
                            ShieldActiveEmerald
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.health_card_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(
                            R.string.health_device_summary,
                            deviceInfo.displayDeviceName,
                            deviceInfo.androidVersion,
                            deviceInfo.apiLevel
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (deviceInfo.isAndroid13To16Supported) {
                        ShieldActiveEmerald.copy(alpha = 0.14f)
                    } else {
                        ShieldWarningAmber.copy(alpha = 0.16f)
                    }
                ) {
                    Text(
                        text = stringResource(
                            if (deviceInfo.isAndroid13To16Supported) {
                                R.string.health_badge_supported
                            } else {
                                R.string.health_badge_newer_os
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (deviceInfo.isAndroid13To16Supported) {
                            ShieldActiveEmerald
                        } else {
                            ShieldWarningAmber
                        },
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Progress summary bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            if (health.allRequiredReady) {
                                R.string.health_progress_all_ready
                            } else {
                                R.string.health_progress_needed
                            }
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(
                            R.string.health_progress_count,
                            health.requiredReadyCount,
                            health.requiredTotalCount
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (health.allRequiredReady) {
                            ShieldActiveEmerald
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp)),
                    color = if (health.allRequiredReady) {
                        ShieldActiveEmerald
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round
                )
            }

            if (deviceInfo.isAiPlusOrNxtQ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.health_nxtq_tip),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Checklist rows
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                HealthCheckRow(
                    icon = Icons.Rounded.PhoneInTalk,
                    title = stringResource(R.string.health_item_dialer_title),
                    subtitle = stringResource(R.string.health_item_dialer_desc),
                    isReady = health.isDefaultDialer,
                    isOptional = false,
                    onFix = onRequestDefaultDialer,
                    testTag = "health_row_dialer"
                )
                HealthCheckRow(
                    icon = Icons.Rounded.Shield,
                    title = stringResource(R.string.health_item_screening_title),
                    subtitle = stringResource(R.string.health_item_screening_desc),
                    isReady = health.isCallScreeningHeld,
                    isOptional = false,
                    onFix = onRequestCallScreening,
                    testTag = "health_row_screening"
                )
                HealthCheckRow(
                    icon = Icons.Rounded.PermPhoneMsg,
                    title = stringResource(R.string.health_item_phone_perms_title),
                    subtitle = stringResource(R.string.health_item_phone_perms_desc),
                    isReady = health.hasPhonePermissions,
                    isOptional = false,
                    onFix = onRequestPhonePermissions,
                    testTag = "health_row_phone_perms"
                )
                HealthCheckRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = stringResource(R.string.health_item_notifications_title),
                    subtitle = stringResource(R.string.health_item_notifications_desc),
                    isReady = health.hasNotificationPermission,
                    isOptional = false,
                    onFix = onRequestNotifications,
                    testTag = "health_row_notifications"
                )
                HealthCheckRow(
                    icon = Icons.Rounded.Fullscreen,
                    title = stringResource(R.string.health_item_fsi_title),
                    subtitle = stringResource(R.string.health_item_fsi_desc),
                    isReady = health.canUseFullScreenIntent,
                    isOptional = false,
                    onFix = onRequestFullScreenIntent,
                    testTag = "health_row_fsi"
                )
                HealthCheckRow(
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = stringResource(R.string.health_item_battery_title),
                    subtitle = stringResource(R.string.health_item_battery_desc),
                    isReady = health.isBatteryUnrestricted,
                    isOptional = false,
                    onFix = onRequestBatteryUnrestricted,
                    testTag = "health_row_battery"
                )
                HealthCheckRow(
                    icon = Icons.Rounded.Layers,
                    title = stringResource(R.string.health_item_overlay_title),
                    subtitle = stringResource(R.string.health_item_overlay_desc),
                    isReady = health.canDrawOverlays,
                    isOptional = true,
                    onFix = onRequestOverlayPermission,
                    testTag = "health_row_overlay"
                )
            }
        }
    }
}

@Composable
private fun HealthCheckRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isReady: Boolean,
    isOptional: Boolean,
    onFix: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isReady) {
                ShieldActiveEmerald
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(20.dp)
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isReady) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = stringResource(R.string.health_status_ready),
                    tint = ShieldActiveEmerald,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.health_status_ready),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = ShieldActiveEmerald,
                    maxLines = 1,
                    softWrap = false
                )
            }
        } else {
            TextButton(
                onClick = onFix,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("${testTag}_fix"),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = if (isOptional) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        ShieldWarningAmber
                    }
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!isOptional) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = stringResource(
                            if (isOptional) {
                                R.string.health_action_optional
                            } else {
                                R.string.health_action_fix
                            }
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
