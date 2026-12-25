package com.callguard.app.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.callguard.app.R
import com.callguard.app.data.local.BlockedPrefixEntity
import com.callguard.app.data.repository.DeviceCallLogEntry
import com.callguard.app.data.repository.DeviceContactEntry
import kotlinx.coroutines.launch

/**
 * Filter choices shown at the top of the Phone by Google–style Contacts tab.
 */
internal enum class ContactsTabFilter {
    ALL,
    FAVOURITES
}

/**
 * Pure JVM-testable grouping result for alphabetical contact sections.
 */
internal data class ContactAlphaSection(
    val letter: String,
    val contacts: List<DeviceContactEntry>
)

/**
 * Pure JVM-testable helper organizing saved contacts into Favourites and alphabetical A–Z / #
 * sections matching the Phone by Google Contacts tab.
 */
internal object ContactsAlphabetGrouper {

    fun isFavourite(
        contact: DeviceContactEntry,
        pinnedFavouriteNumbers: Set<String>
    ): Boolean {
        val key = contact.normalizedNumber.ifBlank { contact.phoneNumber }
        return contact.isStarred || (key.isNotEmpty() && key in pinnedFavouriteNumbers)
    }

    fun filterContacts(
        contacts: List<DeviceContactEntry>,
        filter: ContactsTabFilter,
        query: String,
        pinnedFavouriteNumbers: Set<String>
    ): List<DeviceContactEntry> {
        val byFilter = when (filter) {
            ContactsTabFilter.ALL -> contacts
            ContactsTabFilter.FAVOURITES -> contacts.filter {
                isFavourite(it, pinnedFavouriteNumbers)
            }
        }
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return byFilter
        return byFilter.filter { contact ->
            SubstringSearchEngine.matchesContact(
                displayName = contact.displayName,
                phoneNumber = contact.phoneNumber,
                query = trimmed
            )
        }
    }

    fun sectionLetterFor(displayName: String): String {
        val firstChar = displayName.trim().firstOrNull() ?: return "#"
        return if (firstChar.isLetter()) firstChar.uppercaseChar().toString() else "#"
    }

    fun groupAlphabetically(
        contacts: List<DeviceContactEntry>
    ): List<ContactAlphaSection> {
        if (contacts.isEmpty()) return emptyList()
        val grouped = LinkedHashMap<String, MutableList<DeviceContactEntry>>()
        for (contact in contacts) {
            val letter = sectionLetterFor(contact.displayName)
            grouped.getOrPut(letter) { mutableListOf() }.add(contact)
        }
        val sortedKeys = grouped.keys.sortedWith(
            compareBy<String> { it == "#" }.thenBy { it }
        )
        return sortedKeys.map { letter ->
            ContactAlphaSection(
                letter = letter,
                contacts = grouped.getValue(letter).sortedBy { it.displayName.lowercase() }
            )
        }
    }
}

/**
 * Dedicated **Contacts** tab inspired by **Phone by Google**:
 * - Rounded pill search bar with instant name & number substring highlighting
 * - Filter pills (`All`, `Favourites`)
 * - Quick `Create new contact` row + floating `+` button
 * - Favourites section at the top when browsing `All`
 * - Alphabetical `A–Z` / `#` segmented card sections with a compact right-edge letter jump rail
 * - 1-tap Star toggle, Call button, and full `ContactDetailScreen` drill-down
 */
