package com.callguard.app.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callguard.app.R
import com.callguard.app.data.local.BlockedPrefixEntity
import com.callguard.app.data.repository.ContactDetailProfile
import com.callguard.app.data.repository.ContactPhoneDetail
import com.callguard.app.data.repository.DeviceCallLogEntry
import com.callguard.app.data.repository.DeviceCallType
import com.callguard.app.ml.CallerCategory
import com.callguard.app.ml.CallerCategoryResult
import com.callguard.app.ml.SpamMlAnalysisResult
import com.callguard.app.ui.theme.PrefixMonoStyle
import com.callguard.app.ui.theme.ShieldActiveEmerald

/**
 * Immutable UI state for the Google Phone–style Contact Details screen.
 */
data class ContactDetailUiState(
    val profile: ContactDetailProfile,
    val callHistory: List<DeviceCallLogEntry> = emptyList(),
    val isLoadingDetails: Boolean = false,
    val mlAnalysis: SpamMlAnalysisResult? = null,
    val callerCategory: CallerCategoryResult? = null,
    val matchedBlockedRule: BlockedPrefixEntity? = null
)

private const val COLLAPSED_RECENT_HISTORY_LIMIT = 5

/**
 * Google Phone–inspired Contact Details screen opened when tapping any recent call or contact.
 *
 * Displays:
 * 1. Top action bar (Back, Edit/Add Contact, Share)
 * 2. Hero circular avatar, display name, organization, and risk/category badges
 * 3. Primary 4-action bar (Call, Text, Copy, Block/Unblock)
 * 4. Contact Info card (all phone numbers with labels, emails, organization, Create Contact CTA)
 * 5. Recent Call History section at the bottom with interaction summary & expandable full history
 */
