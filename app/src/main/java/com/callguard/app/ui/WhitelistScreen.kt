package com.callguard.app.ui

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.ContactPhone
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callguard.app.R
import com.callguard.app.data.local.WhitelistEntryType
import com.callguard.app.data.local.WhitelistedCallerEntity
import com.callguard.app.data.repository.DeviceContactEntry
import com.callguard.app.data.repository.WhitelistTrustMode
import com.callguard.app.ui.theme.PrefixMonoStyle
import com.callguard.app.ui.theme.ShieldActiveEmerald
import com.callguard.app.ui.theme.ShieldWarningAmber

private enum class WhitelistFilter {
    ALL,
    VERIFIED_CONTACTS,
    ATTESTED_BUSINESSES
}

/**
 * Navigation card displayed on the Shield tab summarizing the Transactional Caller Whitelist
 * and its active verification mode, opening [WhitelistScreen].
 */
@Composable
internal fun WhitelistNavigationCard(
    totalCount: Int,
    activeCount: Int,
    verifiedContactCount: Int,
    attestedBusinessCount: Int,
    trustMode: WhitelistTrustMode,
    onOpenWhitelist: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(role = Role.Button, onClick = onOpenWhitelist)
            .testTag("open_whitelist_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(ShieldActiveEmerald.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = ShieldActiveEmerald,
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.whitelist_nav_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ShieldActiveEmerald.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = stringResource(R.string.whitelist_nav_active_badge, activeCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = ShieldActiveEmerald,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = if (totalCount == 0) {
                        stringResource(R.string.whitelist_nav_subtitle)
                    } else {
                        stringResource(
                            R.string.whitelist_nav_counts_summary,
                            verifiedContactCount,
                            attestedBusinessCount
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = if (trustMode == WhitelistTrustMode.VERIFIED_CONTACT_ONLY) {
                            stringResource(R.string.whitelist_nav_mode_verified_only)
                        } else {
                            stringResource(R.string.whitelist_nav_mode_with_business)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Full management screen for whitelisting legitimate transactional callers after a CLI or
 * campaign change, either by Verified Contact Only or also by Network-Attested Business Identity.
 */
@Composable
internal fun WhitelistScreen(
    uiState: CallGuardUiState,
    onBack: () -> Unit,
    onSelectTrustMode: (WhitelistTrustMode) -> Unit,
    onSelectEntryType: (String) -> Unit,
    onNameInputChanged: (String) -> Unit,
    onNumberInputChanged: (String) -> Unit,
    onNotesInputChanged: (String) -> Unit,
    onPickContact: (DeviceContactEntry) -> Unit,
    onAddClick: () -> Unit,
    onToggleEntryActive: (WhitelistedCallerEntity, Boolean) -> Unit,
    onDeleteEntry: (WhitelistedCallerEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val focusManager = LocalFocusManager.current
    var selectedFilter by remember { mutableStateOf(WhitelistFilter.ALL) }
    var showContactPickerDialog by remember { mutableStateOf(false) }

    val trustMode = uiState.spamBlockerSettings.whitelistTrustMode
    val filteredEntries = remember(uiState.whitelistedCallers, selectedFilter) {
        when (selectedFilter) {
            WhitelistFilter.ALL -> uiState.whitelistedCallers
            WhitelistFilter.VERIFIED_CONTACTS -> uiState.whitelistedCallers.filter { it.isVerifiedContact }
            WhitelistFilter.ATTESTED_BUSINESSES -> uiState.whitelistedCallers.filter { it.isAttestedBusiness }
        }
    }

    if (showContactPickerDialog) {
        ContactPickerDialog(
            contacts = uiState.deviceContacts,
            hasContactsPermission = uiState.hasContactsPermission,
            onDismiss = { showContactPickerDialog = false },
            onSelectContact = { contact ->
                showContactPickerDialog = false
                onPickContact(contact)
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
                .testTag("whitelist_lazy_column"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar with Back button
            item(key = "whitelist_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("whitelist_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.whitelist_cd_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.whitelist_screen_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(
                                R.string.whitelist_screen_subtitle,
                                uiState.activeWhitelistCount,
                                uiState.whitelistedCallers.size
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Verification Trust Mode Selector Card
            item(key = "whitelist_trust_mode_card") {
                WhitelistTrustModeCard(
                    trustMode = trustMode,
                    onSelectTrustMode = onSelectTrustMode
                )
            }

            // Add Whitelisted Caller Form Card
            item(key = "whitelist_add_form_card") {
                AddWhitelistedCallerCard(
                    selectedEntryType = uiState.whitelistFormEntryType,
                    nameInput = uiState.whitelistFormName,
                    numberInput = uiState.whitelistFormNumber,
                    notesInput = uiState.whitelistFormNotes,
                    errorMessage = uiState.whitelistFormError,
                    trustMode = trustMode,
                    onSelectEntryType = onSelectEntryType,
                    onNameInputChanged = onNameInputChanged,
                    onNumberInputChanged = onNumberInputChanged,
                    onNotesInputChanged = onNotesInputChanged,
                    onOpenContactPicker = { showContactPickerDialog = true },
                    onEnableAttestedMode = {
                        onSelectTrustMode(WhitelistTrustMode.VERIFIED_CONTACT_AND_ATTESTED_BUSINESS)
                    },
                    onAddClick = {
                        focusManager.clearFocus()
                        onAddClick()
                    }
                )
            }

            // Filter Chips Row
            if (uiState.whitelistedCallers.isNotEmpty()) {
                item(key = "whitelist_filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedFilter == WhitelistFilter.ALL,
                            onClick = { selectedFilter = WhitelistFilter.ALL },
                            label = {
                                Text(
                                    stringResource(
                                        R.string.whitelist_filter_all,
                                        uiState.whitelistedCallers.size
                                    )
                                )
                            },
                            modifier = Modifier.testTag("whitelist_filter_all")
                        )
                        FilterChip(
                            selected = selectedFilter == WhitelistFilter.VERIFIED_CONTACTS,
                            onClick = { selectedFilter = WhitelistFilter.VERIFIED_CONTACTS },
                            label = {
                                Text(
                                    stringResource(
                                        R.string.whitelist_filter_contacts,
                                        uiState.whitelistedContactCount
                                    )
                                )
                            },
                            modifier = Modifier.testTag("whitelist_filter_contacts")
                        )
                        FilterChip(
                            selected = selectedFilter == WhitelistFilter.ATTESTED_BUSINESSES,
                            onClick = { selectedFilter = WhitelistFilter.ATTESTED_BUSINESSES },
                            label = {
                                Text(
                                    stringResource(
                                        R.string.whitelist_filter_businesses,
                                        uiState.whitelistedBusinessCount
                                    )
                                )
                            },
                            modifier = Modifier.testTag("whitelist_filter_businesses")
                        )
                    }
                }
            }

            // Saved Whitelisted Callers or Empty State
            if (filteredEntries.isEmpty()) {
                item(key = "whitelist_empty_state") {
                    EmptyWhitelistCard()
                }
            } else {
                items(
                    items = filteredEntries,
                    key = { "whitelist_${it.id}" }
                ) { entry ->
                    WhitelistedCallerRow(
                        entry = entry,
                        trustMode = trustMode,
                        onToggleActive = { isActive -> onToggleEntryActive(entry, isActive) },
                        onDelete = { onDeleteEntry(entry) },
                        modifier = Modifier.animateItem()
                    )
                }
            }

            item(key = "whitelist_bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun WhitelistTrustModeCard(
    trustMode: WhitelistTrustMode,
    onSelectTrustMode: (WhitelistTrustMode) -> Unit
) {
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whitelist_trust_mode_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.whitelist_trust_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.whitelist_trust_card_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            TrustModeOptionTile(
                title = stringResource(R.string.whitelist_mode_verified_title),
                description = stringResource(R.string.whitelist_mode_verified_desc),
                icon = Icons.Rounded.ContactPhone,
                selected = trustMode == WhitelistTrustMode.VERIFIED_CONTACT_ONLY,
                onClick = { onSelectTrustMode(WhitelistTrustMode.VERIFIED_CONTACT_ONLY) },
                modifier = Modifier.testTag("trust_mode_verified_only")
            )

            TrustModeOptionTile(
                title = stringResource(R.string.whitelist_mode_attested_title),
                description = stringResource(R.string.whitelist_mode_attested_desc),
                icon = Icons.Rounded.Verified,
                selected = trustMode == WhitelistTrustMode.VERIFIED_CONTACT_AND_ATTESTED_BUSINESS,
                onClick = {
                    onSelectTrustMode(WhitelistTrustMode.VERIFIED_CONTACT_AND_ATTESTED_BUSINESS)
                },
                modifier = Modifier.testTag("trust_mode_attested_business")
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.whitelist_security_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TrustModeOptionTile(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (selected) {
        ShieldActiveEmerald
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = if (selected) {
        ShieldActiveEmerald.copy(alpha = 0.10f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) ShieldActiveEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = if (selected) {
                    Icons.Rounded.CheckCircle
                } else {
                    Icons.Rounded.RadioButtonUnchecked
                },
                contentDescription = null,
                tint = if (selected) ShieldActiveEmerald else MaterialTheme.colorScheme.outline,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
        }
    }
}

@Composable
private fun AddWhitelistedCallerCard(
    selectedEntryType: String,
    nameInput: String,
    numberInput: String,
    notesInput: String,
    errorMessage: String?,
    trustMode: WhitelistTrustMode,
    onSelectEntryType: (String) -> Unit,
    onNameInputChanged: (String) -> Unit,
    onNumberInputChanged: (String) -> Unit,
    onNotesInputChanged: (String) -> Unit,
    onOpenContactPicker: () -> Unit,
    onEnableAttestedMode: () -> Unit,
    onAddClick: () -> Unit
) {
    val isBusinessMode = selectedEntryType == WhitelistEntryType.ATTESTED_BUSINESS

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whitelist_add_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.whitelist_add_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.whitelist_add_card_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Entry type selector: Verified Contact vs Attested Business ID
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !isBusinessMode,
                    onClick = { onSelectEntryType(WhitelistEntryType.VERIFIED_CONTACT) },
                    label = {
                        Text(
                            text = stringResource(R.string.whitelist_tab_verified_contact),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.ContactPhone,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("whitelist_type_contact_chip")
                )
                FilterChip(
                    selected = isBusinessMode,
                    onClick = { onSelectEntryType(WhitelistEntryType.ATTESTED_BUSINESS) },
                    label = {
                        Text(
                            text = stringResource(R.string.whitelist_tab_attested_business),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Business,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("whitelist_type_business_chip")
                )
            }

            if (isBusinessMode && trustMode == WhitelistTrustMode.VERIFIED_CONTACT_ONLY) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ShieldWarningAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ShieldWarningAmber.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.whitelist_attested_disabled_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedButton(
                            onClick = onEnableAttestedMode,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("whitelist_enable_attested_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.whitelist_btn_enable_attested))
                        }
                    }
                }
            }

            if (!isBusinessMode) {
                OutlinedButton(
                    onClick = onOpenContactPicker,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("whitelist_pick_contact_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Contacts,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.whitelist_btn_pick_contact))
                }
            }

            OutlinedTextField(
                value = nameInput,
                onValueChange = onNameInputChanged,
                label = {
                    Text(
                        text = if (isBusinessMode) {
                            stringResource(R.string.whitelist_business_name_label)
                        } else {
                            stringResource(R.string.whitelist_contact_name_label)
                        }
                    )
                },
                placeholder = {
                    Text(
                        text = if (isBusinessMode) {
                            stringResource(R.string.whitelist_business_name_placeholder)
                        } else {
                            stringResource(R.string.whitelist_contact_name_placeholder)
                        }
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = if (isBusinessMode) ImeAction.Next else ImeAction.Next
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("whitelist_name_input")
            )

            if (!isBusinessMode) {
                OutlinedTextField(
                    value = numberInput,
                    onValueChange = onNumberInputChanged,
                    label = { Text(stringResource(R.string.whitelist_phone_number_label)) },
                    placeholder = { Text(stringResource(R.string.whitelist_phone_number_placeholder)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whitelist_number_input")
                )
            }

            OutlinedTextField(
                value = notesInput,
                onValueChange = onNotesInputChanged,
                label = { Text(stringResource(R.string.whitelist_notes_label)) },
                placeholder = { Text(stringResource(R.string.whitelist_notes_placeholder)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { onAddClick() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("whitelist_notes_input")
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("whitelist_form_error")
                )
            }

            Button(
                onClick = onAddClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("whitelist_add_submit_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.whitelist_btn_add))
            }
        }
    }
}

@Composable
private fun WhitelistedCallerRow(
    entry: WhitelistedCallerEntity,
    trustMode: WhitelistTrustMode,
    onToggleActive: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPausedByMode = entry.isAttestedBusiness &&
        trustMode == WhitelistTrustMode.VERIFIED_CONTACT_ONLY
    val toggleCd = stringResource(R.string.whitelist_cd_toggle, entry.displayName)

    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("whitelist_entry_card_${entry.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (entry.isActive && !isPausedByMode) {
                            ShieldActiveEmerald.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (entry.isAttestedBusiness) {
                        Icons.Rounded.Business
                    } else {
                        Icons.Rounded.ContactPhone
                    },
                    contentDescription = null,
                    tint = if (entry.isActive && !isPausedByMode) {
                        ShieldActiveEmerald
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = entry.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (entry.isVerifiedContact && entry.matchValue != entry.displayName) {
                    Text(
                        text = entry.matchValue,
                        style = PrefixMonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (entry.isAttestedBusiness) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        } else {
                            ShieldActiveEmerald.copy(alpha = 0.15f)
                        }
                    ) {
                        Text(
                            text = if (entry.isAttestedBusiness) {
                                stringResource(R.string.whitelist_badge_attested_business)
                            } else {
                                stringResource(R.string.whitelist_badge_verified_contact)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (entry.isAttestedBusiness) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                ShieldActiveEmerald
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    if (isPausedByMode) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ShieldWarningAmber.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = stringResource(R.string.whitelist_badge_paused_by_mode),
                                style = MaterialTheme.typography.labelSmall,
                                color = ShieldWarningAmber,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (entry.notes.isNotBlank()) {
                    Text(
                        text = entry.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Switch(
                checked = entry.isActive,
                onCheckedChange = onToggleActive,
                modifier = Modifier
                    .semantics { contentDescription = toggleCd }
                    .testTag("whitelist_entry_switch_${entry.id}")
            )

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("whitelist_entry_delete_${entry.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.whitelist_cd_delete, entry.displayName),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EmptyWhitelistCard() {
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whitelist_empty_state"),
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
                    .background(ShieldActiveEmerald.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = ShieldActiveEmerald,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = stringResource(R.string.whitelist_empty_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.whitelist_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ContactPickerDialog(
    contacts: List<DeviceContactEntry>,
    hasContactsPermission: Boolean,
    onDismiss: () -> Unit,
    onSelectContact: (DeviceContactEntry) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredContacts = remember(contacts, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            contacts.take(40)
        } else {
            contacts.filter { contact ->
                contact.displayName.contains(q, ignoreCase = true) ||
                    contact.phoneNumber.contains(q, ignoreCase = true) ||
                    contact.normalizedNumber.contains(q, ignoreCase = true)
            }.take(40)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.whitelist_pick_contact_dialog_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!hasContactsPermission) {
                    Text(
                        text = stringResource(R.string.whitelist_pick_contact_no_permission),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it.take(40) },
                        placeholder = {
                            Text(stringResource(R.string.whitelist_pick_contact_search_hint))
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("whitelist_contact_picker_search")
                    )

                    if (filteredContacts.isEmpty()) {
                        Text(
                            text = stringResource(R.string.whitelist_pick_contact_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                        ) {
                            items(
                                items = filteredContacts,
                                key = { "pick_contact_${it.id}_${it.normalizedNumber}" }
                            ) { contact ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(role = Role.Button) {
                                            onSelectContact(contact)
                                        }
                                        .padding(vertical = 10.dp, horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = contact.displayName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = contact.phoneNumber,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.dialog_cancel))
            }
        }
    )
}