@Composable
internal fun ContactsTabScreen(
    uiState: CallGuardUiState,
    onRefreshContacts: () -> Unit,
    onOpenContactDetail: (DeviceContactEntry) -> Unit,
    onCloseContactDetail: () -> Unit,
    onToggleFavourite: (String) -> Unit,
    onBlockNumber: (String, String?) -> Unit,
    onUnblockRule: (BlockedPrefixEntity) -> Unit,
    onDeleteCallHistoryEntry: (DeviceCallLogEntry, Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(ContactsTabFilter.ALL) }
    var pendingCallNumber by remember { mutableStateOf<String?>(null) }
    var pendingDeleteCallEntry by remember { mutableStateOf<DeviceCallLogEntry?>(null) }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onRefreshContacts()
        } else {
            onShowMessage(context.getString(R.string.contacts_tab_permission_body))
        }
    }

    val callPhonePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val numberToCall = pendingCallNumber
        pendingCallNumber = null
        if (!numberToCall.isNullOrBlank()) {
            launchPhoneCall(
                context = context,
                phoneNumber = numberToCall,
                useDirectCall = granted,
                onShowMessage = onShowMessage
            )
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

    val writeCallLogPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        val entryToDelete = pendingDeleteCallEntry
        pendingDeleteCallEntry = null
        if (entryToDelete != null) {
            onDeleteCallHistoryEntry(entryToDelete, isGranted)
        }
    }

    fun requestDeleteCallHistoryEntry(entry: DeviceCallLogEntry) {
        val hasWriteCallLog = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        if (hasWriteCallLog) {
            onDeleteCallHistoryEntry(entry, true)
        } else {
            pendingDeleteCallEntry = entry
            writeCallLogPermissionLauncher.launch(Manifest.permission.WRITE_CALL_LOG)
        }
    }

    fun launchCreateNewContact() {
        openCreateContactScreen(context, onShowMessage)
    }

    val selectedDetail = uiState.selectedContactDetail
    if (selectedDetail != null) {
        ContactDetailScreen(
            detailState = selectedDetail,
            onBack = onCloseContactDetail,
            onCallNumber = ::initiateCall,
            onBlockNumber = onBlockNumber,
            onUnblockRule = onUnblockRule,
            onDeleteCallEntry = ::requestDeleteCallHistoryEntry,
            onShowMessage = onShowMessage,
            modifier = modifier
        )
        return
    }

    val pinnedNumbers = uiState.spamBlockerSettings.pinnedFavouriteNumbers
    val isSearching = searchQuery.isNotBlank()

    val favouriteContacts = remember(uiState.deviceContacts, pinnedNumbers) {
        uiState.deviceContacts.filter {
            ContactsAlphabetGrouper.isFavourite(it, pinnedNumbers)
        }
    }

    val filteredContacts = remember(
        uiState.deviceContacts,
        selectedFilter,
        searchQuery,
        pinnedNumbers
    ) {
        ContactsAlphabetGrouper.filterContacts(
            contacts = uiState.deviceContacts,
            filter = selectedFilter,
            query = searchQuery,
            pinnedFavouriteNumbers = pinnedNumbers
        )
    }

    val alphaSections = remember(filteredContacts, isSearching, selectedFilter) {
        if (isSearching || selectedFilter == ContactsTabFilter.FAVOURITES) {
            emptyList()
        } else {
            ContactsAlphabetGrouper.groupAlphabetically(filteredContacts)
        }
    }

    // Track exact LazyColumn item index for each alphabetical section header so the jump rail scrolls accurately.
    val letterToListIndex = remember(alphaSections, favouriteContacts, selectedFilter, isSearching) {
        val map = LinkedHashMap<String, Int>()
        var index = 0
        // 0: search bar, 1: filter chips, 2: create contact row
        index += 3
        if (!isSearching && selectedFilter == ContactsTabFilter.ALL && favouriteContacts.isNotEmpty()) {
            // header + favourite rows
            index += 1 + favouriteContacts.size
        }
        for (section in alphaSections) {
            map[section.letter] = index
            // header + rows in this section
            index += 1 + section.contacts.size
        }
        map
    }

    val showJumpRail = uiState.hasContactsPermission &&
        !isSearching &&
        selectedFilter == ContactsTabFilter.ALL &&
        alphaSections.size >= 4 &&
        uiState.deviceContacts.size >= 10

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .testTag("contacts_tab_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("contacts_tab_lazy_column"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = if (showJumpRail) 34.dp else 16.dp,
                    top = 12.dp,
                    bottom = 92.dp
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // 0. Google Phone–style Pill Search Bar
                item(key = "contacts_tab_search_bar") {
                    ContactsTabSearchBar(
                        query = searchQuery,
                        isRefreshing = uiState.isLoadingContacts,
                        onQueryChanged = { searchQuery = it },
                        onRefresh = onRefreshContacts,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                // 1. Compact Filter Chips (All / Favourites)
                item(key = "contacts_tab_filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ContactsTabFilterChip(
                            label = stringResource(R.string.contacts_tab_filter_all),
                            count = uiState.deviceContacts.size,
                            selected = selectedFilter == ContactsTabFilter.ALL,
                            onClick = { selectedFilter = ContactsTabFilter.ALL },
                            modifier = Modifier.testTag("contacts_filter_all")
                        )
                        ContactsTabFilterChip(
                            label = stringResource(R.string.contacts_tab_filter_favourites),
                            count = favouriteContacts.size,
                            selected = selectedFilter == ContactsTabFilter.FAVOURITES,
                            onClick = { selectedFilter = ContactsTabFilter.FAVOURITES },
                            modifier = Modifier.testTag("contacts_filter_favourites")
                        )
                    }
                }

                // 2. Quick "Create new contact" action row (matching Phone by Google)
                item(key = "contacts_tab_create_row") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(role = Role.Button, onClick = ::launchCreateNewContact)
                            .testTag("contacts_create_new_row")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PersonAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.contacts_tab_create_new),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                when {
                    !uiState.hasContactsPermission -> {
                        item(key = "contacts_tab_permission_card") {
                            ContactsPermissionPromptCard(
                                onGrantPermission = {
                                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                },
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }

                    uiState.isLoadingContacts && uiState.deviceContacts.isEmpty() -> {
                        item(key = "contacts_tab_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    filteredContacts.isEmpty() -> {
                        item(key = "contacts_tab_empty") {
                            val isFavouritesEmpty = selectedFilter == ContactsTabFilter.FAVOURITES && !isSearching
                            ContactsTabEmptyCard(
                                title = stringResource(
                                    if (isFavouritesEmpty) {
                                        R.string.contacts_tab_empty_favourites_title
                                    } else {
                                        R.string.contacts_tab_empty_title
                                    }
                                ),
                                body = if (isSearching) {
                                    stringResource(R.string.contacts_search_empty_body, searchQuery)
                                } else if (isFavouritesEmpty) {
                                    stringResource(R.string.contacts_tab_empty_favourites_body)
                                } else {
                                    stringResource(R.string.contacts_tab_empty_body)
                                },
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }

                    isSearching || selectedFilter == ContactsTabFilter.FAVOURITES -> {
                        item(key = "contacts_tab_flat_header") {
                            Text(
                                text = if (isSearching) {
                                    stringResource(
                                        R.string.contacts_tab_section_search_results,
                                        filteredContacts.size
                                    )
                                } else {
                                    stringResource(R.string.contacts_tab_section_favourites)
                                },
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 6.dp)
                            )
                        }

                        itemsIndexed(
                            items = filteredContacts,
                            key = { _, contact -> "ctab_flat_${contact.id}_${contact.normalizedNumber}" }
                        ) { index, contact ->
                            val isFav = ContactsAlphabetGrouper.isFavourite(contact, pinnedNumbers)
                            ContactsTabRow(
                                contact = contact,
                                searchQuery = searchQuery,
                                shape = segmentedItemShape(index, filteredContacts.size),
                                isFavourite = isFav,
                                onOpenDetails = { onOpenContactDetail(contact) },
                                onToggleFavourite = { onToggleFavourite(contact.phoneNumber) },
                                onCall = { initiateCall(contact.phoneNumber) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    else -> {
                        // Favourites section pinned cleanly at top
                        if (favouriteContacts.isNotEmpty()) {
                            item(key = "contacts_tab_fav_header") {
                                Row(
                                    modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.contacts_tab_section_favourites),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            itemsIndexed(
                                items = favouriteContacts,
                                key = { _, contact -> "ctab_fav_${contact.id}_${contact.normalizedNumber}" }
                            ) { index, contact ->
                                ContactsTabRow(
                                    contact = contact,
                                    searchQuery = "",
                                    shape = segmentedItemShape(index, favouriteContacts.size),
                                    isFavourite = true,
                                    onOpenDetails = { onOpenContactDetail(contact) },
                                    onToggleFavourite = { onToggleFavourite(contact.phoneNumber) },
                                    onCall = { initiateCall(contact.phoneNumber) },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }

                        // Alphabetical A–Z / # sections
                        alphaSections.forEach { section ->
                            item(key = "contacts_tab_section_${section.letter}") {
                                Text(
                                    text = section.letter,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(start = 10.dp, top = 14.dp, bottom = 6.dp)
                                        .testTag("contacts_section_${section.letter}")
                                )
                            }
                            itemsIndexed(
                                items = section.contacts,
                                key = { _, contact -> "ctab_${section.letter}_${contact.id}_${contact.normalizedNumber}" }
                            ) { index, contact ->
                                val isFav = ContactsAlphabetGrouper.isFavourite(contact, pinnedNumbers)
                                ContactsTabRow(
                                    contact = contact,
                                    searchQuery = "",
                                    shape = segmentedItemShape(index, section.contacts.size),
                                    isFavourite = isFav,
                                    onOpenDetails = { onOpenContactDetail(contact) },
                                    onToggleFavourite = { onToggleFavourite(contact.phoneNumber) },
                                    onCall = { initiateCall(contact.phoneNumber) },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }
                }
            }

            // Compact right-edge alphabetical fast-jump rail
            AnimatedVisibility(
                visible = showJumpRail,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 2.dp, top = 96.dp, bottom = 92.dp)
            ) {
                ContactsAlphabetJumpRail(
                    letters = alphaSections.map { it.letter },
                    onLetterClick = { letter ->
                        val targetIndex = letterToListIndex[letter] ?: return@ContactsAlphabetJumpRail
                        coroutineScope.launch {
                            listState.animateScrollToItem(targetIndex)
                        }
                    }
                )
            }

            // Floating Action Button to create a new contact
            FloatingActionButton(
                onClick = ::launchCreateNewContact,
                shape = RoundedCornerShape(18.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = if (showJumpRail) 28.dp else 18.dp, bottom = 18.dp)
                    .testTag("contacts_fab_add")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.contacts_tab_create_new_cd),
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun ContactsTabSearchBar(
    query: String,
    isRefreshing: Boolean,
    onQueryChanged: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("contacts_tab_search_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChanged,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { innerTextField ->
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.contacts_tab_search_hint),
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contacts_tab_search_input")
                )
            }

            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChanged("") },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("contacts_tab_search_clear")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_clear_input),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("contacts_tab_refresh")
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.contacts_tab_refresh_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactsTabFilterChip(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val fgColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = fgColor,
                maxLines = 1,
                softWrap = false
            )
            if (count > 0) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = fgColor.copy(alpha = 0.8f),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun ContactsTabRow(
    contact: DeviceContactEntry,
    searchQuery: String,
    shape: RoundedCornerShape,
    isFavourite: Boolean,
    onOpenDetails: () -> Unit,
    onToggleFavourite: () -> Unit,
    onCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val highlightColor = MaterialTheme.colorScheme.primary
    val highlightedName = remember(contact.displayName, searchQuery, highlightColor) {
        if (searchQuery.isBlank()) {
            AnnotatedString(contact.displayName)
        } else {
            val match = SubstringSearchEngine.findTextMatches(contact.displayName, searchQuery)
            SubstringSearchEngine.buildHighlightedText(
                text = contact.displayName,
                ranges = match.ranges,
                highlightColor = highlightColor,
                highlightBackground = Color.Transparent
            )
        }
    }
    val subtitleAnnotated = remember(
        contact.phoneTypeLabel,
        contact.phoneNumber,
        searchQuery,
        highlightColor
    ) {
        buildAnnotatedString {
            val labelPrefix = "${contact.phoneTypeLabel} "
            append(labelPrefix)
            addStyle(SpanStyle(fontWeight = FontWeight.Normal), 0, labelPrefix.length)
            if (searchQuery.isBlank()) {
                append(contact.phoneNumber)
            } else {
                val match = SubstringSearchEngine.findPhoneNumberMatch(contact.phoneNumber, searchQuery)
                append(
                    SubstringSearchEngine.buildHighlightedText(
                        text = contact.phoneNumber,
                        ranges = match.ranges,
                        highlightColor = highlightColor,
                        highlightBackground = Color.Transparent
                    )
                )
            }
        }
    }

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onOpenDetails)
            .testTag("contacts_tab_row_${contact.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ContactAvatar(
                displayName = contact.displayName,
                photoUri = contact.photoThumbnailUri,
                isSavedContact = true,
                size = 44.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = highlightedName,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleAnnotated,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onToggleFavourite,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("contacts_tab_star_${contact.id}")
            ) {
                Icon(
                    imageVector = if (isFavourite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = stringResource(
                        if (isFavourite) {
                            R.string.home_cd_remove_favourite
                        } else {
                            R.string.home_cd_add_favourite
                        }
                    ),
                    tint = if (isFavourite) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(21.dp)
                )
            }

            IconButton(
                onClick = onCall,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("contacts_tab_call_${contact.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Call,
                    contentDescription = stringResource(
                        R.string.dialer_cd_call_number,
                        contact.displayName
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
private fun ContactsAlphabetJumpRail(
    letters: List<String>,
    onLetterClick: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(28.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        letters.forEach { letter ->
            val jumpCd = stringResource(R.string.contacts_tab_jump_to_letter_cd, letter)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onLetterClick(letter) }
                    .semantics { contentDescription = jumpCd }
                    .padding(vertical = 3.dp)
                    .testTag("contacts_jump_$letter"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = letter,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun ContactsPermissionPromptCard(
    onGrantPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("contacts_tab_permission_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Contacts,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = stringResource(R.string.contacts_tab_permission_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.contacts_tab_permission_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            Button(
                onClick = onGrantPermission,
                shape = CircleShape,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("contacts_tab_grant_permission")
            ) {
                Text(text = stringResource(R.string.contacts_tab_grant_permission))
            }
        }
    }
}

@Composable
private fun ContactsTabEmptyCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("contacts_tab_empty_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Contacts,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun openCreateContactScreen(
    context: Context,
    onShowMessage: (String) -> Unit
) {
    val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
        type = ContactsContract.RawContacts.CONTENT_TYPE
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onShowMessage(context.getString(R.string.contacts_tab_no_contacts_app))
    }
}
