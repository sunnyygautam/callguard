package com.callguard.app.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.callguard.app.R
import com.callguard.app.data.local.BlockedPrefixEntity
import com.callguard.app.data.repository.DeviceCallLogEntry
import com.callguard.app.data.repository.DeviceCallType
import com.callguard.app.data.repository.DeviceContactEntry
import com.callguard.app.ml.SpamMlAnalysisResult
import com.callguard.app.ml.SpamRiskTier
import com.callguard.app.telecom.PhoneNumberMatcher
import com.callguard.app.ui.theme.PrefixMonoStyle
import com.callguard.app.ui.theme.ShieldActiveEmerald
import com.callguard.app.ui.theme.ShieldWarningAmber
import kotlinx.coroutines.delay

/**
 * Material 3 Expressive Home screen matching the attached screenshots:
 * - Clean top pill "Search contacts" bar (tapping opens full-screen Search overlay)
 * - Rounded-rectangle filter chips (All, Missed, Contacts, Non-spam, Incoming, Outgoing)
 * - Collapsible Favourites avatar carousel with "View contacts" pill
 * - Date-grouped call history under Today, Yesterday, and Older headers in segmented cards
 * - Live relative recent call timestamps ("3 min. ago", "12:11", "Thu, 20:58")
 */
@Composable
internal fun HomeContactsScreen(
    uiState: CallGuardUiState,
    onContactsSearchChanged: (String) -> Unit,
    onRefreshContacts: () -> Unit,
    onCallHistoryFilterSelected: (CallHistoryFilter) -> Unit,
    onCallHistorySearchChanged: (String) -> Unit,
    onRefreshCallHistory: () -> Unit,
    onQuickBlockNumber: (String, String?) -> Unit,
    onSwipeBlockNumber: (String, String?) -> Unit,
    onUnblockRule: (BlockedPrefixEntity) -> Unit,
    onDeleteCallHistoryEntry: (DeviceCallLogEntry, Boolean) -> Unit,
    onOpenContactDetailFromCall: (DeviceCallLogEntry) -> Unit,
    onOpenContactDetailFromContact: (DeviceContactEntry) -> Unit,
    onOpenContactDetailFromNumber: (String, String?) -> Unit,
    onCloseContactDetail: () -> Unit,
    onToggleFavourite: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pendingCallNumber by remember { mutableStateOf<String?>(null) }
    var pendingDeleteCallEntry by remember { mutableStateOf<DeviceCallLogEntry?>(null) }
    var inspectedSpamItem by remember { mutableStateOf<InspectedSpamNumber?>(null) }
    var isSearchOverlayOpen by rememberSaveable { mutableStateOf(false) }
    var isAllContactsBrowserOpen by rememberSaveable { mutableStateOf(false) }
    var isFavouritesExpanded by rememberSaveable { mutableStateOf(true) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Refresh relative call timestamps ("3 min. ago") once per minute while Home is visible
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val callPhonePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        val numberToCall = pendingCallNumber
        pendingCallNumber = null
        if (!numberToCall.isNullOrBlank()) {
            launchPhoneCall(
                context = context,
                phoneNumber = numberToCall,
                useDirectCall = isGranted,
                onShowMessage = onShowMessage
            )
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        onRefreshContacts()
        if (!isGranted) {
            onShowMessage(context.getString(R.string.snackbar_permissions_denied))
        }
    }

    val callLogPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        onRefreshCallHistory()
        if (!isGranted) {
            onShowMessage(context.getString(R.string.snackbar_permissions_denied))
        }
    }

    val writeCallLogPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        val entryToDelete = pendingDeleteCallEntry
        pendingDeleteCallEntry = null
        if (entryToDelete != null) {
            onDeleteCallHistoryEntry(entryToDelete, isGranted)
        }
    }

    fun requestDeleteCallHistoryEntry(entry: DeviceCallLogEntry): Boolean {
        val hasWriteCallLog = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        return if (hasWriteCallLog) {
            onDeleteCallHistoryEntry(entry, true)
            true
        } else {
            pendingDeleteCallEntry = entry
            writeCallLogPermissionLauncher.launch(Manifest.permission.WRITE_CALL_LOG)
            false
        }
    }

    fun initiateCall(rawNumber: String) {
        val cleaned = rawNumber.trim()
        if (cleaned.isEmpty()) return
        val hasCallPhone = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        if (hasCallPhone) {
            launchPhoneCall(
                context = context,
                phoneNumber = cleaned,
                useDirectCall = true,
                onShowMessage = onShowMessage
            )
        } else {
            pendingCallNumber = cleaned
            callPhonePermissionLauncher.launch(Manifest.permission.CALL_PHONE)
        }
    }

    val unifiedSearchQuery = uiState.contactsSearchQuery
    val onUnifiedSearchChanged: (String) -> Unit = { query ->
        onContactsSearchChanged(query)
        onCallHistorySearchChanged(query)
    }

    val contactsByNormalized = remember(uiState.deviceContacts) {
        buildMap<String, DeviceContactEntry> {
            for (contact in uiState.deviceContacts) {
                val key = contact.normalizedNumber.ifBlank { contact.phoneNumber }
                if (key.isNotEmpty()) {
                    putIfAbsent(key, contact)
                }
            }
        }
    }

    val favourites = remember(
        uiState.deviceContacts,
        uiState.deviceCallLogs,
        uiState.spamBlockerSettings.pinnedFavouriteNumbers
    ) {
        FavouritesResolver.buildFavourites(
            contacts = uiState.deviceContacts,
            recentCalls = uiState.deviceCallLogs,
            pinnedNumbers = uiState.spamBlockerSettings.pinnedFavouriteNumbers
        )
    }

    val filteredCalls = remember(
        uiState.deviceCallLogs,
        uiState.callHistoryFilter,
        contactsByNormalized,
        uiState.callHistoryCarrierTreatments,
        uiState.callHistoryMlScores
    ) {
        filterDeviceCallLogs(
            logs = uiState.deviceCallLogs,
            filter = uiState.callHistoryFilter,
            searchQuery = "",
            savedContactNormalizedNumbers = contactsByNormalized.keys,
            carrierTreatments = uiState.callHistoryCarrierTreatments,
            mlScores = uiState.callHistoryMlScores
        )
    }

    val groupedCalls = remember(filteredCalls, nowMillis) {
        CallHistoryGrouper.groupByDateSection(filteredCalls, nowMillis)
    }

    inspectedSpamItem?.let { inspected ->
        SpamAnalysisDetailDialog(
            displayTitle = inspected.displayTitle,
            phoneNumber = inspected.phoneNumber,
            analysis = inspected.analysis,
            onDismiss = { inspectedSpamItem = null },
            onBlockPrefix = if (inspected.phoneNumber.isNotBlank()) {
                { onQuickBlockNumber(inspected.phoneNumber, inspected.contactName) }
            } else {
                null
            }
        )
    }

    val selectedDetail = uiState.selectedContactDetail
    if (selectedDetail != null) {
        ContactDetailScreen(
            detailState = selectedDetail,
            onBack = onCloseContactDetail,
            onCallNumber = ::initiateCall,
            onBlockNumber = onSwipeBlockNumber,
            onUnblockRule = onUnblockRule,
            onDeleteCallEntry = { entry -> requestDeleteCallHistoryEntry(entry) },
            onShowMessage = onShowMessage,
            modifier = modifier
        )
        return
    }

    // Full-screen Search or "View contacts" overlay matching Image 1
    if (isSearchOverlayOpen || isAllContactsBrowserOpen || unifiedSearchQuery.isNotBlank()) {
        val overlayContacts = if (unifiedSearchQuery.isBlank()) {
            uiState.deviceContacts
        } else {
            uiState.searchedContacts
        }
        HomeSearchOverlay(
            query = unifiedSearchQuery,
            autoFocus = isSearchOverlayOpen && !isAllContactsBrowserOpen,
            showFavouriteToggles = isAllContactsBrowserOpen,
            contactsToDisplay = overlayContacts,
            pinnedFavouriteNumbers = uiState.spamBlockerSettings.pinnedFavouriteNumbers,
            isSearchingContacts = uiState.isSearchingContacts,
            hasContactsPermission = uiState.hasContactsPermission,
            searchedNumberAnalysis = uiState.searchedNumberMlAnalysis,
            searchedNumberBlockedRule = uiState.searchedNumberBlockedRule,
            onQueryChanged = onUnifiedSearchChanged,
            onClose = {
                isSearchOverlayOpen = false
                isAllContactsBrowserOpen = false
                if (unifiedSearchQuery.isNotBlank()) {
                    onUnifiedSearchChanged("")
                }
            },
            onRequestContactsPermission = {
                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            },
            onOpenContactDetails = onOpenContactDetailFromContact,
            onOpenNumberDetails = onOpenContactDetailFromNumber,
            onInspectNumberMl = { number, contactName, analysis ->
                inspectedSpamItem = InspectedSpamNumber(
                    displayTitle = contactName ?: number,
                    phoneNumber = number,
                    analysis = analysis,
                    contactName = contactName
                )
            },
            onCallNumber = ::initiateCall,
            onBlockNumber = onQuickBlockNumber,
            onToggleFavourite = { contact -> onToggleFavourite(contact.phoneNumber) },
            modifier = modifier
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .testTag("home_lazy_column"),
            contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Pill "Search contacts" Bar
            item(key = "home_search_bar") {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    HomeSearchPillBar(
                        isRefreshing = uiState.isLoadingCallHistory || uiState.isLoadingContacts,
                        onOpenSearch = { isSearchOverlayOpen = true },
                        onRefresh = {
                            onRefreshContacts()
                            onRefreshCallHistory()
                        }
                    )
                }
            }

            // Rounded-rectangle Filter Chips (All, Missed, Contacts, Non-spam, Incoming, Outgoing)
            item(key = "home_filter_tabs") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CallHistoryFilter.entries.forEach { filter ->
                        val labelRes = when (filter) {
                            CallHistoryFilter.ALL -> R.string.call_history_filter_all
                            CallHistoryFilter.MISSED -> R.string.call_history_filter_missed
                            CallHistoryFilter.CONTACTS -> R.string.call_history_filter_contacts
                            CallHistoryFilter.NON_SPAM -> R.string.call_history_filter_non_spam
                            CallHistoryFilter.INCOMING -> R.string.call_history_filter_incoming
                            CallHistoryFilter.OUTGOING -> R.string.call_history_filter_outgoing
                        }
                        HomeFilterChip(
                            label = stringResource(labelRes),
                            selected = uiState.callHistoryFilter == filter,
                            onClick = { onCallHistoryFilterSelected(filter) },
                            modifier = Modifier.testTag("call_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            // Collapsible Favourites Strip + "View contacts" Pill
            item(key = "home_favourites") {
                HomeFavouritesSection(
                    favourites = favourites,
                    hasContactsPermission = uiState.hasContactsPermission,
                    isExpanded = isFavouritesExpanded,
                    onToggleExpanded = { isFavouritesExpanded = !isFavouritesExpanded },
                    onViewContacts = {
                        isAllContactsBrowserOpen = true
                        onRefreshContacts()
                    },
                    onGrantContactsPermission = {
                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    },
                    onCallFavourite = { contact -> initiateCall(contact.phoneNumber) },
                    onOpenFavouriteDetail = onOpenContactDetailFromContact
                )
            }

            // Call History Permission Gate / Empty / Today-Yesterday-Older Grouped Rows
            if (!uiState.hasCallLogPermission) {
                item(key = "call_log_permission_card") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        CallLogPermissionCard(
                            onGrantPermission = {
                                callLogPermissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
                            }
                        )
                    }
                }
            } else if (groupedCalls.isEmpty() && !uiState.isLoadingCallHistory) {
                item(key = "empty_device_call_history") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        EmptyDeviceCallHistoryCard()
                    }
                }
            } else {
                groupedCalls.forEach { group ->
                    item(key = "call_section_header_${group.section.name}") {
                        val headerRes = when (group.section) {
                            CallDateSection.TODAY -> R.string.call_history_section_today
                            CallDateSection.YESTERDAY -> R.string.call_history_section_yesterday
                            CallDateSection.OLDER -> R.string.call_history_section_older
                        }
                        Text(
                            text = stringResource(headerRes),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 22.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)
                                .testTag("call_history_section_${group.section.name.lowercase()}")
                        )
                    }

                    val groupSize = group.calls.size
                    itemsIndexed(
                        items = group.calls,
                        key = { _, entry -> "device_call_${entry.id}" }
                    ) { index, entry ->
                        val normalized = PhoneNumberMatcher.normalize(entry.number)
                            .ifBlank { entry.number.trim() }
                        val matchedContact = contactsByNormalized[normalized]
                        val mlScore = uiState.callHistoryMlScores[entry.id]
                        val carrierTreatment = uiState.callHistoryCarrierTreatments[entry.id]
                        val fallbackTitle = entry.cachedName
                            ?: matchedContact?.displayName
                            ?: entry.number.ifBlank { stringResource(R.string.call_unknown_number) }
                        val itemShape = segmentedItemShape(index, groupSize)

                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            SwipeableCallLogItem(
                                entry = entry,
                                matchedContact = matchedContact,
                                nowMillis = nowMillis,
                                shape = itemShape,
                                mlAnalysis = mlScore,
                                carrierTreatment = carrierTreatment,
                                onOpenDetails = { onOpenContactDetailFromCall(entry) },
                                onInspectMlScore = {
                                    if (mlScore != null) {
                                        inspectedSpamItem = InspectedSpamNumber(
                                            displayTitle = fallbackTitle,
                                            phoneNumber = entry.number,
                                            analysis = mlScore,
                                            contactName = entry.cachedName ?: matchedContact?.displayName
                                        )
                                    }
                                },
                                onCallBack = { initiateCall(entry.number) },
                                onSwipeBlock = {
                                    onSwipeBlockNumber(
                                        entry.number,
                                        entry.cachedName ?: matchedContact?.displayName
                                    )
                                },
                                onSwipeDelete = { requestDeleteCallHistoryEntry(entry) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class InspectedSpamNumber(
    val displayTitle: String,
    val phoneNumber: String,
    val analysis: SpamMlAnalysisResult,
    val contactName: String?
)

@Composable
private fun HomeSearchPillBar(
    isRefreshing: Boolean,
    onOpenSearch: () -> Unit,
    onRefresh: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(CircleShape)
            .clickable(onClick = onOpenSearch)
            .testTag("contacts_search_input")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = stringResource(R.string.home_search_contacts_hint),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onRefresh,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("refresh_call_history_button")
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(19.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.call_history_refresh_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        border = if (selected) {
            null
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        },
        modifier = modifier.heightIn(min = 36.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun NumberSearchResultCard(
    searchedNumber: String,
    matchedContact: DeviceContactEntry?,
    blockedRule: BlockedPrefixEntity?,
    mlAnalysis: SpamMlAnalysisResult,
    onOpenDetails: () -> Unit,
    onInspectMlScore: () -> Unit,
    onCall: () -> Unit,
    onBlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBlocked = blockedRule != null
    OutlinedCard(
        onClick = onOpenDetails,
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_number_search_result_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isBlocked) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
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
                        .background(
                            if (isBlocked) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isBlocked) {
                            Icons.Rounded.GppBad
                        } else {
                            Icons.Rounded.VerifiedUser
                        },
                        contentDescription = null,
                        tint = if (isBlocked) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = searchedNumber,
                        style = PrefixMonoStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (matchedContact != null) {
                            stringResource(
                                R.string.home_search_saved_contact_match,
                                matchedContact.displayName
                            )
                        } else {
                            stringResource(R.string.home_search_unsaved_number)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpamProbabilityBadge(
                    probabilityPercent = mlAnalysis.probabilityPercent,
                    riskTier = mlAnalysis.riskTier,
                    onClick = onInspectMlScore,
                    modifier = Modifier.testTag("home_number_search_spam_badge")
                )

                if (blockedRule != null) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = stringResource(
                                R.string.home_search_blocked_rule_match,
                                blockedRule.prefixString
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onCall,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("home_number_search_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = null,
                        tint = ShieldActiveEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.home_search_btn_call))
                }

                OutlinedButton(
                    onClick = onBlock,
                    shape = CircleShape,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("home_number_search_block_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Block,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.home_search_btn_block))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableCallLogItem(
    entry: DeviceCallLogEntry,
    matchedContact: DeviceContactEntry?,
    nowMillis: Long,
    shape: RoundedCornerShape,
    mlAnalysis: SpamMlAnalysisResult?,
    carrierTreatment: TreatedCallBadgeInfo?,
    onOpenDetails: () -> Unit,
    onInspectMlScore: () -> Unit,
    onCallBack: () -> Unit,
    onSwipeBlock: () -> Unit,
    onSwipeDelete: () -> Boolean,
    modifier: Modifier = Modifier
) {
    val currentOnSwipeBlock by rememberUpdatedState(onSwipeBlock)
    val currentOnSwipeDelete by rememberUpdatedState(onSwipeDelete)
    val canBlock = entry.number.isNotBlank()

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { targetValue ->
            when (targetValue) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (canBlock) {
                        currentOnSwipeBlock()
                    }
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    currentOnSwipeDelete()
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = canBlock,
        enableDismissFromEndToStart = true,
        modifier = modifier
            .fillMaxWidth()
            .testTag("swipeable_call_row_${entry.id}"),
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val isBlockSwipe = direction == SwipeToDismissBoxValue.StartToEnd
            val isDeleteSwipe = direction == SwipeToDismissBoxValue.EndToStart

            val bgColor = when {
                isBlockSwipe -> ShieldWarningAmber.copy(alpha = 0.22f)
                isDeleteSwipe -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
            }
            val contentColor = when {
                isBlockSwipe -> MaterialTheme.colorScheme.error
                isDeleteSwipe -> MaterialTheme.colorScheme.onError
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (isBlockSwipe) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                if (isBlockSwipe) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Block,
                            contentDescription = stringResource(R.string.call_history_swipe_action_block),
                            tint = contentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.call_history_swipe_action_block),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = contentColor
                        )
                    }
                } else if (isDeleteSwipe) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.call_history_swipe_action_delete),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = contentColor
                        )
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.call_history_swipe_action_delete),
                            tint = contentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    ) {
        DeviceCallLogRow(
            entry = entry,
            matchedContact = matchedContact,
            nowMillis = nowMillis,
            shape = shape,
            mlAnalysis = mlAnalysis,
            carrierTreatment = carrierTreatment,
            onOpenDetails = onOpenDetails,
            onInspectMlScore = onInspectMlScore,
            onCallBack = onCallBack
        )
    }
}

@Composable
private fun DeviceCallLogRow(
    entry: DeviceCallLogEntry,
    matchedContact: DeviceContactEntry?,
    nowMillis: Long,
    shape: RoundedCornerShape,
    mlAnalysis: SpamMlAnalysisResult?,
    carrierTreatment: TreatedCallBadgeInfo?,
    onOpenDetails: () -> Unit,
    onInspectMlScore: () -> Unit,
    onCallBack: () -> Unit
) {
    val isMissedOrRejected = entry.type == DeviceCallType.MISSED || entry.type == DeviceCallType.REJECTED
    val typeIcon = when (entry.type) {
        DeviceCallType.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
        DeviceCallType.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
        DeviceCallType.MISSED -> Icons.AutoMirrored.Rounded.CallMissed
        DeviceCallType.REJECTED -> Icons.Rounded.PhoneDisabled
    }
    val typeTint = if (isMissedOrRejected) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val resolvedName = entry.cachedName ?: matchedContact?.displayName
    val isSavedContact = resolvedName != null
    val displayTitle = resolvedName ?: entry.number.ifBlank {
        stringResource(R.string.call_unknown_number)
    }
    val photoUri = entry.cachedPhotoUri ?: matchedContact?.photoThumbnailUri
    val numberTypeLabel = matchedContact?.phoneTypeLabel
        ?: entry.cachedNumberLabel
        ?: stringResource(
            if (isSavedContact) R.string.keypad_contact_mobile_label else R.string.call_history_label_unsaved
        )
    val relativeTime = remember(entry.dateMillis, nowMillis) {
        CallTimestampFormatter.formatRecentCallTime(entry.dateMillis, nowMillis)
    }

    val spamBadgeAnalysis = mlAnalysis?.takeIf {
        it.riskTier == SpamRiskTier.HIGH || it.riskTier == SpamRiskTier.CRITICAL
    }

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onOpenDetails)
            .testTag("device_call_row_${entry.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ContactAvatar(
                displayName = displayTitle,
                photoUri = photoUri,
                isSavedContact = isSavedContact,
                size = 44.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = if (isMissedOrRejected) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = typeIcon,
                        contentDescription = null,
                        tint = typeTint,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "$numberTypeLabel • $relativeTime",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!entry.simCarrierName.isNullOrBlank()) {
                    Text(
                        text = entry.simCarrierName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.2.sp
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("call_row_sim_badge_${entry.id}")
                    )
                }

                if (carrierTreatment != null || spamBadgeAnalysis != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (carrierTreatment != null) {
                            HomeCarrierTreatmentBadge(
                                treatment = carrierTreatment,
                                modifier = Modifier.testTag("call_row_carrier_treatment_${entry.id}")
                            )
                        }
                        if (spamBadgeAnalysis != null) {
                            SpamProbabilityBadge(
                                probabilityPercent = spamBadgeAnalysis.probabilityPercent,
                                riskTier = spamBadgeAnalysis.riskTier,
                                onClick = onInspectMlScore,
                                modifier = Modifier.testTag("call_row_spam_badge_${entry.id}")
                            )
                        }
                    }
                }
            }

            if (entry.number.isNotBlank()) {
                IconButton(
                    onClick = onCallBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("call_row_call_${entry.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Call,
                        contentDescription = stringResource(
                            R.string.dialer_cd_call_number,
                            entry.number
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeCarrierTreatmentBadge(
    treatment: TreatedCallBadgeInfo,
    modifier: Modifier = Modifier
) {
    val isSilenced = treatment.isSilenced
    val bgColor = if (isSilenced) {
        ShieldWarningAmber.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val fgColor = if (isSilenced) {
        ShieldWarningAmber
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }
    val icon = if (isSilenced) Icons.Rounded.NotificationsOff else Icons.Rounded.GppBad
    val text = stringResource(
        if (isSilenced) {
            R.string.home_badge_carrier_spam_silenced
        } else {
            R.string.home_badge_carrier_spam_blocked
        }
    )

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = fgColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CallLogPermissionCard(onGrantPermission: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("call_log_permission_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = stringResource(R.string.call_history_permission_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.call_history_permission_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onGrantPermission,
                shape = CircleShape,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("grant_call_log_button")
            ) {
                Text(text = stringResource(R.string.call_history_grant_permission))
            }
        }
    }
}

@Composable
private fun EmptyDeviceCallHistoryCard() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("empty_device_call_history"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = stringResource(R.string.call_history_empty_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.call_history_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Pure filter matching device call logs by call-type filter (All, Missed, Contacts, Non-spam,
 * Incoming, Outgoing) and anywhere-substring search query across names and phone numbers.
 */
internal fun filterDeviceCallLogs(
    logs: List<DeviceCallLogEntry>,
    filter: CallHistoryFilter,
    searchQuery: String,
    savedContactNormalizedNumbers: Set<String> = emptySet(),
    carrierTreatments: Map<Long, TreatedCallBadgeInfo> = emptyMap(),
    mlScores: Map<Long, SpamMlAnalysisResult> = emptyMap()
): List<DeviceCallLogEntry> {
    val typeFiltered = when (filter) {
        CallHistoryFilter.ALL -> logs
        CallHistoryFilter.MISSED -> logs.filter {
            it.type == DeviceCallType.MISSED || it.type == DeviceCallType.REJECTED
        }
        CallHistoryFilter.CONTACTS -> logs.filter { entry ->
            if (!entry.cachedName.isNullOrBlank()) {
                true
            } else {
                val normalized = PhoneNumberMatcher.normalize(entry.number)
                    .ifBlank { entry.number.trim() }
                normalized.isNotEmpty() && normalized in savedContactNormalizedNumbers
            }
        }
        CallHistoryFilter.NON_SPAM -> logs.filter { entry ->
            val riskTier = mlScores[entry.id]?.riskTier
            val isHighSpamRisk = riskTier == SpamRiskTier.HIGH || riskTier == SpamRiskTier.CRITICAL
            val isCarrierSpam = carrierTreatments[entry.id] != null
            !isCarrierSpam && !isHighSpamRisk && entry.type != DeviceCallType.REJECTED
        }
        CallHistoryFilter.INCOMING -> logs.filter { it.type == DeviceCallType.INCOMING }
        CallHistoryFilter.OUTGOING -> logs.filter { it.type == DeviceCallType.OUTGOING }
    }

    val trimmedQuery = searchQuery.trim()
    if (trimmedQuery.isEmpty()) return typeFiltered

    return typeFiltered.filter { entry ->
        val matchesName = entry.cachedName?.let { name ->
            SubstringSearchEngine.findTextMatches(name, trimmedQuery).isMatch
        } == true
        val matchesNumber = SubstringSearchEngine.findPhoneNumberMatch(entry.number, trimmedQuery).isMatch
        matchesName || matchesNumber
    }
}

private val INITIALS_WHITESPACE_REGEX = Regex("\\s+")

internal fun extractInitials(name: String): String {
    val parts = name.trim().split(INITIALS_WHITESPACE_REGEX).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "#"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts[0].first()}${parts[1].first()}".uppercase()
    }
}

internal fun launchPhoneCall(
    context: Context,
    phoneNumber: String,
    useDirectCall: Boolean,
    onShowMessage: (String) -> Unit
) {
    val action = if (useDirectCall) Intent.ACTION_CALL else Intent.ACTION_DIAL
    val intent = Intent(action, Uri.parse("tel:${Uri.encode(phoneNumber)}")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
        if (!useDirectCall) {
            onShowMessage(context.getString(R.string.dialer_opening_system_dialer, phoneNumber))
        }
    } catch (_: SecurityException) {
        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(phoneNumber)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(dialIntent)
        } catch (_: ActivityNotFoundException) {
            onShowMessage(context.getString(R.string.dialer_no_phone_app))
        }
    } catch (_: ActivityNotFoundException) {
        onShowMessage(context.getString(R.string.dialer_no_phone_app))
    }
}
