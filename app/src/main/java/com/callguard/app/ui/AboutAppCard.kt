package com.callguard.app.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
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
import com.callguard.app.ui.theme.JetBrainsMonoFontFamily
import com.callguard.app.ui.theme.ShieldActiveEmerald
import com.callguard.app.ui.theme.ShieldWarningAmber

/**
 * Classification for each release note item shown in CallCalm's committed version history.
 */
enum class ReleaseChangeKind {
    FIX,
    AMENDMENT,
    FEATURE
}

/**
 * Single documented fix, amendment, or feature entry belonging to an [AppVersionRelease].
 */
data class ReleaseChangeEntry(
    val kind: ReleaseChangeKind,
    @StringRes val descriptionRes: Int
)

/**
 * Represents one committed CallCalm version displayed inside About CallCalm.
 */
data class AppVersionRelease(
    val versionName: String,
    val buildNumber: Int,
    @StringRes val titleRes: Int,
    val changes: List<ReleaseChangeEntry>
)

/**
 * Authoritative catalog of all committed CallCalm versions with their fixes and amendments,
 * ordered newest-first.
 */
object AppReleaseCatalog {
    val releases: List<AppVersionRelease> = listOf(
        AppVersionRelease(
            versionName = "1.12",
            buildNumber = 13,
            titleRes = R.string.release_v1_12_title,
            changes = listOf(
                ReleaseChangeEntry(ReleaseChangeKind.FIX, R.string.release_v1_12_change_1),
                ReleaseChangeEntry(ReleaseChangeKind.FIX, R.string.release_v1_12_change_2),
                ReleaseChangeEntry(ReleaseChangeKind.AMENDMENT, R.string.release_v1_12_change_3)
            )
        ),
        AppVersionRelease(
            versionName = "1.11",
            buildNumber = 12,
            titleRes = R.string.release_v1_11_title,
            changes = listOf(
                ReleaseChangeEntry(ReleaseChangeKind.FEATURE, R.string.release_v1_11_change_1),
                ReleaseChangeEntry(ReleaseChangeKind.FEATURE, R.string.release_v1_11_change_2)
            )
        ),
        AppVersionRelease(
            versionName = "1.10",
            buildNumber = 11,
            titleRes = R.string.release_v1_10_title,
            changes = listOf(
                ReleaseChangeEntry(ReleaseChangeKind.AMENDMENT, R.string.release_v1_10_change_1),
                ReleaseChangeEntry(ReleaseChangeKind.AMENDMENT, R.string.release_v1_10_change_2)
            )
        ),
        AppVersionRelease(
            versionName = "1.9",
            buildNumber = 10,
            titleRes = R.string.release_v1_9_title,
            changes = listOf(
                ReleaseChangeEntry(ReleaseChangeKind.AMENDMENT, R.string.release_v1_9_change_1)
            )
        ),
        AppVersionRelease(
            versionName = "1.8",
            buildNumber = 9,
            titleRes = R.string.release_v1_8_title,
            changes = listOf(
                ReleaseChangeEntry(ReleaseChangeKind.FEATURE, R.string.release_v1_8_change_1),
                ReleaseChangeEntry(ReleaseChangeKind.AMENDMENT, R.string.release_v1_8_change_2)
            )
        ),
        AppVersionRelease(
            versionName = "1.7",
            buildNumber = 8,
            titleRes = R.string.release_v1_7_title,
            changes = listOf(
                ReleaseChangeEntry(ReleaseChangeKind.AMENDMENT, R.string.release_v1_7_change_1),
                ReleaseChangeEntry(ReleaseChangeKind.FEATURE, R.string.release_v1_7_change_2)
            )
        ),
        AppVersionRelease(
            versionName = "1.6",
            buildNumber = 7,
            titleRes = R.string.release_v1_6_title,
            changes = listOf(
                ReleaseChangeEntry(ReleaseChangeKind.FEATURE, R.string.release_v1_6_change_1),
                ReleaseChangeEntry(ReleaseChangeKind.FEATURE, R.string.release_v1_6_change_2),
                ReleaseChangeEntry(ReleaseChangeKind.AMENDMENT, R.string.release_v1_6_change_3)
            )
        ),
        AppVersionRelease(
            versionName = "1.5",
            buildNumber = 6,
            titleRes = R.string.release_v1_5_title,
            changes = listOf(
                ReleaseChangeEntry(ReleaseChangeKind.FIX, R.string.release_v1_5_change_1),
                ReleaseChangeEntry(ReleaseChangeKind.FIX, R.string.release_v1_5_change_2)
            )
        ),
        AppVersionRelease(
            versionName = "1.4",
            buildNumber = 5,
            titleRes = R.string.release_v1_4_title,
            changes = listOf(
                ReleaseChangeEntry(ReleaseChangeKind.AMENDMENT, R.string.release_v1_4_change_1)
            )
        ),
        AppVersionRelease(
            versionName = "1.3",
            buildNumber = 4,
            titleRes = R.string.release_v1_3_title,
            changes = listOf(
                ReleaseChangeEntry(ReleaseChangeKind.FEATURE, R.string.release_v1_3_change_1),
                ReleaseChangeEntry(ReleaseChangeKind.FIX, R.string.release_v1_3_change_2)
            )
        ),
        AppVersionRelease(
            versionName = "1.2",
            buildNumber = 3,
            titleRes = R.string.release_v1_2_title,
            changes = listOf(
                ReleaseChangeEntry(ReleaseChangeKind.AMENDMENT, R.string.release_v1_2_change_1),
                ReleaseChangeEntry(ReleaseChangeKind.FEATURE, R.string.release_v1_2_change_2),
                ReleaseChangeEntry(ReleaseChangeKind.FEATURE, R.string.release_v1_2_change_3)
            )
        ),
        AppVersionRelease(
            versionName = "1.1",
            buildNumber = 2,
            titleRes = R.string.release_v1_1_title,
            changes = listOf(
                ReleaseChangeEntry(ReleaseChangeKind.FEATURE, R.string.release_v1_1_change_1),
                ReleaseChangeEntry(ReleaseChangeKind.AMENDMENT, R.string.release_v1_1_change_2)
            )
        ),
        AppVersionRelease(
            versionName = "1.0",
            buildNumber = 1,
            titleRes = R.string.release_v1_0_title,
            changes = listOf(
                ReleaseChangeEntry(ReleaseChangeKind.FEATURE, R.string.release_v1_0_change_1)
            )
        )
    )

