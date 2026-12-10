package com.callguard.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.callguard.app.R
import com.callguard.app.ui.theme.JetBrainsMonoFontFamily
import com.callguard.app.ui.theme.ShieldActiveEmerald
import kotlinx.coroutines.awaitCancellation

private data class KeypadButtonSpec(
    val digit: String,
    val letters: String,
    val longPressDigit: String? = null
)

private val KEYPAD_ROWS = listOf(
    listOf(KeypadButtonSpec("1", ""), KeypadButtonSpec("2", "ABC"), KeypadButtonSpec("3", "DEF")),
    listOf(KeypadButtonSpec("4", "GHI"), KeypadButtonSpec("5", "JKL"), KeypadButtonSpec("6", "MNO")),
    listOf(KeypadButtonSpec("7", "PQRS"), KeypadButtonSpec("8", "TUV"), KeypadButtonSpec("9", "WXYZ")),
    listOf(KeypadButtonSpec("*", ""), KeypadButtonSpec("0", "+", longPressDigit = "+"), KeypadButtonSpec("#", ""))
)

/**
 * Keypad tab displaying the live **Suggested** section above the tactile numeric dialpad
 * ("Enter phone number" cursor-editable bar, keys, and Call / Clear actions).
 */
@Composable
internal fun KeypadScreen(
    uiState: CallGuardUiState,
    onDialerInputChanged: (String) -> Unit,
    onDialerNumberSelected: (String) -> Unit,
    onDialerClear: () -> Unit,
    onRefreshContacts: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pendingCallNumber by remember { mutableStateOf<String?>(null) }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onRefreshContacts()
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

    fun initiateCall(rawNumber: String) {
        val cleaned = rawNumber.trim()
        if (cleaned.isEmpty()) {
            onShowMessage(context.getString(R.string.dialer_error_empty))
            return
        }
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

    val candidateContacts = if (uiState.dialerInput.isBlank()) {
        uiState.deviceContacts
    } else {
        uiState.dialerSearchedContacts
    }
    val suggestions = remember(
        uiState.dialerInput,
        candidateContacts,
        uiState.deviceCallLogs
    ) {
        SuggestedContactsMatcher.buildKeypadSuggestions(
            dialerInput = uiState.dialerInput,
            contacts = candidateContacts,
            recentCalls = uiState.deviceCallLogs,
            maxResults = if (uiState.dialerInput.isBlank()) 3 else 10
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
                .testTag("keypad_lazy_column"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Keypad Header
            item(key = "keypad_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Dialpad,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.keypad_header_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.keypad_header_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Live Suggestion Box directly above Keypad so matches appear immediately as digits are dialed
            item(key = "keypad_suggested_section") {
                SuggestedCallersCard(
                    dialerInput = uiState.dialerInput,
                    suggestions = suggestions,
                    isSearching = uiState.isSearchingDialerContacts,
                    hasContactsPermission = uiState.hasContactsPermission,
                    onRequestContactsPermission = {
                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    },
                    onSelectSuggestion = { onDialerNumberSelected(it.phoneNumber) },
                    onCallSuggestion = { initiateCall(it.phoneNumber) }
                )
            }

            // Tactile Numeric Keypad & Call Controls
            item(key = "keypad_dialer_card") {
                NumericKeypadCard(
                    dialerInput = uiState.dialerInput,
                    onDialerInputChanged = onDialerInputChanged,
                    onClear = onDialerClear,
                    onPlaceCall = { initiateCall(uiState.dialerInput) }
                )
            }

            item(key = "keypad_bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SuggestedCallersCard(
    dialerInput: String,
    suggestions: List<KeypadSuggestion>,
    isSearching: Boolean,
    hasContactsPermission: Boolean,
    onRequestContactsPermission: () -> Unit,
    onSelectSuggestion: (KeypadSuggestion) -> Unit,
    onCallSuggestion: (KeypadSuggestion) -> Unit
) {
    val isDialing = dialerInput.isNotBlank()

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("keypad_suggested_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isDialing && suggestions.isNotEmpty()) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        elevation = CardDefaults.outlinedCardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isDialing) Icons.Rounded.Contacts else Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (isDialing) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.secondary
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(
                            if (isDialing) {
                                R.string.keypad_suggested_dial_header
                            } else {
                                R.string.keypad_suggested_header
                            }
                        ),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isSearching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    if (suggestions.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.keypad_suggested_matches_badge,
                                    suggestions.size
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (!hasContactsPermission) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.keypad_suggested_permission_prompt),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onRequestContactsPermission,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("keypad_allow_contacts_button")
                        ) {
                            Text(
                                text = stringResource(R.string.keypad_suggested_allow_contacts),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            if (suggestions.isEmpty()) {
                Text(
                    text = when {
                        isSearching -> stringResource(R.string.keypad_suggested_searching)
                        !isDialing -> stringResource(R.string.keypad_suggested_empty_idle)
                        else -> stringResource(R.string.keypad_suggested_empty_query, dialerInput)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(vertical = 4.dp)
                        .testTag("keypad_suggested_empty")
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 196.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    suggestions.forEachIndexed { index, suggestion ->
                        if (index > 0) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )
                        }
                        SuggestionRow(
                            suggestion = suggestion,
                            highlightMatches = isDialing,
                            onSelect = { onSelectSuggestion(suggestion) },
                            onCall = { onCallSuggestion(suggestion) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionRow(
    suggestion: KeypadSuggestion,
    highlightMatches: Boolean,
    onSelect: () -> Unit,
    onCall: () -> Unit
) {
    val initials = remember(suggestion.displayName) { extractInitials(suggestion.displayName) }
    val highlightColor = MaterialTheme.colorScheme.primary
    val highlightBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    val displayNameAnnotated = remember(
        suggestion.displayName,
        suggestion.nameMatchRanges,
        highlightMatches,
        highlightColor,
        highlightBg
    ) {
        SubstringSearchEngine.buildHighlightedText(
            text = suggestion.displayName,
            ranges = if (highlightMatches) suggestion.nameMatchRanges else emptyList(),
            highlightColor = highlightColor,
            highlightBackground = highlightBg
        )
    }
    val phoneNumberAnnotated = remember(
        suggestion.phoneNumber,
        suggestion.numberMatchRanges,
        highlightMatches,
        highlightColor,
        highlightBg
    ) {
        SubstringSearchEngine.buildHighlightedText(
            text = suggestion.phoneNumber,
            ranges = if (highlightMatches) suggestion.numberMatchRanges else emptyList(),
            highlightColor = highlightColor,
            highlightBackground = highlightBg
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag("keypad_suggestion_${suggestion.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (suggestion.isFromRecentCall) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (suggestion.isFromRecentCall) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                }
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
                    text = displayNameAnnotated,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (suggestion.isSavedContact) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = stringResource(
                            if (suggestion.isSavedContact) {
                                R.string.keypad_suggested_contact_badge
                            } else {
                                R.string.keypad_suggested_recent_badge
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (suggestion.isSavedContact) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
            Text(
                text = phoneNumberAnnotated,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onCall,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("keypad_suggestion_call_${suggestion.id}")
        ) {
            Icon(
                imageVector = Icons.Rounded.Call,
                contentDescription = stringResource(
                    R.string.dialer_cd_call_number,
                    suggestion.displayName
                ),
                tint = ShieldActiveEmerald
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun NumericKeypadCard(
    dialerInput: String,
    onDialerInputChanged: (String) -> Unit,
    onClear: () -> Unit,
    onPlaceCall: () -> Unit
) {
    var fieldValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = dialerInput,
                selection = TextRange(dialerInput.length)
            )
        )
    }

    // Keep local cursor/selection in sync when dialerInput changes externally (suggestion tap,
    // external tel: intent, or Clear button).
    LaunchedEffect(dialerInput) {
        if (dialerInput != fieldValue.text) {
            fieldValue = TextFieldValue(
                text = dialerInput,
                selection = TextRange(dialerInput.length)
            )
        }
    }

    fun insertDigitAtCursor(digit: String) {
        val result = KeypadTextEditor.insertAtSelection(
            currentText = fieldValue.text,
            selectionStart = fieldValue.selection.start,
            selectionEnd = fieldValue.selection.end,
            insertion = digit
        )
        fieldValue = TextFieldValue(
            text = result.text,
            selection = TextRange(result.cursorIndex)
        )
        if (result.text != dialerInput) {
            onDialerInputChanged(result.text)
        }
    }

    fun deleteAtCursor() {
        val result = KeypadTextEditor.deleteAtSelection(
            currentText = fieldValue.text,
            selectionStart = fieldValue.selection.start,
            selectionEnd = fieldValue.selection.end
        )
        fieldValue = TextFieldValue(
            text = result.text,
            selection = TextRange(result.cursorIndex)
        )
        if (result.text != dialerInput) {
            onDialerInputChanged(result.text)
        }
    }

    fun clearAll() {
        fieldValue = TextFieldValue(text = "", selection = TextRange(0))
        onClear()
    }

    val displayTextStyle = MaterialTheme.typography.titleLarge.copy(
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = if (fieldValue.text.isEmpty()) FontWeight.Normal else FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
    )

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dialer_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.outlinedCardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Cursor-editable Number Display Bar (fixed 64.dp height & fixed 20.sp font size,
            // soft keyboard suppressed so user can tap any digit to edit with the numeric keypad)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .testTag("dialer_number_display_box")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        InterceptPlatformTextInput(
                            interceptor = { _, _ -> awaitCancellation() }
                        ) {
                            BasicTextField(
                                value = fieldValue,
                                onValueChange = { incoming ->
                                    val sanitized = KeypadTextEditor.sanitizeEditedNumber(incoming.text)
                                    val clampedStart = incoming.selection.start.coerceIn(0, sanitized.length)
                                    val clampedEnd = incoming.selection.end.coerceIn(0, sanitized.length)
                                    fieldValue = TextFieldValue(
                                        text = sanitized,
                                        selection = TextRange(clampedStart, clampedEnd)
                                    )
                                    if (sanitized != dialerInput) {
                                        onDialerInputChanged(sanitized)
                                    }
                                },
                                singleLine = true,
                                textStyle = displayTextStyle,
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (fieldValue.text.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.dialer_input_placeholder),
                                                style = displayTextStyle.copy(
                                                    fontWeight = FontWeight.Normal,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dialer_number_display")
                            )
                        }
                    }

                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (fieldValue.text.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .combinedClickable(
                                        onClick = { deleteAtCursor() },
                                        onLongClick = { clearAll() }
                                    )
                                    .testTag("dialer_backspace_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Backspace,
                                    contentDescription = stringResource(R.string.dialer_cd_backspace),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3x4 Tactile Numeric Keypad
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                KEYPAD_ROWS.forEach { rowKeys ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowKeys.forEach { dialKey ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 58.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .combinedClickable(
                                        onClick = { insertDigitAtCursor(dialKey.digit) },
                                        onLongClick = {
                                            insertDigitAtCursor(dialKey.longPressDigit ?: dialKey.digit)
                                        }
                                    )
                                    .testTag("dial_key_${dialKey.digit}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = dialKey.digit,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (dialKey.letters.isNotEmpty()) {
                                        Text(
                                            text = dialKey.letters,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Call & Clear Box CTA Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPlaceCall,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ShieldActiveEmerald,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 54.dp)
                        .testTag("dialer_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.dialer_btn_call),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                OutlinedButton(
                    onClick = { clearAll() },
                    enabled = fieldValue.text.isNotEmpty(),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .heightIn(min = 54.dp)
                        .testTag("dialer_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = stringResource(R.string.dialer_cd_clear_box),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.dialer_btn_clear),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