@Composable
internal fun ContactDetailScreen(
    detailState: ContactDetailUiState,
    onBack: () -> Unit,
    onCallNumber: (String) -> Unit,
    onBlockNumber: (String, String?) -> Unit,
    onUnblockRule: (BlockedPrefixEntity) -> Unit,
    onDeleteCallEntry: (DeviceCallLogEntry) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val profile = detailState.profile
    val primaryNumber = profile.primaryNumber
    val hasPhoneNumber = primaryNumber.isNotBlank()
    val isBlocked = detailState.matchedBlockedRule != null
    val callStats = remember(detailState.callHistory) {
        ContactHistoryMatcher.computeStats(detailState.callHistory)
    }
    var showFullHistory by remember(profile.normalizedPrimaryNumber) { mutableStateOf(false) }
    var showSpamDialog by remember { mutableStateOf(false) }

    val displayedTitle = profile.displayName.ifBlank {
        primaryNumber.ifBlank { stringResource(R.string.call_unknown_number) }
    }
    val showMonoTitle = !profile.isSavedContact && displayedTitle == primaryNumber

    if (showSpamDialog && detailState.mlAnalysis != null) {
        SpamAnalysisDetailDialog(
            displayTitle = displayedTitle,
            phoneNumber = primaryNumber,
            analysis = detailState.mlAnalysis,
            onDismiss = { showSpamDialog = false },
            onBlockPrefix = if (hasPhoneNumber && !isBlocked) {
                { onBlockNumber(primaryNumber, profile.displayName.takeIf { profile.isSavedContact }) }
            } else {
                null
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .testTag("contact_detail_lazy_column"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Action Bar (Back, Edit/Add Contact, Share)
            item(key = "contact_detail_top_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("contact_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.contact_detail_cd_back),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (profile.isSavedContact && !profile.lookupUriString.isNullOrBlank()) {
                            IconButton(
                                onClick = {
                                    launchEditContactIntent(
                                        context = context,
                                        lookupUriString = profile.lookupUriString,
                                        onShowMessage = onShowMessage
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("contact_detail_edit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = stringResource(R.string.contact_detail_cd_edit),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else if (hasPhoneNumber) {
                            IconButton(
                                onClick = {
                                    launchAddContactIntent(
                                        context = context,
                                        phoneNumber = primaryNumber,
                                        suggestedName = profile.displayName.takeIf { it != primaryNumber },
                                        onShowMessage = onShowMessage
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("contact_detail_add_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PersonAdd,
                                    contentDescription = stringResource(R.string.contact_detail_cd_add_contact),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (hasPhoneNumber) {
                            IconButton(
                                onClick = {
                                    launchShareContactIntent(
                                        context = context,
                                        displayName = displayedTitle,
                                        phoneNumber = primaryNumber,
                                        onShowMessage = onShowMessage
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("contact_detail_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = stringResource(R.string.contact_detail_cd_share),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Google Phone–Style Hero Identity Header
            item(key = "contact_detail_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val avatarBg = if (isBlocked) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                    val avatarFg = if (isBlocked) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    }

                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .background(avatarBg),
                        contentAlignment = Alignment.Center
                    ) {
                        if (profile.isSavedContact || (!showMonoTitle && displayedTitle.any { it.isLetter() })) {
                            Text(
                                text = extractInitials(displayedTitle),
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = avatarFg
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = avatarFg,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }

                    Text(
                        text = displayedTitle,
                        style = if (showMonoTitle) {
                            MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = PrefixMonoStyle.fontFamily,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("contact_detail_title")
                    )

                    if (!profile.organization.isNullOrBlank()) {
                        Text(
                            text = profile.organization,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (!profile.isSavedContact && hasPhoneNumber && !showMonoTitle) {
                        Text(
                            text = primaryNumber,
                            style = PrefixMonoStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Status Badges Row (Blocked pill, Unknown Caller Category, ML Spam Score)
                    if (isBlocked || detailState.callerCategory != null || detailState.mlAnalysis != null) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isBlocked) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.GppBad,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.contact_detail_badge_blocked),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }

                            detailState.callerCategory?.let { cat ->
                                ContactDetailCategoryPill(categoryResult = cat)
                            }

                            detailState.mlAnalysis?.let { ml ->
                                SpamProbabilityBadge(
                                    probabilityPercent = ml.probabilityPercent,
                                    riskTier = ml.riskTier,
                                    onClick = { showSpamDialog = true },
                                    modifier = Modifier.testTag("contact_detail_spam_badge")
                                )
                            }
                        }
                    }
                }
            }

            // Google Phone–Style 4-Button Primary Action Row (Call, Text, Copy, Block/Unblock)
            if (hasPhoneNumber) {
                item(key = "contact_detail_action_bar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Top
                    ) {
                        ContactQuickActionButton(
                            icon = Icons.Rounded.Call,
                            label = stringResource(R.string.contact_detail_action_call),
                            containerColor = ShieldActiveEmerald.copy(alpha = 0.16f),
                            contentColor = ShieldActiveEmerald,
                            onClick = { onCallNumber(primaryNumber) },
                            testTag = "contact_detail_action_call"
                        )

                        ContactQuickActionButton(
                            icon = Icons.Outlined.Sms,
                            label = stringResource(R.string.contact_detail_action_message),
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            onClick = {
                                launchSmsIntent(
                                    context = context,
                                    phoneNumber = primaryNumber,
                                    onShowMessage = onShowMessage
                                )
                            },
                            testTag = "contact_detail_action_message"
                        )

                        ContactQuickActionButton(
                            icon = Icons.Outlined.ContentCopy,
                            label = stringResource(R.string.contact_detail_action_copy),
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            onClick = {
                                copyNumberToClipboard(context, primaryNumber)
                                onShowMessage(
                                    context.getString(R.string.contact_detail_copied_number, primaryNumber)
                                )
                            },
                            testTag = "contact_detail_action_copy"
                        )

                        val matchedRule = detailState.matchedBlockedRule
                        ContactQuickActionButton(
                            icon = if (matchedRule != null) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Outlined.Block
                            },
                            label = stringResource(
                                if (matchedRule != null) {
                                    R.string.contact_detail_action_unblock
                                } else {
                                    R.string.contact_detail_action_block
                                }
                            ),
                            containerColor = if (matchedRule != null) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                            },
                            contentColor = if (matchedRule != null) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            onClick = {
                                if (matchedRule != null) {
                                    onUnblockRule(matchedRule)
                                } else {
                                    onBlockNumber(
                                        primaryNumber,
                                        profile.displayName.takeIf { profile.isSavedContact }
                                    )
                                }
                            },
                            testTag = "contact_detail_action_block"
                        )
                    }
                }
            }

            // "Contact info" Card (Google Phone style)
            item(key = "contact_detail_info_card") {
                ContactInfoCard(
                    profile = profile,
                    onCallNumber = onCallNumber,
                    onSendSms = { number -> launchSmsIntent(context, number, onShowMessage) },
                    onSendEmail = { email -> launchEmailIntent(context, email, onShowMessage) },
                    onAddContact = {
                        launchAddContactIntent(
                            context = context,
                            phoneNumber = primaryNumber,
                            suggestedName = profile.displayName.takeIf { it != primaryNumber },
                            onShowMessage = onShowMessage
                        )
                    }
                )
            }

            // "Recent" Call History Section at the Bottom (Google Phone style)
            item(key = "contact_detail_recent_history_card") {
                ContactRecentHistoryCard(
                    callHistory = detailState.callHistory,
                    stats = callStats,
                    isLoading = detailState.isLoadingDetails,
                    showFullHistory = showFullHistory,
                    onToggleFullHistory = { showFullHistory = !showFullHistory },
                    onDeleteCallEntry = onDeleteCallEntry
                )
            }

            item(key = "contact_detail_bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ContactQuickActionButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ContactInfoCard(
    profile: ContactDetailProfile,
    onCallNumber: (String) -> Unit,
    onSendSms: (String) -> Unit,
    onSendEmail: (String) -> Unit,
    onAddContact: () -> Unit
) {
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contact_detail_info_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.contact_detail_section_info),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            profile.phoneNumbers.forEachIndexed { index, phone ->
                ContactPhoneInfoRow(
                    phone = phone,
                    onCall = { onCallNumber(phone.number) },
                    onSms = { onSendSms(phone.number) }
                )
                if (index < profile.phoneNumbers.lastIndex ||
                    profile.emails.isNotEmpty() ||
                    !profile.organization.isNullOrBlank() ||
                    !profile.isSavedContact
                ) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )
                }
            }

            profile.emails.forEachIndexed { index, email ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSendEmail(email) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Email,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = email,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.contact_detail_label_email),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (index < profile.emails.lastIndex || !profile.organization.isNullOrBlank()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )
                }
            }

            if (!profile.organization.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Business,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.organization,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.contact_detail_label_organization),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!profile.isSavedContact && profile.primaryNumber.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onAddContact)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("contact_detail_create_contact_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PersonAdd,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(R.string.contact_detail_create_new_contact),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactPhoneInfoRow(
    phone: ContactPhoneDetail,
    onCall: () -> Unit,
    onSms: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCall)
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Phone,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = phone.number,
                style = PrefixMonoStyle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = phone.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        IconButton(
            onClick = onSms,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Outlined.Sms,
                contentDescription = stringResource(R.string.contact_detail_action_message),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ContactRecentHistoryCard(
    callHistory: List<DeviceCallLogEntry>,
    stats: ContactCallStats,
    isLoading: Boolean,
    showFullHistory: Boolean,
    onToggleFullHistory: () -> Unit,
    onDeleteCallEntry: (DeviceCallLogEntry) -> Unit
) {
    val visibleHistory = remember(callHistory, showFullHistory) {
        if (showFullHistory || callHistory.size <= COLLAPSED_RECENT_HISTORY_LIMIT) {
            callHistory
        } else {
            callHistory.take(COLLAPSED_RECENT_HISTORY_LIMIT)
        }
    }

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contact_detail_recent_history_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Section Header + Total Count + Loading Spinner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.contact_detail_section_recent),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    if (stats.totalCalls > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.contact_detail_history_count,
                                    stats.totalCalls
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            // Compact Interaction Summary Strip
            if (stats.totalCalls > 0) {
                Text(
                    text = stringResource(
                        R.string.contact_detail_stats_summary,
                        stats.incomingCount,
                        stats.outgoingCount,
                        stats.missedCount
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            if (visibleHistory.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.contact_detail_history_empty_title),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.contact_detail_history_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                visibleHistory.forEachIndexed { index, entry ->
                    ContactHistoryEntryRow(
                        entry = entry,
                        onDelete = { onDeleteCallEntry(entry) }
                    )
                    if (index < visibleHistory.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                        )
                    }
                }

                if (callHistory.size > COLLAPSED_RECENT_HISTORY_LIMIT) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        TextButton(
                            onClick = onToggleFullHistory,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("contact_detail_toggle_full_history")
                        ) {
                            Text(
                                text = if (showFullHistory) {
                                    stringResource(R.string.contact_detail_show_less_history)
                                } else {
                                    stringResource(
                                        R.string.contact_detail_see_full_history,
                                        callHistory.size
                                    )
                                }
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = if (showFullHistory) {
                                    Icons.Rounded.ExpandLess
                                } else {
                                    Icons.Rounded.ExpandMore
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactHistoryEntryRow(
    entry: DeviceCallLogEntry,
    onDelete: () -> Unit
) {
    val (typeIcon, typeTint, typeLabelRes) = when (entry.type) {
        DeviceCallType.INCOMING -> Triple(
            Icons.AutoMirrored.Rounded.CallReceived,
            MaterialTheme.colorScheme.secondary,
            R.string.call_type_incoming
        )
        DeviceCallType.OUTGOING -> Triple(
            Icons.AutoMirrored.Rounded.CallMade,
            MaterialTheme.colorScheme.primary,
            R.string.call_type_outgoing
        )
        DeviceCallType.MISSED -> Triple(
            Icons.AutoMirrored.Rounded.CallMissed,
            MaterialTheme.colorScheme.error,
            R.string.call_type_missed
        )
        DeviceCallType.REJECTED -> Triple(
            Icons.Rounded.PhoneDisabled,
            MaterialTheme.colorScheme.error,
            R.string.call_type_rejected
        )
    }

    val formattedTime = remember(entry.dateMillis) { formatBlockedTimestamp(entry.dateMillis) }
    val durationLabel = remember(entry.durationSeconds) {
        formatDetailCallDuration(entry.durationSeconds)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
            .testTag("contact_detail_history_row_${entry.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = typeIcon,
            contentDescription = stringResource(typeLabelRes),
            tint = typeTint,
            modifier = Modifier.size(20.dp)
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (entry.simSlot != null) {
                    SimSlotBadge(
                        simSlot = entry.simSlot,
                        carrierName = entry.simCarrierName,
                        showCarrierName = true,
                        modifier = Modifier.testTag("contact_detail_history_sim_${entry.id}")
                    )
                }
            }
            val detailSubtitle = buildString {
                append(stringResource(typeLabelRes))
                append(" • ")
                append(durationLabel ?: stringResource(R.string.contact_detail_did_not_connect))
            }
            Text(
                text = detailSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("contact_detail_history_delete_${entry.id}")
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = stringResource(R.string.call_history_swipe_action_delete),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ContactDetailCategoryPill(categoryResult: CallerCategoryResult) {
    val labelRes = when (categoryResult.category) {
        CallerCategory.FREQUENT_CALLER -> R.string.caller_category_frequent
        CallerCategory.POTENTIAL_BUSINESS -> R.string.caller_category_business
        CallerCategory.OCCASIONAL_CALLER -> R.string.caller_category_occasional
        CallerCategory.ONE_TIME_CONTACT -> R.string.caller_category_one_time
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

private fun formatDetailCallDuration(durationSeconds: Long): String? {
    if (durationSeconds <= 0L) return null
    val hours = durationSeconds / 3600
    val minutes = (durationSeconds % 3600) / 60
    val seconds = durationSeconds % 60
    return when {
        hours > 0 -> "${hours}h ${minutes}m"
        minutes > 0 -> "${minutes}m ${seconds}s"
        else -> "${seconds}s"
    }
}

private fun copyNumberToClipboard(context: Context, phoneNumber: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard?.setPrimaryClip(ClipData.newPlainText("Phone Number", phoneNumber))
}

private fun launchSmsIntent(
    context: Context,
    phoneNumber: String,
    onShowMessage: (String) -> Unit
) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phoneNumber)}")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onShowMessage(context.getString(R.string.contact_detail_no_sms_app))
    }
}

private fun launchEmailIntent(
    context: Context,
    email: String,
    onShowMessage: (String) -> Unit
) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(email)}")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onShowMessage(context.getString(R.string.contact_detail_no_email_app))
    }
}

private fun launchAddContactIntent(
    context: Context,
    phoneNumber: String,
    suggestedName: String?,
    onShowMessage: (String) -> Unit
) {
    val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
        type = ContactsContract.RawContacts.CONTENT_TYPE
        putExtra(ContactsContract.Intents.Insert.PHONE, phoneNumber)
        if (!suggestedName.isNullOrBlank()) {
            putExtra(ContactsContract.Intents.Insert.NAME, suggestedName)
        }
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onShowMessage(context.getString(R.string.contact_detail_no_contacts_app))
    }
}

private fun launchEditContactIntent(
    context: Context,
    lookupUriString: String,
    onShowMessage: (String) -> Unit
) {
    val intent = Intent(Intent.ACTION_EDIT, Uri.parse(lookupUriString)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onShowMessage(context.getString(R.string.contact_detail_no_contacts_app))
    }
}

private fun launchShareContactIntent(
    context: Context,
    displayName: String,
    phoneNumber: String,
    onShowMessage: (String) -> Unit
) {
    val shareText = if (displayName == phoneNumber) {
        phoneNumber
    } else {
        "$displayName\n$phoneNumber"
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, shareText)
    }
    try {
        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.contact_detail_cd_share)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    } catch (_: ActivityNotFoundException) {
        onShowMessage(context.getString(R.string.contact_detail_no_share_app))
    }
}
