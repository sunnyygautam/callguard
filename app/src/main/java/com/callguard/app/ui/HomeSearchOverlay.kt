package com.callguard.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callguard.app.R
import com.callguard.app.data.local.BlockedPrefixEntity
import com.callguard.app.data.repository.DeviceContactEntry
import com.callguard.app.ml.SpamMlAnalysisResult
import com.callguard.app.telecom.PhoneNumberMatcher

/**
 * Full-screen Google Phone–style Search & "All contacts" browser matching the attached search
 * screenshot: top bar with back arrow, borderless search text input, clear button, hairline
 * divider, accent "All contacts" header, and segmented rounded white contact cards.
 */
@Composable
internal fun HomeSearchOverlay(
    query: String,
    autoFocus: Boolean,
    showFavouriteToggles: Boolean,
    contactsToDisplay: List<DeviceContactEntry>,
    pinnedFavouriteNumbers: Set<String>,
    isSearchingContacts: Boolean,
    hasContactsPermission: Boolean,
    searchedNumberAnalysis: SpamMlAnalysisResult?,
    searchedNumberBlockedRule: BlockedPrefixEntity?,
    onQueryChanged: (String) -> Unit,
    onClose: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onOpenContactDetails: (DeviceContactEntry) -> Unit,
    onOpenNumberDetails: (String, String?) -> Unit,
    onInspectNumberMl: (String, String?, SpamMlAnalysisResult) -> Unit,
    onCallNumber: (String) -> Unit,
    onBlockNumber: (String, String?) -> Unit,
    onToggleFavourite: (DeviceContactEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            focusRequester.requestFocus()
        }
    }

    val isQueryActive = query.isNotBlank()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .testTag("home_search_overlay"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top borderless search bar with Back arrow and Clear button
        Row(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("home_search_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_navigate_back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChanged,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { innerTextField ->
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.home_search_contacts_hint),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Normal
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("contacts_search_input")
                )
            }

            if (isQueryActive) {
                IconButton(
                    onClick = { onQueryChanged("") },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("contacts_search_clear")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_clear_input),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
            thickness = 1.dp
        )

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .testTag("home_search_results_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (isQueryActive && searchedNumberAnalysis != null) {
                val trimmedNumber = query.trim()
                val matchedContact = contactsToDisplay.firstOrNull {
                    PhoneNumberMatcher.normalize(it.phoneNumber) ==
                        PhoneNumberMatcher.normalize(trimmedNumber)
                } ?: contactsToDisplay.firstOrNull()

                item(key = "overlay_number_lookup_card") {
                    Box(modifier = Modifier.padding(bottom = 12.dp)) {
                        NumberSearchResultCard(
                            searchedNumber = trimmedNumber,
                            matchedContact = matchedContact,
                            blockedRule = searchedNumberBlockedRule,
                            mlAnalysis = searchedNumberAnalysis,
                            onOpenDetails = {
                                onOpenNumberDetails(trimmedNumber, matchedContact?.displayName)
                            },
                            onInspectMlScore = {
                                onInspectNumberMl(
                                    trimmedNumber,
                                    matchedContact?.displayName,
                                    searchedNumberAnalysis
                                )
                            },
                            onCall = { onCallNumber(trimmedNumber) },
                            onBlock = { onBlockNumber(trimmedNumber, matchedContact?.displayName) }
                        )
                    }
                }
            }

            item(key = "overlay_all_contacts_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.keypad_all_contacts_header),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (isSearchingContacts) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
            }

            if (!hasContactsPermission) {
                item(key = "overlay_contacts_permission_card") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.contacts_permission_title),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onRequestContactsPermission,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("grant_contacts_button")
                            ) {
                                Text(text = stringResource(R.string.backup_btn_allow_contacts))
                            }
                        }
                    }
                }
            } else if (contactsToDisplay.isEmpty() && !isSearchingContacts) {
                item(key = "overlay_contacts_empty") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isQueryActive) {
                                stringResource(R.string.contacts_search_empty_body, query)
                            } else {
                                stringResource(R.string.home_all_contacts_empty)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp)
                        )
                    }
                }
            } else {
                val totalCount = contactsToDisplay.size
                itemsIndexed(
                    items = contactsToDisplay,
                    key = { _, contact -> "search_contact_${contact.id}_${contact.normalizedNumber}" }
                ) { index, contact ->
                    val normalizedKey = contact.normalizedNumber.ifBlank { contact.phoneNumber }
                    val isFavourite = contact.isStarred || normalizedKey in pinnedFavouriteNumbers

                    SearchContactSegmentedRow(
                        contact = contact,
                        searchQuery = query,
                        shape = segmentedItemShape(index, totalCount),
                        showFavouriteToggle = showFavouriteToggles,
                        isFavourite = isFavourite,
                        onOpenDetails = { onOpenContactDetails(contact) },
                        onToggleFavourite = { onToggleFavourite(contact) },
                        onCall = { onCallNumber(contact.phoneNumber) },
                        modifier = Modifier.animateItem()
                    )
                }
            }

            item(key = "overlay_bottom_spacer") {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SearchContactSegmentedRow(
    contact: DeviceContactEntry,
    searchQuery: String,
    shape: RoundedCornerShape,
    showFavouriteToggle: Boolean,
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
            .testTag("contact_row_${contact.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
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
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (showFavouriteToggle) {
                IconButton(
                    onClick = onToggleFavourite,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("contact_favourite_${contact.id}")
                ) {
                    Icon(
                        imageVector = if (isFavourite) {
                            Icons.Rounded.Star
                        } else {
                            Icons.Rounded.StarOutline
                        },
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
            }

            IconButton(
                onClick = onCall,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("contact_call_${contact.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Call,
                    contentDescription = stringResource(
                        R.string.dialer_cd_call_number,
                        contact.displayName
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