    val totalVersions: Int get() = releases.size

    val oldestVersionTag: String get() = "v${releases.last().versionName}"

    val latestVersionTag: String get() = "v${releases.first().versionName}"

    val totalFixes: Int
        get() = releases.sumOf { release ->
            release.changes.count { it.kind == ReleaseChangeKind.FIX }
        }

    val totalAmendments: Int
        get() = releases.sumOf { release ->
            release.changes.count { it.kind == ReleaseChangeKind.AMENDMENT }
        }

    val totalFeatures: Int
        get() = releases.sumOf { release ->
            release.changes.count { it.kind == ReleaseChangeKind.FEATURE }
        }
}

/**
 * Material 3 About & App Information card displaying the CallCalm branding,
 * Play Store title, live build version details, committed version totals, and developer credits.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AboutAppCard(
    modifier: Modifier = Modifier
) {
    val versionText = stringResource(
        R.string.about_version_value,
        BuildConfig.VERSION_NAME,
        BuildConfig.VERSION_CODE
    )
    val totalVersionsText = stringResource(
        R.string.about_total_versions_value,
        AppReleaseCatalog.totalVersions,
        AppReleaseCatalog.oldestVersionTag,
        AppReleaseCatalog.latestVersionTag
    )
    val statsSummary = stringResource(
        R.string.about_changelog_stats_summary,
        AppReleaseCatalog.totalFixes,
        AppReleaseCatalog.totalAmendments,
        AppReleaseCatalog.totalFeatures
    )

    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("about_app_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.outlinedCardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // App Identity Row (Custom Icon + Play Store Title + Version & Count Pills)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_callcalm_badge),
                    contentDescription = stringResource(R.string.about_app_icon_cd),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.play_store_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("about_play_store_title")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)
                        ) {
                            Text(
                                text = versionText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                                    .testTag("about_version_badge")
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.about_total_versions_pill,
                                    AppReleaseCatalog.totalVersions
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                                    .testTag("about_total_versions_badge")
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            )

            // Current Version Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.about_version_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = versionText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("about_version_text")
                    )
                }
            }

            // Committed Versions Summary Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.tertiaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.about_total_versions_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = totalVersionsText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("about_total_versions_text")
                    )
                    Text(
                        text = statsSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("about_changelog_stats_text")
                    )
                }
            }

            // Developed By Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.about_developed_by_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.about_developer_value),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("about_developer_text")
                    )
                }
            }
        }
    }
}

/**
 * Interactive Version History timeline listing every committed release of CallCalm
 * along with color-coded Fix, Amendment, and New feature entries.
 */
