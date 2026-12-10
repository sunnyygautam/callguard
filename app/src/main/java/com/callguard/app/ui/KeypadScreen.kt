package com.callguard.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.callguard.app.R
import com.callguard.app.ui.theme.AvatarPastelDarkPairs
import com.callguard.app.ui.theme.AvatarPastelLightPairs
import com.callguard.app.ui.theme.DialerCallGreen
import kotlinx.coroutines.awaitCancellation
import kotlin.math.abs

private data class KeypadButtonSpec(
    val digit: String,
    val letters: String,
    val showVoicemailIcon: Boolean = false,
    val longPressDigit: String? = null
)

private val KEYPAD_ROWS = listOf(
    listOf(
        KeypadButtonSpec("1", "", showVoicemailIcon = true),
        KeypadButtonSpec("2", "ABC"),
        KeypadButtonSpec("3", "DEF")
    ),
    listOf(
        KeypadButtonSpec("4", "GHI"),
        KeypadButtonSpec("5", "JKL"),
        KeypadButtonSpec("6", "MNO")
    ),
    listOf(
        KeypadButtonSpec("7", "PQRS"),
        KeypadButtonSpec("8", "TUV"),
        KeypadButtonSpec("9", "WXYZ")
    ),
    listOf(
        KeypadButtonSpec("*", ""),
        KeypadButtonSpec("0", "+", longPressDigit = "+"),
        KeypadButtonSpec("#", "")
    )
)