@Composable
internal fun AboutVersionHistorySection(
    modifier: Modifier = Modifier
) {
    val releases = AppReleaseCatalog.releases
    var expandedBuilds by remember {
        mutableStateOf(
            setOf(
                releases.first().buildNumber,
                releases.getOrNull(1)?.buildNumber ?: releases.first().buildNumber
            )
        )
    }
    val allExpanded = expandedBuilds.size == releases.size

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("about_version_history_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.about_changelog_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.about_changelog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            TextButton(
                onClick = {
                    expandedBuilds = if (allExpanded) {
                        emptySet()
                    } else {
                        releases.map { it.buildNumber }.toSet()
                    }
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("about_changelog_expand_toggle")
            ) {
                Text(
                    text = stringResource(
                        if (allExpanded) {
                            R.string.about_changelog_collapse_all
                        } else {
                            R.string.about_changelog_expand_all
                        }
                    ),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        releases.forEachIndexed { index, release ->
            val isExpanded = release.buildNumber in expandedBuilds
            val isLatest = index == 0
            ReleaseVersionCard(
                release = release,
                isLatest = isLatest,
                isExpanded = isExpanded,
                onToggle = {
                    expandedBuilds = if (isExpanded) {
                        expandedBuilds - release.buildNumber
                    } else {
                        expandedBuilds + release.buildNumber
                    }
                }
            )
        }
    }
}

@Composable
private fun ReleaseVersionCard(
    release: AppVersionRelease,
    isLatest: Boolean,
    isExpanded: Boolean,
    onToggle: () -> Unit
) {
    val toggleLabel = stringResource(R.string.about_changelog_toggle_cd, "v${release.versionName}")

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("about_release_card_${release.buildNumber}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isLatest) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isLatest) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        role = Role.Button,
                        onClick = onToggle
                    )
                    .semantics { contentDescription = toggleLabel }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isLatest) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = "v${release.versionName}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (isLatest) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.about_changelog_build_label, release.buildNumber),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (isLatest) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = ShieldActiveEmerald.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = stringResource(R.string.about_changelog_latest_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = ShieldActiveEmerald,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(release.titleRes),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                    release.changes.forEach { change ->
                        ReleaseChangeRow(entry = change)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseChangeRow(
    entry: ReleaseChangeEntry
) {
    val (tagText, bgColor, fgColor) = when (entry.kind) {
        ReleaseChangeKind.FIX -> Triple(
            stringResource(R.string.about_change_tag_fix),
            ShieldWarningAmber.copy(alpha = 0.16f),
            ShieldWarningAmber
        )
        ReleaseChangeKind.AMENDMENT -> Triple(
            stringResource(R.string.about_change_tag_amendment),
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
        ReleaseChangeKind.FEATURE -> Triple(
            stringResource(R.string.about_change_tag_feature),
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
            MaterialTheme.colorScheme.onPrimaryContainer
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = bgColor,
            modifier = Modifier.padding(top = 1.dp)
        ) {
            Text(
                text = tagText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = fgColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
        Text(
            text = stringResource(entry.descriptionRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