/**
 * Keypad tab featuring a rock-steady bottom dialpad sheet layered over a full-height scrollable
 * matching contacts list. Contacts scroll seamlessly behind the steady keypad panel while typing,
 * editing digits at any cursor position, or clearing the number.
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
    val density = LocalDensity.current
    var pendingCallNumber by remember { mutableStateOf<String?>(null) }
    var keypadSheetHeightPx by remember { mutableIntStateOf(0) }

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
            maxResults = if (uiState.dialerInput.isBlank()) 40 else 50
        )
    }

    val keypadSheetHeightDp = if (keypadSheetHeightPx > 0) {
        with(density) { keypadSheetHeightPx.toDp() }
    } else {
        388.dp
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        val isCompactHeight = maxHeight < 640.dp
        val keyHeight = if (isCompactHeight) 48.dp else 56.dp
        val keyRowSpacing = if (isCompactHeight) 6.dp else 8.dp
        val sheetVerticalPadding = if (isCompactHeight) 8.dp else 12.dp

        // Background Layer: Scrollable matching contacts behind the steady keypad sheet
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            MatchingContactsBackdropList(
                dialerInput = uiState.dialerInput,
                suggestions = suggestions,
                isSearching = uiState.isSearchingDialerContacts,
                hasContactsPermission = uiState.hasContactsPermission,
                bottomClearance = keypadSheetHeightDp + 16.dp,
                onRequestContactsPermission = {
                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                },
                onSelectSuggestion = { onDialerNumberSelected(it.phoneNumber) },
                onCallSuggestion = { initiateCall(it.phoneNumber) },
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
            )
        }

        // Foreground Layer: Steady anchored bottom dialpad sheet
        SteadyDialpadSheet(
            dialerInput = uiState.dialerInput,
            keyHeight = keyHeight,
            keyRowSpacing = keyRowSpacing,
            sheetVerticalPadding = sheetVerticalPadding,
            onDialerInputChanged = onDialerInputChanged,
            onClear = onDialerClear,
            onPlaceCall = { initiateCall(uiState.dialerInput) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .onSizeChanged { size ->
                    if (size.height > 0 && size.height != keypadSheetHeightPx) {
                        keypadSheetHeightPx = size.height
                    }
                }
        )
    }
}

@Composable
private fun MatchingContactsBackdropList(
    dialerInput: String,
    suggestions: List<KeypadSuggestion>,
    isSearching: Boolean,
    hasContactsPermission: Boolean,
    bottomClearance: Dp,
    onRequestContactsPermission: () -> Unit,
    onSelectSuggestion: (KeypadSuggestion) -> Unit,
    onCallSuggestion: (KeypadSuggestion) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDialing = dialerInput.isNotBlank()
    val listState = rememberLazyListState()

    LaunchedEffect(dialerInput) {
        listState.scrollToItem(0)
    }

    LazyColumn(
        state = listState,
        modifier = modifier.testTag("keypad_lazy_column"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 10.dp,
            bottom = bottomClearance
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        item(key = "keypad_contacts_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
                    .testTag("keypad_suggested_card"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.keypad_all_contacts_header),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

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
                    if (isDialing && suggestions.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.keypad_suggested_matches_badge,
                                suggestions.size
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (!hasContactsPermission) {
            item(key = "keypad_contacts_permission_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.keypad_suggested_permission_prompt),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onRequestContactsPermission,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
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
        }

        if (suggestions.isEmpty()) {
            item(key = "keypad_suggested_empty") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = when {
                            isSearching -> stringResource(R.string.keypad_suggested_searching)
                            !isDialing -> stringResource(R.string.keypad_suggested_empty_idle)
                            else -> stringResource(
                                R.string.keypad_suggested_empty_query,
                                dialerInput
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = 18.dp, vertical = 18.dp)
                            .testTag("keypad_suggested_empty")
                    )
                }
            }
        } else {
            val totalCount = suggestions.size
            itemsIndexed(
                items = suggestions,
                key = { _, suggestion -> suggestion.id }
            ) { index, suggestion ->
                val itemShape = when {
                    totalCount == 1 -> RoundedCornerShape(22.dp)
                    index == 0 -> RoundedCornerShape(
                        topStart = 22.dp,
                        topEnd = 22.dp,
                        bottomStart = 6.dp,
                        bottomEnd = 6.dp
                    )
                    index == totalCount - 1 -> RoundedCornerShape(
                        topStart = 6.dp,
                        topEnd = 6.dp,
                        bottomStart = 22.dp,
                        bottomEnd = 22.dp
                    )
                    else -> RoundedCornerShape(6.dp)
                }

                MatchingContactRow(
                    suggestion = suggestion,
                    highlightMatches = isDialing,
                    shape = itemShape,
                    onSelect = { onSelectSuggestion(suggestion) },
                    onCall = { onCallSuggestion(suggestion) }
                )
            }
        }
    }
}

@Composable
private fun MatchingContactRow(
    suggestion: KeypadSuggestion,
    highlightMatches: Boolean,
    shape: RoundedCornerShape,
    onSelect: () -> Unit,
    onCall: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val avatarPair = remember(suggestion.displayName, isDark) {
        val palette = if (isDark) AvatarPastelDarkPairs else AvatarPastelLightPairs
        val hash = abs(suggestion.displayName.lowercase().hashCode())
        palette[hash % palette.size]
    }
    val avatarLetter = remember(suggestion.displayName) {
        suggestion.displayName.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
            ?.toString() ?: "#"
    }

    val matchHighlightColor = MaterialTheme.colorScheme.onSurface
    val displayNameAnnotated = remember(
        suggestion.displayName,
        suggestion.nameMatchRanges,
        highlightMatches,
        matchHighlightColor
    ) {
        SubstringSearchEngine.buildHighlightedText(
            text = suggestion.displayName,
            ranges = if (highlightMatches) suggestion.nameMatchRanges else emptyList(),
            highlightColor = matchHighlightColor,
            highlightBackground = Color.Transparent
        )
    }

    val typeLabel = stringResource(
        if (suggestion.isSavedContact) {
            R.string.keypad_contact_mobile_label
        } else {
            R.string.keypad_contact_recent_label
        }
    )
    val subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant
    val subtitleAnnotated = remember(
        typeLabel,
        suggestion.phoneNumber,
        suggestion.numberMatchRanges,
        highlightMatches,
        matchHighlightColor,
        subtitleColor
    ) {
        buildContactSubtitle(
            label = typeLabel,
            phoneNumber = suggestion.phoneNumber,
            matchRanges = if (highlightMatches) suggestion.numberMatchRanges else emptyList(),
            highlightColor = matchHighlightColor
        )
    }

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onSelect)
            .testTag("keypad_suggestion_${suggestion.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(avatarPair.first),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = avatarLetter,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = avatarPair.second
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = displayNameAnnotated,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleAnnotated,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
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
                    imageVector = Icons.Outlined.Call,
                    contentDescription = stringResource(
                        R.string.dialer_cd_call_number,
                        suggestion.displayName
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

private fun buildContactSubtitle(
    label: String,
    phoneNumber: String,
    matchRanges: List<IntRange>,
    highlightColor: Color
): AnnotatedString = buildAnnotatedString {
    val prefix = "$label  "
    append(prefix)
    val highlightedNumber = SubstringSearchEngine.buildHighlightedText(
        text = phoneNumber,
        ranges = matchRanges,
        highlightColor = highlightColor,
        highlightBackground = Color.Transparent
    )
    append(highlightedNumber)
    // Ensure non-matched prefix remains regular weight
    addStyle(
        style = SpanStyle(fontWeight = FontWeight.Normal),
        start = 0,
        end = prefix.length
    )
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun SteadyDialpadSheet(
    dialerInput: String,
    keyHeight: Dp,
    keyRowSpacing: Dp,
    sheetVerticalPadding: Dp,
    onDialerInputChanged: (String) -> Unit,
    onClear: () -> Unit,
    onPlaceCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    var fieldValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = dialerInput,
                selection = TextRange(dialerInput.length)
            )
        )
    }

    // Keep local cursor/selection in sync when dialerInput changes externally
    // (contact tap, external tel: intent, or Clear action).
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

    val dynamicFontSize = when {
        fieldValue.text.length > 15 -> 21.sp
        fieldValue.text.length > 11 -> 25.sp
        else -> 30.sp
    }

    val displayTextStyle = MaterialTheme.typography.headlineMedium.copy(
        fontSize = dynamicFontSize,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.6.sp,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurface
    )

    val digitFontSize = if (keyHeight < 52.dp) 22.sp else 26.sp
    val keyContainerColor = if (isSystemInDarkTheme()) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }

    Surface(
        modifier = modifier.testTag("dialer_card"),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = sheetVerticalPadding,
                    bottom = sheetVerticalPadding + 2.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Fixed-height cursor-editable number row (keys below never shift)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("dialer_number_display_box"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left slot: Clear box button when digits are present
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (fieldValue.text.isNotEmpty()) {
                        IconButton(
                            onClick = { clearAll() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dialer_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = stringResource(R.string.dialer_cd_clear_box),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }

                // Center slot: Centered cursor-editable number input (soft keyboard suppressed)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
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
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (fieldValue.text.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.dialer_input_placeholder),
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                textAlign = TextAlign.Center,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                    alpha = 0.45f
                                                )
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

                // Right slot: Backspace (tap deletes at cursor, long-press clears all)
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

            Spacer(modifier = Modifier.height(8.dp))

            // Steady 3x4 Pill-Shaped Numeric Keypad
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(keyRowSpacing)
            ) {
                KEYPAD_ROWS.forEach { rowKeys ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowKeys.forEach { dialKey ->
                            Surface(
                                shape = CircleShape,
                                color = keyContainerColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(keyHeight)
                                    .clip(CircleShape)
                                    .combinedClickable(
                                        onClick = { insertDigitAtCursor(dialKey.digit) },
                                        onLongClick = {
                                            insertDigitAtCursor(
                                                dialKey.longPressDigit ?: dialKey.digit
                                            )
                                        }
                                    )
                                    .testTag("dial_key_${dialKey.digit}")
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = dialKey.digit,
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontSize = digitFontSize,
                                            lineHeight = (digitFontSize.value + 2f).sp,
                                            fontWeight = FontWeight.Normal
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (dialKey.showVoicemailIcon) {
                                        Icon(
                                            imageVector = Icons.Rounded.Voicemail,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    } else if (dialKey.letters.isNotEmpty()) {
                                        Text(
                                            text = dialKey.letters,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                lineHeight = 12.sp,
                                                letterSpacing = 1.1.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Centered Green Pill Call Button
            Button(
                onClick = onPlaceCall,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = DialerCallGreen,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
                modifier = Modifier
                    .widthIn(min = 124.dp)
                    .height(52.dp)
                    .testTag("dialer_call_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.dialer_btn_call),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    }
}
