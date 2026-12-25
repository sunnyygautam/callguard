package com.callguard.app.ui

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.callguard.app.R
import com.callguard.app.data.backup.BackupExportResult
import com.callguard.app.data.backup.BackupRestoreResult
import com.callguard.app.data.backup.LocalBackupExporter
import com.callguard.app.data.local.BlockedCallLogEntity
import com.callguard.app.data.local.BlockedMatchType
import com.callguard.app.data.local.BlockedPrefixEntity
import com.callguard.app.data.local.CallRecordingEntity
import com.callguard.app.data.local.WhitelistEntryType
import com.callguard.app.data.local.WhitelistedCallerEntity
import com.callguard.app.data.model.BlockedCallsSummary
import com.callguard.app.data.model.DailyBlockedCallsAggregator
import com.callguard.app.data.repository.AddPrefixResult
import com.callguard.app.data.repository.AddWhitelistResult
import com.callguard.app.data.repository.BlockedCallLogRepository
import com.callguard.app.data.repository.CallRecordingRepository
import com.callguard.app.data.repository.CarrierSpamAction
import com.callguard.app.data.repository.ContactDetailProfile
import com.callguard.app.data.repository.ContactPhoneDetail
import com.callguard.app.data.repository.DeviceCallLogEntry
import com.callguard.app.data.repository.DeviceCallLogRepository
import com.callguard.app.data.repository.DeviceContactEntry
import com.callguard.app.data.repository.DeviceContactsRepository
import com.callguard.app.data.repository.PrefixRepository
import com.callguard.app.data.repository.RecordingExportResult
import com.callguard.app.data.repository.SpamBlockerPreferencesRepository
import com.callguard.app.data.repository.SpamBlockerSettings
import com.callguard.app.data.repository.WhitelistRepository
import com.callguard.app.data.repository.WhitelistTrustMode
import com.callguard.app.ml.CallerCategoryResult
import com.callguard.app.ml.OnDeviceCallSummarizer
import com.callguard.app.ml.SpamMlAnalysisResult
import com.callguard.app.ml.SpamMlAnalysisService
import com.callguard.app.ml.UnknownCallerCategorizer
import com.callguard.app.telecom.BatteryOptimizationStatus
import com.callguard.app.telecom.CallRecordingPlayer
import com.callguard.app.telecom.CallScreeningStatus
import com.callguard.app.telecom.CallSessionManager
import com.callguard.app.telecom.PhoneNumberMatcher
import com.callguard.app.telecom.RecordingPlaybackState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Top-level destinations in CallGuard.
 */
enum class CallGuardTab {
    HOME,
    CONTACTS,
    KEYPAD,
    SHIELD
}

/**
 * Compact Shield tab drill-down destinations so the main Shield Hub remains clean and uncluttered.
 */
enum class ShieldDestination {
    SPAM_PROTECTION,
    CARRIER_SPAM_ACTIVITY,
    BLOCKED_LIST,
    WHITELIST,
    BLOCKED_HISTORY,
    CALL_RECORDING,
    CALL_RECORDINGS_LIBRARY,
    CALL_ALERTS,
    PERMISSIONS_SYSTEM,
    BACKUP_RESTORE,
    ABOUT
}

/**
 * Filter options for the device Call History list.
 */
enum class CallHistoryFilter {
    ALL,
    MISSED,
    CONTACTS,
    NON_SPAM,
    INCOMING,
    OUTGOING
}

/**
 * Immutable UI state for CallGuard's Home (Search Contacts & Call History),
 * Keypad (Suggested & Dialer), and Shield (Dashboard, Spam Blocker, Prefixes, Blocked History).
 */
data class CallGuardUiState(
    val selectedTab: CallGuardTab = CallGuardTab.HOME,
    val activeShieldDestination: ShieldDestination? = null,
    val selectedContactDetail: ContactDetailUiState? = null,
    val selectedBlockedMatchType: String = BlockedMatchType.EXACT_NUMBER,
    val prefixInput: String = "",
    val labelInput: String = "",
    @StringRes val prefixErrorRes: Int? = null,
    val prefixes: List<BlockedPrefixEntity> = emptyList(),
    val whitelistedCallers: List<WhitelistedCallerEntity> = emptyList(),
    val whitelistFormEntryType: String = WhitelistEntryType.VERIFIED_CONTACT,
    val whitelistFormName: String = "",
    val whitelistFormNumber: String = "",
    val whitelistFormNotes: String = "",
    val whitelistFormError: String? = null,
    val blockedCallLogs: List<BlockedCallLogEntity> = emptyList(),
    val carrierSpamActivityFilter: CarrierSpamActivityFilter = CarrierSpamActivityFilter.ALL,
    val blockedHistoryFilter: BlockedHistoryFilter = BlockedHistoryFilter.ALL,
    val callRecordings: List<CallRecordingEntity> = emptyList(),
    val summarizingRecordingIds: Set<Long> = emptySet(),
    val recordingPlaybackState: RecordingPlaybackState = RecordingPlaybackState(),
    val hasRecordAudioPermission: Boolean = false,
    val last7DaysSummary: BlockedCallsSummary = DailyBlockedCallsAggregator.buildLast7Days(emptyList()),
    val spamBlockerSettings: SpamBlockerSettings = SpamBlockerSettings(),
    val screeningStatus: CallScreeningStatus = CallScreeningStatus(
        isRoleSupported = true,
        isRoleAvailable = true,
        isRoleHeld = false,
        hasPhonePermissions = false
    ),
    val batteryOptimizationStatus: BatteryOptimizationStatus = BatteryOptimizationStatus(),
    val dialerInput: String = "",
    val dialerSearchedContacts: List<DeviceContactEntry> = emptyList(),
    val isSearchingDialerContacts: Boolean = false,
    val deviceContacts: List<DeviceContactEntry> = emptyList(),
    val searchedContacts: List<DeviceContactEntry> = emptyList(),
    val isSearchingContacts: Boolean = false,
    val searchedNumberMlAnalysis: SpamMlAnalysisResult? = null,
    val searchedNumberBlockedRule: BlockedPrefixEntity? = null,
    val contactsSearchQuery: String = "",
    val hasContactsPermission: Boolean = false,
    val isLoadingContacts: Boolean = false,
    val deviceCallLogs: List<DeviceCallLogEntry> = emptyList(),
    val callHistoryFilter: CallHistoryFilter = CallHistoryFilter.ALL,
    val callHistorySearchQuery: String = "",
    val hasCallLogPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val canUseFullScreenIntent: Boolean = true,
    val isLoadingCallHistory: Boolean = false,
    val callHistoryMlScores: Map<Long, SpamMlAnalysisResult> = emptyMap(),
    val callHistoryCategories: Map<Long, CallerCategoryResult> = emptyMap(),
    val callHistoryCarrierTreatments: Map<Long, TreatedCallBadgeInfo> = emptyMap(),
    val deviceCarrierSpamEntries: List<DeviceCallLogEntry> = emptyList(),
    val isExportingBackup: Boolean = false,
    val lastBackupResult: BackupExportResult.Success? = null,
    val isRestoringBackup: Boolean = false,
    val lastRestoreResult: BackupRestoreResult.Success? = null
) {
    val activePrefixCount: Int
        get() = prefixes.count { it.isActive }

    val exactBlockedNumberCount: Int
        get() = prefixes.count { it.isExactNumber }

    val blockedPrefixSeriesCount: Int
        get() = prefixes.count { !it.isExactNumber }

    val blockedCallCount: Int
        get() = blockedCallLogs.size

    val carrierSpamTotalCount: Int
        get() = blockedCallLogs.count { it.isCarrierReportedSpam }

    val carrierSpamCombinedCount: Int
        get() = carrierSpamTotalCount + deviceCarrierSpamEntries.size

    val carrierSpamBlockedCount: Int
        get() = blockedCallLogs.count { it.isCarrierReportedSpam && it.isBlocked }

    val carrierSpamSilencedCount: Int
        get() = blockedCallLogs.count { it.isCarrierReportedSpam && it.isSilenced }

    val callRecordingCount: Int
        get() = callRecordings.size

    val callRecordingsTotalBytes: Long
        get() = callRecordings.sumOf { it.fileSizeBytes }

    val activeWhitelistCount: Int
        get() = whitelistedCallers.count { it.isActive }

    val whitelistedContactCount: Int
        get() = whitelistedCallers.count { it.isVerifiedContact }

    val whitelistedBusinessCount: Int
        get() = whitelistedCallers.count { it.isAttestedBusiness }
}

/**
 * One-off UI events rendered as Snackbars.
 */
sealed interface CallGuardEvent {
    data class PrefixAdded(val prefix: String) : CallGuardEvent
    data class PrefixDeleted(val entity: BlockedPrefixEntity) : CallGuardEvent
    data class BlockedCallDeleted(val log: BlockedCallLogEntity) : CallGuardEvent
    data class PrefilledBlockPrefix(val prefix: String) : CallGuardEvent
    data class SwipeNumberBlocked(val entity: BlockedPrefixEntity) : CallGuardEvent
    data class SwipeNumberAlreadyBlocked(val number: String) : CallGuardEvent
    data class CallHistoryEntryDeleted(
        val entry: DeviceCallLogEntry,
        val deletedFromDevice: Boolean
    ) : CallGuardEvent
    data class SpamBlockerToggled(val enabled: Boolean) : CallGuardEvent
    data class DoNotDisturbToggled(val enabled: Boolean) : CallGuardEvent
    data class CallRecordingToggled(val enabled: Boolean) : CallGuardEvent
    data class RecordingSummarized(val label: String) : CallGuardEvent
    data class RecordingDeleted(val label: String) : CallGuardEvent
    data class RecordingExported(val fileName: String) : CallGuardEvent
    data class RecordingExportFailed(val reason: String) : CallGuardEvent
    data object RecordingsCleared : CallGuardEvent
    data class BackupExported(val result: BackupExportResult.Success) : CallGuardEvent
    data class BackupExportFailed(val reason: String) : CallGuardEvent
    data class BackupRestored(val result: BackupRestoreResult.Success) : CallGuardEvent
    data class BackupRestoreFailed(val reason: String) : CallGuardEvent
    data object HistoryCleared : CallGuardEvent
    data class WhitelistAdded(val displayName: String) : CallGuardEvent
    data class WhitelistDuplicate(val displayName: String) : CallGuardEvent
    data class WhitelistDeleted(val entity: WhitelistedCallerEntity) : CallGuardEvent
    data class WhitelistPrefilled(val numberOrLabel: String) : CallGuardEvent
    data class WhitelistTrustModeChanged(val mode: WhitelistTrustMode) : CallGuardEvent
}

/**
 * ViewModel managing Home contacts & call history, Keypad dialer & suggestions,
 * and Shield spam blocker rules & analytics.
 */
class CallGuardViewModel(
    private val prefixRepository: PrefixRepository,
    private val whitelistRepository: WhitelistRepository,
    private val callLogRepository: BlockedCallLogRepository,
    private val callRecordingRepository: CallRecordingRepository,
    private val onDeviceCallSummarizer: OnDeviceCallSummarizer,
    private val deviceCallLogRepository: DeviceCallLogRepository,
    private val deviceContactsRepository: DeviceContactsRepository,
    private val spamPrefsRepository: SpamBlockerPreferencesRepository,
    private val localBackupExporter: LocalBackupExporter,
    initialStatus: CallScreeningStatus,
    initialHasRecordAudioPermission: Boolean = false,
    initialBatteryOptimizationStatus: BatteryOptimizationStatus = BatteryOptimizationStatus(),
    initialCanUseFullScreenIntent: Boolean = true
) : ViewModel() {

    private data class FormState(
        val selectedMatchType: String = BlockedMatchType.EXACT_NUMBER,
        val prefixInput: String = "",
        val labelInput: String = "",
        @StringRes val prefixErrorRes: Int? = null
    )

    private data class WhitelistFormState(
        val entryType: String = WhitelistEntryType.VERIFIED_CONTACT,
        val nameInput: String = "",
        val numberInput: String = "",
        val notesInput: String = "",
        val errorMessage: String? = null
    )

    private data class SelectedContactDetailRaw(
        val profile: ContactDetailProfile,
        val fetchedCallHistory: List<DeviceCallLogEntry> = emptyList(),
        val isLoadingDetails: Boolean = false
    )

    private data class PhoneUiState(
        val selectedTab: CallGuardTab = CallGuardTab.HOME,
        val activeShieldDestination: ShieldDestination? = null,
        val selectedContactDetail: SelectedContactDetailRaw? = null,
        val hasRecordAudioPermission: Boolean = false,
        val batteryOptimizationStatus: BatteryOptimizationStatus = BatteryOptimizationStatus(),
        val dialerInput: String = "",
        val dialerSearchedContacts: List<DeviceContactEntry> = emptyList(),
        val isSearchingDialerContacts: Boolean = false,
        val deviceContacts: List<DeviceContactEntry> = emptyList(),
        val searchedContacts: List<DeviceContactEntry> = emptyList(),
        val isSearchingContacts: Boolean = false,
        val contactsSearchQuery: String = "",
        val hasContactsPermission: Boolean = false,
        val isLoadingContacts: Boolean = false,
        val deviceCallLogs: List<DeviceCallLogEntry> = emptyList(),
        val dismissedCallLogIds: Set<Long> = emptySet(),
        val callHistoryFilter: CallHistoryFilter = CallHistoryFilter.ALL,
        val carrierSpamActivityFilter: CarrierSpamActivityFilter = CarrierSpamActivityFilter.ALL,
        val blockedHistoryFilter: BlockedHistoryFilter = BlockedHistoryFilter.ALL,
        val callHistorySearchQuery: String = "",
        val hasCallLogPermission: Boolean = false,
        val hasNotificationPermission: Boolean = true,
        val canUseFullScreenIntent: Boolean = true,
        val isLoadingCallHistory: Boolean = false,
        val isExportingBackup: Boolean = false,
        val lastBackupResult: BackupExportResult.Success? = null,
        val isRestoringBackup: Boolean = false,
        val lastRestoreResult: BackupRestoreResult.Success? = null
    )

    private data class CoreShieldSnapshot(
        val form: FormState,
        val prefixes: List<BlockedPrefixEntity>,
        val callLogs: List<BlockedCallLogEntity>,
        val spamSettings: SpamBlockerSettings,
        val whitelistForm: WhitelistFormState,
        val whitelistedCallers: List<WhitelistedCallerEntity>
    )

    private data class RecordingsSnapshot(
        val recordings: List<CallRecordingEntity>,
        val playbackState: RecordingPlaybackState,
        val summarizingIds: Set<Long>
    )

    private data class CallHistoryAnalyticsInput(
        val visibleCallLogs: List<DeviceCallLogEntry>,
        val contacts: List<DeviceContactEntry>,
        val activePrefixes: List<BlockedPrefixEntity>
    )

    private data class CallHistoryAnalyticsSnapshot(
        val mlScores: Map<Long, SpamMlAnalysisResult> = emptyMap(),
        val categories: Map<Long, CallerCategoryResult> = emptyMap()
    )

    private data class CarrierCorrelationBundle(
        val treatments: Map<Long, TreatedCallBadgeInfo>,
        val deviceCarrierSpamEntries: List<DeviceCallLogEntry>
    )

    private data class DerivedAnalyticsBundle(
        val historyAnalytics: CallHistoryAnalyticsSnapshot,
        val last7DaysSummary: BlockedCallsSummary,
        val carrierCorrelation: CarrierCorrelationBundle
    )

    private val recordingPlayer = CallRecordingPlayer()
    private val summarizingRecordingIds = MutableStateFlow<Set<Long>>(emptySet())
    private var contactSearchJob: Job? = null
    private var dialerContactSearchJob: Job? = null
    private var contactDetailJob: Job? = null
    private var lastContactsRefreshMs: Long = 0L
    private var lastCallHistoryRefreshMs: Long = 0L
    private val formState = MutableStateFlow(FormState())
    private val whitelistFormState = MutableStateFlow(WhitelistFormState())
    private val screeningStatus = MutableStateFlow(initialStatus)
    private val phoneUiState = MutableStateFlow(
        PhoneUiState(
            hasRecordAudioPermission = initialHasRecordAudioPermission,
            batteryOptimizationStatus = initialBatteryOptimizationStatus,
            canUseFullScreenIntent = initialCanUseFullScreenIntent,
            hasContactsPermission = deviceContactsRepository.hasContactsPermission(),
            hasCallLogPermission = deviceCallLogRepository.hasCallLogPermission()
        )
    )

    private val _events = MutableSharedFlow<CallGuardEvent>()
    val events: SharedFlow<CallGuardEvent> = _events.asSharedFlow()

    private val whitelistBundleState = combine(
        whitelistFormState,
        whitelistRepository.observeAll()
    ) { form, entries ->
        form to entries
    }

    private val coreShieldState = combine(
        formState,
        prefixRepository.allPrefixes,
        callLogRepository.allBlockedCalls,
        spamPrefsRepository.settings,
        whitelistBundleState
    ) { form, prefixes, callLogs, spamSettings, whitelistBundle ->
        CoreShieldSnapshot(
            form = form,
            prefixes = prefixes,
            callLogs = callLogs,
            spamSettings = spamSettings,
            whitelistForm = whitelistBundle.first,
            whitelistedCallers = whitelistBundle.second
        )
    }

    private val recordingsState = combine(
        callRecordingRepository.allRecordings,
        recordingPlayer.playbackState,
        summarizingRecordingIds
    ) { recordings, playback, summarizingIds ->
        RecordingsSnapshot(recordings, playback, summarizingIds)
    }

    // Offload heavy ML spam scoring & unknown caller categorization off the Main thread,
    // recomputing ONLY when call logs, contacts, or active rules actually change—never on
    // dialpad input, search keystrokes, tab switches, or 200ms audio playback ticks.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val callHistoryAnalyticsState = combine(
        phoneUiState.map { phone ->
            if (phone.dismissedCallLogIds.isEmpty()) {
                phone.deviceCallLogs
            } else {
                phone.deviceCallLogs.filterNot { it.id in phone.dismissedCallLogIds }
            }
        }.distinctUntilChanged(),
        phoneUiState.map { it.deviceContacts }.distinctUntilChanged(),
        prefixRepository.allPrefixes.map { prefixes -> prefixes.filter { it.isActive } }.distinctUntilChanged()
    ) { visibleCallLogs, contacts, activePrefixes ->
        CallHistoryAnalyticsInput(visibleCallLogs, contacts, activePrefixes)
    }.distinctUntilChanged()
        .mapLatest { input ->
            CallHistoryAnalyticsSnapshot(
                mlScores = SpamMlAnalysisService.analyzeCallHistoryBatch(
                    callLogs = input.visibleCallLogs,
                    contacts = input.contacts,
                    activeManualPrefixes = input.activePrefixes
                ),
                categories = UnknownCallerCategorizer.categorizeCallHistoryBatch(
                    callLogs = input.visibleCallLogs,
                    contacts = input.contacts
                )
            )
        }
        .flowOn(Dispatchers.Default)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val last7DaysSummaryState = callLogRepository.allBlockedCalls
        .distinctUntilChanged()
        .mapLatest { logs -> DailyBlockedCallsAggregator.buildLast7Days(logs) }
        .flowOn(Dispatchers.Default)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val carrierTreatmentCorrelationState = combine(
        phoneUiState.map { phone ->
            if (phone.dismissedCallLogIds.isEmpty()) {
                phone.deviceCallLogs
            } else {
                phone.deviceCallLogs.filterNot { it.id in phone.dismissedCallLogIds }
            }
        }.distinctUntilChanged(),
        callLogRepository.allBlockedCalls.distinctUntilChanged()
    ) { visibleDeviceLogs, screenedLogs ->
        visibleDeviceLogs to screenedLogs
    }.distinctUntilChanged()
        .mapLatest { (visibleDeviceLogs, screenedLogs) ->
            CarrierCorrelationBundle(
                treatments = CarrierSpamCallMatcher.correlateDeviceCallLogs(
                    deviceLogs = visibleDeviceLogs,
                    screenedLogs = screenedLogs
                ),
                deviceCarrierSpamEntries = CarrierSpamCallMatcher.findDeviceCarrierSpamEntries(
                    deviceLogs = visibleDeviceLogs,
                    screenedLogs = screenedLogs
                )
            )
        }
        .flowOn(Dispatchers.Default)

    private val derivedAnalyticsState = combine(
        callHistoryAnalyticsState,
        last7DaysSummaryState,
        carrierTreatmentCorrelationState
    ) { historyAnalytics, summary, carrierCorrelation ->
        DerivedAnalyticsBundle(historyAnalytics, summary, carrierCorrelation)
    }

    val uiState: StateFlow<CallGuardUiState> = combine(
        coreShieldState,
        screeningStatus,
        phoneUiState,
        recordingsState,
        derivedAnalyticsState
    ) { core, status, phone, rec, analytics ->
        val activePrefixes = core.prefixes.filter { it.isActive }
        val visibleCallLogs = if (phone.dismissedCallLogIds.isEmpty()) {
            phone.deviceCallLogs
        } else {
            phone.deviceCallLogs.filterNot { it.id in phone.dismissedCallLogIds }
        }

        // When user searches a phone number under Home tab (>= 3 digits, no letters),
        // compute immediate on-device ML spam risk & Blocked List match for that number.
        val trimmedSearch = phone.contactsSearchQuery.trim()
        val isPhoneNumberQuery = trimmedSearch.isNotEmpty() &&
            trimmedSearch.none { it.isLetter() } &&
            trimmedSearch.count { it.isDigit() } >= 3
        val mergedSearchContacts = if (trimmedSearch.isBlank()) {
            emptyList()
        } else {
            mergeUniqueContacts(
                primary = phone.searchedContacts,
                secondary = SuggestedContactsMatcher.filterContacts(
                    contacts = phone.deviceContacts,
                    query = trimmedSearch
                )
            )
        }
        val normalizedSearchedNumber = PhoneNumberMatcher.normalize(trimmedSearch)
        val isSearchedNumberInContacts = isPhoneNumberQuery && mergedSearchContacts.any { contact ->
            val contactNorm = contact.normalizedNumber.removePrefix("+")
            val queryNorm = normalizedSearchedNumber.removePrefix("+")
            contactNorm.isNotEmpty() && queryNorm.isNotEmpty() &&
                (contactNorm == queryNorm ||
                    (contactNorm.length >= 10 && queryNorm.length >= 10 &&
                        contactNorm.takeLast(10) == queryNorm.takeLast(10)))
        }
        val searchedNumberBlockedRule = if (isPhoneNumberQuery) {
            PhoneNumberMatcher.findMatchingPrefix(trimmedSearch, activePrefixes)
        } else {
            null
        }
        val searchedNumberMl = if (isPhoneNumberQuery) {
            SpamMlAnalysisService.analyzeNumber(
                rawNumber = trimmedSearch,
                activeManualPrefixes = activePrefixes,
                isHiddenOrPrivate = false,
                isStirShakenFailed = false,
                isKnownContact = isSearchedNumberInContacts
            )
        } else {
            null
        }

        val selectedDetailUi = phone.selectedContactDetail?.let { rawDetail ->
            val targetNumbers = buildSet {
                if (rawDetail.profile.primaryNumber.isNotBlank()) add(rawDetail.profile.primaryNumber)
                rawDetail.profile.phoneNumbers.forEach { if (it.number.isNotBlank()) add(it.number) }
            }
            val inMemoryMatches = ContactHistoryMatcher.filterHistoryForNumbers(
                allLogs = visibleCallLogs,
                targetNumbers = targetNumbers
            )
            val mergedById = LinkedHashMap<Long, DeviceCallLogEntry>()
            rawDetail.fetchedCallHistory.forEach { entry ->
                if (entry.id !in phone.dismissedCallLogIds) {
                    mergedById[entry.id] = entry
                }
            }
            inMemoryMatches.forEach { entry ->
                mergedById.putIfAbsent(entry.id, entry)
            }
            val mergedHistory = mergedById.values.sortedByDescending { it.dateMillis }
            val matchedRule = if (rawDetail.profile.primaryNumber.isNotBlank()) {
                PhoneNumberMatcher.findMatchingPrefix(rawDetail.profile.primaryNumber, activePrefixes)
            } else {
                null
            }
            val detailMl = if (rawDetail.profile.primaryNumber.isNotBlank()) {
                SpamMlAnalysisService.analyzeNumber(
                    rawNumber = rawDetail.profile.primaryNumber,
                    activeManualPrefixes = activePrefixes,
                    isHiddenOrPrivate = false,
                    isStirShakenFailed = false,
                    isKnownContact = rawDetail.profile.isSavedContact
                )
            } else {
                null
            }
            val detailCategory = if (!rawDetail.profile.isSavedContact) {
                mergedHistory.firstNotNullOfOrNull { entry ->
                    analytics.historyAnalytics.categories[entry.id]
                }
            } else {
                null
            }
            ContactDetailUiState(
                profile = rawDetail.profile,
                callHistory = mergedHistory,
                isLoadingDetails = rawDetail.isLoadingDetails,
                mlAnalysis = detailMl,
                callerCategory = detailCategory,
                matchedBlockedRule = matchedRule
            )
        }

        CallGuardUiState(
            selectedTab = phone.selectedTab,
            activeShieldDestination = phone.activeShieldDestination,
            selectedContactDetail = selectedDetailUi,
            selectedBlockedMatchType = core.form.selectedMatchType,
            prefixInput = core.form.prefixInput,
            labelInput = core.form.labelInput,
            prefixErrorRes = core.form.prefixErrorRes,
            prefixes = core.prefixes,
            whitelistedCallers = core.whitelistedCallers,
            whitelistFormEntryType = core.whitelistForm.entryType,
            whitelistFormName = core.whitelistForm.nameInput,
            whitelistFormNumber = core.whitelistForm.numberInput,
            whitelistFormNotes = core.whitelistForm.notesInput,
            whitelistFormError = core.whitelistForm.errorMessage,
            blockedCallLogs = core.callLogs,
            carrierSpamActivityFilter = phone.carrierSpamActivityFilter,
            blockedHistoryFilter = phone.blockedHistoryFilter,
            callRecordings = rec.recordings,
            summarizingRecordingIds = rec.summarizingIds,
            recordingPlaybackState = rec.playbackState,
            hasRecordAudioPermission = phone.hasRecordAudioPermission,
            last7DaysSummary = analytics.last7DaysSummary,
            spamBlockerSettings = core.spamSettings,
            screeningStatus = status,
            batteryOptimizationStatus = phone.batteryOptimizationStatus,
            dialerInput = phone.dialerInput,
            dialerSearchedContacts = if (phone.dialerInput.isBlank()) {
                emptyList()
            } else {
                mergeUniqueContacts(
                    primary = phone.dialerSearchedContacts,
                    secondary = phone.deviceContacts
                )
            },
            isSearchingDialerContacts = phone.isSearchingDialerContacts,
            deviceContacts = phone.deviceContacts,
            searchedContacts = mergedSearchContacts,
            isSearchingContacts = phone.isSearchingContacts,
            searchedNumberMlAnalysis = searchedNumberMl,
            searchedNumberBlockedRule = searchedNumberBlockedRule,
            contactsSearchQuery = phone.contactsSearchQuery,
            hasContactsPermission = phone.hasContactsPermission,
            isLoadingContacts = phone.isLoadingContacts,
            deviceCallLogs = visibleCallLogs,
            callHistoryFilter = phone.callHistoryFilter,
            callHistorySearchQuery = phone.callHistorySearchQuery,
            hasCallLogPermission = phone.hasCallLogPermission,
            hasNotificationPermission = phone.hasNotificationPermission,
            canUseFullScreenIntent = phone.canUseFullScreenIntent,
            isLoadingCallHistory = phone.isLoadingCallHistory,
            callHistoryMlScores = analytics.historyAnalytics.mlScores,
            callHistoryCategories = analytics.historyAnalytics.categories,
            callHistoryCarrierTreatments = analytics.carrierCorrelation.treatments,
            deviceCarrierSpamEntries = analytics.carrierCorrelation.deviceCarrierSpamEntries,
            isExportingBackup = phone.isExportingBackup,
            lastBackupResult = phone.lastBackupResult,
            isRestoringBackup = phone.isRestoringBackup,
            lastRestoreResult = phone.lastRestoreResult
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CallGuardUiState(
            screeningStatus = initialStatus,
            batteryOptimizationStatus = initialBatteryOptimizationStatus,
            hasRecordAudioPermission = initialHasRecordAudioPermission,
            canUseFullScreenIntent = initialCanUseFullScreenIntent,
            hasContactsPermission = deviceContactsRepository.hasContactsPermission(),
            hasCallLogPermission = deviceCallLogRepository.hasCallLogPermission()
        )
    )

    init {
        refreshDeviceContacts()
        refreshDeviceCallHistory()
        viewModelScope.launch {
            spamPrefsRepository.settings.collect { settings ->
                CallSessionManager.updateHardwareButtonSettings(
                    volumeSilenceEnabled = settings.volumeButtonSilenceEnabled,
                    powerRejectEnabled = settings.powerButtonRejectEnabled
                )
            }
        }
    }

    override fun onCleared() {
        contactDetailJob?.cancel()
        recordingPlayer.release()
        super.onCleared()
    }

    fun selectTab(tab: CallGuardTab) {
        val keepsContactDetail = tab == CallGuardTab.HOME || tab == CallGuardTab.CONTACTS
        if (tab != CallGuardTab.SHIELD) {
            recordingPlayer.stop()
        }
        if (!keepsContactDetail) {
            contactDetailJob?.cancel()
        }
        phoneUiState.update {
            it.copy(
                selectedTab = tab,
                activeShieldDestination = if (tab != CallGuardTab.SHIELD) null else it.activeShieldDestination,
                selectedContactDetail = if (!keepsContactDetail) null else it.selectedContactDetail
            )
        }
        if (tab == CallGuardTab.HOME || tab == CallGuardTab.CONTACTS || tab == CallGuardTab.KEYPAD) {
            refreshDeviceContacts()
            if (tab != CallGuardTab.CONTACTS) {
                refreshDeviceCallHistory()
            }
        }
    }

    fun openContactDetailFromCall(entry: DeviceCallLogEntry) {
        openContactDetail(
            rawNumber = entry.number,
            fallbackName = entry.cachedName,
            initialSavedContact = entry.cachedName != null
        )
    }

    fun openContactDetailFromContact(contact: DeviceContactEntry) {
        openContactDetail(
            rawNumber = contact.phoneNumber,
            fallbackName = contact.displayName,
            initialSavedContact = true
        )
    }

    fun openContactDetailFromNumber(rawNumber: String, fallbackName: String?) {
        openContactDetail(
            rawNumber = rawNumber,
            fallbackName = fallbackName,
            initialSavedContact = fallbackName != null
        )
    }

    fun closeContactDetail() {
        contactDetailJob?.cancel()
        phoneUiState.update { it.copy(selectedContactDetail = null) }
    }

    private fun openContactDetail(
        rawNumber: String,
        fallbackName: String?,
        initialSavedContact: Boolean
    ) {
        val cleaned = rawNumber.trim()
        val normalized = PhoneNumberMatcher.normalize(cleaned)
        val initialProfile = ContactDetailProfile(
            displayName = fallbackName?.takeIf { it.isNotBlank() } ?: cleaned,
            primaryNumber = cleaned,
            normalizedPrimaryNumber = normalized,
            isSavedContact = initialSavedContact,
            phoneNumbers = if (cleaned.isNotEmpty()) {
                listOf(
                    ContactPhoneDetail(
                        number = cleaned,
                        normalizedNumber = normalized,
                        label = "Phone"
                    )
                )
            } else {
                emptyList()
            }
        )

        phoneUiState.update {
            val targetTab = if (it.selectedTab == CallGuardTab.CONTACTS) {
                CallGuardTab.CONTACTS
            } else {
                CallGuardTab.HOME
            }
            it.copy(
                selectedTab = targetTab,
                selectedContactDetail = SelectedContactDetailRaw(
                    profile = initialProfile,
                    fetchedCallHistory = emptyList(),
                    isLoadingDetails = cleaned.isNotEmpty()
                )
            )
        }

        contactDetailJob?.cancel()
        if (cleaned.isEmpty()) return

        contactDetailJob = viewModelScope.launch {
            val enrichedProfile = deviceContactsRepository.fetchContactProfileByNumber(
                phoneNumber = cleaned,
                fallbackName = fallbackName
            )
            val targetNumbers = buildSet {
                add(cleaned)
                if (enrichedProfile.primaryNumber.isNotBlank()) add(enrichedProfile.primaryNumber)
                enrichedProfile.phoneNumbers.forEach { if (it.number.isNotBlank()) add(it.number) }
            }
            val fullHistory = deviceCallLogRepository.fetchCallHistoryForNumbers(
                targetNumbers = targetNumbers,
                limit = 100
            )
            phoneUiState.update { current ->
                if (current.selectedContactDetail == null) {
                    current
                } else {
                    current.copy(
                        selectedContactDetail = SelectedContactDetailRaw(
                            profile = enrichedProfile,
                            fetchedCallHistory = fullHistory,
                            isLoadingDetails = false
                        )
                    )
                }
            }
        }
    }

    fun openShieldDestination(destination: ShieldDestination) {
        if (destination != ShieldDestination.CALL_RECORDINGS_LIBRARY) {
            recordingPlayer.stop()
        }
        phoneUiState.update {
            it.copy(
                selectedTab = CallGuardTab.SHIELD,
                activeShieldDestination = destination
            )
        }
        if (destination == ShieldDestination.WHITELIST || destination == ShieldDestination.BACKUP_RESTORE) {
            refreshDeviceContacts()
        }
    }

    fun closeShieldDestination() {
        val current = phoneUiState.value.activeShieldDestination
        if (current == ShieldDestination.CALL_RECORDINGS_LIBRARY) {
            recordingPlayer.stop()
            phoneUiState.update { it.copy(activeShieldDestination = ShieldDestination.CALL_RECORDING) }
        } else {
            recordingPlayer.stop()
            phoneUiState.update { it.copy(activeShieldDestination = null) }
        }
    }

    fun openBlockedListScreen() {
        openShieldDestination(ShieldDestination.BLOCKED_LIST)
    }

    fun closeBlockedListScreen() {
        closeShieldDestination()
    }

    fun openWhitelistScreen() {
        openShieldDestination(ShieldDestination.WHITELIST)
    }

    fun closeWhitelistScreen() {
        closeShieldDestination()
    }

    fun openCallRecordingsScreen() {
        openShieldDestination(ShieldDestination.CALL_RECORDINGS_LIBRARY)
    }

    fun closeCallRecordingsScreen() {
        closeShieldDestination()
    }

    fun openCarrierSpamActivity() {
        openShieldDestination(ShieldDestination.CARRIER_SPAM_ACTIVITY)
    }

    fun onCarrierSpamActivityFilterSelected(filter: CarrierSpamActivityFilter) {
        phoneUiState.update { it.copy(carrierSpamActivityFilter = filter) }
    }

    fun onBlockedHistoryFilterSelected(filter: BlockedHistoryFilter) {
        phoneUiState.update { it.copy(blockedHistoryFilter = filter) }
    }

    fun blockNumberPermanentlyFromCarrierLog(log: BlockedCallLogEntity) {
        val number = log.phoneNumber.trim()
        if (number.isBlank() || log.normalizedNumber.isBlank()) return
        quickBlockNumberFromSwipe(
            rawNumber = number,
            callerName = log.effectiveCarrierLabel
        )
    }

    fun blockNumberPermanentlyFromCallLog(entry: DeviceCallLogEntry) {
        val number = entry.number.trim()
        if (number.isBlank()) return
        quickBlockNumberFromSwipe(
            rawNumber = number,
            callerName = entry.cachedName?.takeIf { it.isNotBlank() } ?: "Carrier Spam"
        )
    }

    fun prefillWhitelistFromCallLog(entry: DeviceCallLogEntry) {
        val number = entry.number.trim()
        val label = entry.cachedName?.trim().orEmpty()
        whitelistFormState.value = WhitelistFormState(
            entryType = WhitelistEntryType.VERIFIED_CONTACT,
            nameInput = "",
            numberInput = number.take(24),
            notesInput = if (label.isNotBlank()) "Carrier-flagged: $label".take(80) else "CLI / campaign update",
            errorMessage = null
        )
        openWhitelistScreen()
        viewModelScope.launch {
            _events.emit(CallGuardEvent.WhitelistPrefilled(number.ifBlank { label }))
        }
    }

    fun setWhitelistTrustMode(mode: WhitelistTrustMode) {
        viewModelScope.launch {
            spamPrefsRepository.setWhitelistTrustMode(mode)
            _events.emit(CallGuardEvent.WhitelistTrustModeChanged(mode))
        }
    }

    fun onWhitelistEntryTypeSelected(entryType: String) {
        whitelistFormState.update { it.copy(entryType = entryType, errorMessage = null) }
    }

    fun onWhitelistNameInputChanged(value: String) {
        whitelistFormState.update { it.copy(nameInput = value.take(60), errorMessage = null) }
    }

    fun onWhitelistNumberInputChanged(value: String) {
        val filtered = value.filter { ch ->
            ch.isDigit() || ch == '+' || ch == ' ' || ch == '-' || ch == '(' || ch == ')'
        }
        whitelistFormState.update { it.copy(numberInput = filtered.take(24), errorMessage = null) }
    }

    fun onWhitelistNotesInputChanged(value: String) {
        whitelistFormState.update { it.copy(notesInput = value.take(80)) }
    }

    fun onWhitelistContactPicked(contact: DeviceContactEntry) {
        whitelistFormState.update {
            it.copy(
                entryType = WhitelistEntryType.VERIFIED_CONTACT,
                nameInput = contact.displayName.take(60),
                numberInput = contact.phoneNumber.take(24),
                errorMessage = null
            )
        }
    }

    fun prefillWhitelistFromBlockedCall(log: BlockedCallLogEntity) {
        val number = log.phoneNumber.trim()
        val label = log.matchedLabel.trim()
        whitelistFormState.value = WhitelistFormState(
            entryType = WhitelistEntryType.VERIFIED_CONTACT,
            nameInput = "",
            numberInput = number.take(24),
            notesInput = if (label.isNotBlank()) "Previously blocked: $label".take(80) else "CLI / campaign update",
            errorMessage = null
        )
        openWhitelistScreen()
        viewModelScope.launch {
            _events.emit(CallGuardEvent.WhitelistPrefilled(number.ifBlank { label }))
        }
    }

    fun addWhitelistedCaller() {
        val snapshot = whitelistFormState.value
        viewModelScope.launch {
            val result = if (snapshot.entryType == WhitelistEntryType.ATTESTED_BUSINESS) {
                whitelistRepository.addAttestedBusiness(
                    businessName = snapshot.nameInput,
                    notes = snapshot.notesInput
                )
            } else {
                whitelistRepository.addVerifiedContact(
                    displayName = snapshot.nameInput,
                    phoneNumber = snapshot.numberInput,
                    notes = snapshot.notesInput
                )
            }
            when (result) {
                is AddWhitelistResult.Added -> {
                    whitelistFormState.value = WhitelistFormState(entryType = snapshot.entryType)
                    _events.emit(CallGuardEvent.WhitelistAdded(result.entity.displayName))
                }
                is AddWhitelistResult.Duplicate -> {
                    _events.emit(CallGuardEvent.WhitelistDuplicate(result.existing.displayName))
                }
                is AddWhitelistResult.Invalid -> {
                    whitelistFormState.update { it.copy(errorMessage = result.reason) }
                }
            }
        }
    }

    fun toggleWhitelistEntryActive(entity: WhitelistedCallerEntity, isActive: Boolean) {
        viewModelScope.launch {
            whitelistRepository.setActive(entity, isActive)
        }
    }

    fun deleteWhitelistEntry(entity: WhitelistedCallerEntity) {
        viewModelScope.launch {
            whitelistRepository.delete(entity)
            _events.emit(CallGuardEvent.WhitelistDeleted(entity))
        }
    }

    fun undoDeleteWhitelistEntry(entity: WhitelistedCallerEntity) {
        viewModelScope.launch {
            whitelistRepository.reinsert(entity)
        }
    }

    fun onBlockedMatchTypeSelected(matchType: String) {
        formState.update { it.copy(selectedMatchType = matchType, prefixErrorRes = null) }
    }

    fun onPrefixInputChanged(value: String) {
        val filtered = value.filter { ch ->
            ch.isDigit() || ch == '+' || ch == ' ' || ch == '-' || ch == '(' || ch == ')'
        }
        formState.update { it.copy(prefixInput = filtered, prefixErrorRes = null) }
    }

    fun onLabelInputChanged(value: String) {
        formState.update { it.copy(labelInput = value.take(40)) }
    }

    fun applyQuickPrefix(prefix: String, suggestedLabel: String) {
        formState.update { current ->
            current.copy(
                selectedMatchType = BlockedMatchType.PREFIX,
                prefixInput = prefix,
                labelInput = current.labelInput.ifBlank { suggestedLabel },
                prefixErrorRes = null
            )
        }
    }

    /**
     * Prefills a caller number from Home Contacts, Recent Calls, or Keypad into the Shield
     * Blocked List screen (defaulting to Exact Phone Number when >= 7 digits) for quick blocking.
     */
    fun prefillBlockPrefixFromCall(rawNumber: String, callerName: String?) {
        val normalized = PhoneNumberMatcher.normalize(rawNumber)
        val suggestedValue = normalized.ifEmpty { rawNumber.trim() }
        val inferredType = if (PhoneNumberMatcher.isValidExactNumber(suggestedValue)) {
            BlockedMatchType.EXACT_NUMBER
        } else {
            BlockedMatchType.PREFIX
        }
        formState.update {
            it.copy(
                selectedMatchType = inferredType,
                prefixInput = suggestedValue,
                labelInput = callerName?.take(40) ?: it.labelInput,
                prefixErrorRes = null
            )
        }
        phoneUiState.update {
            it.copy(
                selectedTab = CallGuardTab.SHIELD,
                activeShieldDestination = ShieldDestination.BLOCKED_LIST
            )
        }
        viewModelScope.launch {
            _events.emit(CallGuardEvent.PrefilledBlockPrefix(suggestedValue))
        }
    }

    /**
     * Immediately blocks a phone number triggered via swipe-to-block in Recent Call History,
     * saving it directly into the Room Blocked List so [com.callguard.app.telecom.PrefixCallScreeningService]
     * rejects future calls from this number right away.
     */
    fun quickBlockNumberFromSwipe(rawNumber: String, callerName: String?) {
        val normalized = PhoneNumberMatcher.normalize(rawNumber)
        val target = normalized.ifEmpty { rawNumber.trim() }
        if (target.isEmpty()) return

        val matchType = if (PhoneNumberMatcher.isValidExactNumber(target)) {
            BlockedMatchType.EXACT_NUMBER
        } else {
            BlockedMatchType.PREFIX
        }
        val label = callerName?.trim()?.take(40).orEmpty().ifBlank { "Blocked from call history" }

        viewModelScope.launch {
            when (
                val result = prefixRepository.addPrefix(
                    rawPrefix = target,
                    rawLabel = label,
                    matchType = matchType
                )
            ) {
                is AddPrefixResult.Success -> {
                    _events.emit(CallGuardEvent.SwipeNumberBlocked(result.entity))
                }
                AddPrefixResult.DuplicatePrefix -> {
                    _events.emit(CallGuardEvent.SwipeNumberAlreadyBlocked(target))
                }
                AddPrefixResult.EmptyInput,
                AddPrefixResult.InvalidFormat -> {
                    prefillBlockPrefixFromCall(rawNumber, callerName)
                }
            }
        }
    }

    fun undoSwipeBlock(entity: BlockedPrefixEntity) {
        viewModelScope.launch {
            prefixRepository.deletePrefix(entity)
        }
    }

    /**
     * Deletes a call history entry triggered via swipe-to-delete. Removes the entry immediately
     * from CallGuard's Recent Call History list and, when [deleteFromDeviceLog] is true and
     * WRITE_CALL_LOG is granted, deletes it from Android's system CallLog provider as well.
     */
    fun deleteCallHistoryEntry(entry: DeviceCallLogEntry, deleteFromDeviceLog: Boolean) {
        phoneUiState.update { state ->
            state.copy(
                dismissedCallLogIds = state.dismissedCallLogIds + entry.id,
                deviceCallLogs = state.deviceCallLogs.filterNot { it.id == entry.id }
            )
        }
        viewModelScope.launch {
            val deletedFromDevice = if (deleteFromDeviceLog) {
                deviceCallLogRepository.deleteCallLogEntry(entry.id)
            } else {
                false
            }
            _events.emit(
                CallGuardEvent.CallHistoryEntryDeleted(
                    entry = entry,
                    deletedFromDevice = deletedFromDevice
                )
            )
        }
    }

    fun undoDismissCallHistoryEntry(entry: DeviceCallLogEntry) {
        phoneUiState.update { state ->
            val restored = (state.deviceCallLogs + entry)
                .distinctBy { it.id }
                .sortedByDescending { it.dateMillis }
            state.copy(
                dismissedCallLogIds = state.dismissedCallLogIds - entry.id,
                deviceCallLogs = restored
            )
        }
        refreshDeviceCallHistory()
    }

    fun addPrefix() {
        val snapshot = formState.value
        viewModelScope.launch {
            when (
                val result = prefixRepository.addPrefix(
                    rawPrefix = snapshot.prefixInput,
                    rawLabel = snapshot.labelInput,
                    matchType = snapshot.selectedMatchType
                )
            ) {
                is AddPrefixResult.Success -> {
                    formState.value = FormState(selectedMatchType = snapshot.selectedMatchType)
                    _events.emit(CallGuardEvent.PrefixAdded(result.entity.prefixString))
                }
                AddPrefixResult.EmptyInput -> {
                    formState.update { it.copy(prefixErrorRes = R.string.error_prefix_empty) }
                }
                AddPrefixResult.InvalidFormat -> {
                    val errorRes = if (snapshot.selectedMatchType == BlockedMatchType.EXACT_NUMBER) {
                        R.string.error_exact_number_invalid
                    } else {
                        R.string.error_prefix_invalid
                    }
                    formState.update { it.copy(prefixErrorRes = errorRes) }
                }
                AddPrefixResult.DuplicatePrefix -> {
                    formState.update { it.copy(prefixErrorRes = R.string.error_prefix_duplicate) }
                }
            }
        }
    }

    fun togglePrefixActive(id: Long, isActive: Boolean) {
        viewModelScope.launch {
            prefixRepository.setPrefixActive(id = id, isActive = isActive)
        }
    }

    fun deletePrefix(entity: BlockedPrefixEntity) {
        viewModelScope.launch {
            prefixRepository.deletePrefix(entity)
            _events.emit(CallGuardEvent.PrefixDeleted(entity))
        }
    }

    fun undoDelete(entity: BlockedPrefixEntity) {
        viewModelScope.launch {
            prefixRepository.restorePrefix(entity)
        }
    }

    fun deleteBlockedCall(log: BlockedCallLogEntity) {
        viewModelScope.launch {
            callLogRepository.deleteBlockedCall(log)
            _events.emit(CallGuardEvent.BlockedCallDeleted(log))
        }
    }

    fun undoDeleteBlockedCall(log: BlockedCallLogEntity) {
        viewModelScope.launch {
            callLogRepository.restoreBlockedCall(log)
        }
    }

    fun clearBlockedCallHistory() {
        viewModelScope.launch {
            callLogRepository.clearHistory()
            _events.emit(CallGuardEvent.HistoryCleared)
        }
    }

    fun onDialerDigitPressed(digit: String) {
        var updatedInput = ""
        phoneUiState.update { current ->
            if (current.dialerInput.length >= 20) {
                updatedInput = current.dialerInput
                return@update current
            }
            updatedInput = current.dialerInput + digit
            current.copy(dialerInput = updatedInput)
        }
        scheduleDialerContactSearch(updatedInput)
    }

    fun onDialerNumberSelected(number: String) {
        val cleaned = number.trim().take(20)
        phoneUiState.update { it.copy(dialerInput = cleaned) }
        scheduleDialerContactSearch(cleaned)
    }

    fun onDialerBackspace() {
        var updatedInput = ""
        phoneUiState.update { current ->
            if (current.dialerInput.isEmpty()) {
                updatedInput = ""
                current
            } else {
                updatedInput = current.dialerInput.dropLast(1)
                current.copy(dialerInput = updatedInput)
            }
        }
        scheduleDialerContactSearch(updatedInput)
    }

    fun onDialerInputChanged(rawText: String) {
        val sanitized = KeypadTextEditor.sanitizeEditedNumber(rawText)
        phoneUiState.update { it.copy(dialerInput = sanitized) }
        scheduleDialerContactSearch(sanitized)
    }

    fun onDialerClear() {
        phoneUiState.update {
            it.copy(
                dialerInput = "",
                dialerSearchedContacts = emptyList(),
                isSearchingDialerContacts = false
            )
        }
        dialerContactSearchJob?.cancel()
    }

    private fun scheduleDialerContactSearch(rawDialerInput: String) {
        val cleaned = rawDialerInput.trim()
        dialerContactSearchJob?.cancel()
        if (cleaned.isEmpty()) {
            phoneUiState.update {
                it.copy(
                    dialerSearchedContacts = emptyList(),
                    isSearchingDialerContacts = false
                )
            }
            return
        }

        val hasContactsPerm = deviceContactsRepository.hasContactsPermission()
        phoneUiState.update {
            it.copy(
                hasContactsPermission = hasContactsPerm,
                isSearchingDialerContacts = hasContactsPerm
            )
        }
        if (!hasContactsPerm) return

        dialerContactSearchJob = viewModelScope.launch {
            delay(90L)
            val fetched = deviceContactsRepository.searchContacts(
                query = cleaned,
                limit = 30,
                includeT9 = true
            )
            phoneUiState.update { current ->
                if (current.dialerInput.trim() != cleaned) {
                    current
                } else {
                    current.copy(
                        dialerSearchedContacts = fetched,
                        isSearchingDialerContacts = false
                    )
                }
            }
        }
    }

    /**
     * Handles incoming ACTION_DIAL or ACTION_VIEW `tel:` intents by opening the Keypad tab.
     */
    fun onExternalDialIntent(rawNumber: String?) {
        val cleaned = rawNumber.orEmpty().trim()
        var finalInput = ""
        phoneUiState.update { current ->
            finalInput = if (cleaned.isNotEmpty()) cleaned.take(20) else current.dialerInput
            current.copy(
                selectedTab = CallGuardTab.KEYPAD,
                dialerInput = finalInput
            )
        }
        refreshDeviceContacts()
        refreshDeviceCallHistory()
        if (finalInput.isNotEmpty()) {
            scheduleDialerContactSearch(finalInput)
        }
    }

    fun onContactsSearchChanged(query: String) {
        val cleaned = query.take(60)
        contactSearchJob?.cancel()
        if (cleaned.isBlank()) {
            phoneUiState.update {
                it.copy(
                    contactsSearchQuery = "",
                    searchedContacts = emptyList(),
                    isSearchingContacts = false
                )
            }
            return
        }

        val hasContactsPerm = deviceContactsRepository.hasContactsPermission()
        phoneUiState.update {
            it.copy(
                contactsSearchQuery = cleaned,
                hasContactsPermission = hasContactsPerm,
                isSearchingContacts = hasContactsPerm
            )
        }

        if (!hasContactsPerm) return

        contactSearchJob = viewModelScope.launch {
            delay(160L)
            val fetched = deviceContactsRepository.searchContacts(cleaned)
            phoneUiState.update { current ->
                if (current.contactsSearchQuery != cleaned) {
                    current
                } else {
                    current.copy(
                        searchedContacts = fetched,
                        isSearchingContacts = false
                    )
                }
            }
        }
    }

    fun togglePinnedFavourite(phoneNumber: String) {
        val normalized = PhoneNumberMatcher.normalize(phoneNumber).ifBlank { phoneNumber.trim() }
        if (normalized.isEmpty()) return
        viewModelScope.launch {
            spamPrefsRepository.togglePinnedFavourite(normalized)
        }
    }

    private fun mergeUniqueContacts(
        primary: List<DeviceContactEntry>,
        secondary: List<DeviceContactEntry>
    ): List<DeviceContactEntry> {
        if (primary.isEmpty()) return secondary
        if (secondary.isEmpty()) return primary
        val seen = HashSet<String>()
        val merged = ArrayList<DeviceContactEntry>(primary.size + secondary.size)
        for (entry in primary) {
            val key = "${entry.displayName.lowercase()}|${entry.normalizedNumber.ifEmpty { entry.phoneNumber }}"
            if (seen.add(key)) merged.add(entry)
        }
        for (entry in secondary) {
            val key = "${entry.displayName.lowercase()}|${entry.normalizedNumber.ifEmpty { entry.phoneNumber }}"
            if (seen.add(key)) merged.add(entry)
        }
        return merged
    }

    fun onCallHistoryFilterSelected(filter: CallHistoryFilter) {
        phoneUiState.update { it.copy(callHistoryFilter = filter) }
    }

    fun onCallHistorySearchChanged(query: String) {
        phoneUiState.update { it.copy(callHistorySearchQuery = query.take(60)) }
    }

    fun updateNotificationPermissionStatus(granted: Boolean) {
        phoneUiState.update { it.copy(hasNotificationPermission = granted) }
    }

    fun updateCanUseFullScreenIntent(allowed: Boolean) {
        phoneUiState.update { it.copy(canUseFullScreenIntent = allowed) }
    }

    fun updateBatteryOptimizationStatus(status: BatteryOptimizationStatus) {
        phoneUiState.update { it.copy(batteryOptimizationStatus = status) }
    }

    fun setBatteryOptimizationPromptDismissed(dismissed: Boolean) {
        viewModelScope.launch {
            spamPrefsRepository.setBatteryOptimizationPromptDismissed(dismissed)
        }
    }

    fun refreshDeviceContacts(force: Boolean = false) {
        val hasPermission = deviceContactsRepository.hasContactsPermission()
        if (!hasPermission) {
            lastContactsRefreshMs = 0L
            phoneUiState.update {
                it.copy(
                    hasContactsPermission = false,
                    deviceContacts = emptyList(),
                    isLoadingContacts = false
                )
            }
            return
        }

        val current = phoneUiState.value
        val now = System.currentTimeMillis()
        if (!force && (current.isLoadingContacts ||
                (current.deviceContacts.isNotEmpty() && now - lastContactsRefreshMs < REFRESH_THROTTLE_MS))
        ) {
            if (!current.hasContactsPermission) {
                phoneUiState.update { it.copy(hasContactsPermission = true) }
            }
            return
        }

        viewModelScope.launch {
            phoneUiState.update { it.copy(hasContactsPermission = true, isLoadingContacts = true) }
            val contacts = deviceContactsRepository.fetchContacts()
            lastContactsRefreshMs = System.currentTimeMillis()
            phoneUiState.update {
                it.copy(
                    hasContactsPermission = true,
                    deviceContacts = contacts,
                    isLoadingContacts = false
                )
            }
            val currentDialer = phoneUiState.value.dialerInput
            if (currentDialer.isNotBlank()) {
                scheduleDialerContactSearch(currentDialer)
            }
        }
    }

    fun refreshDeviceCallHistory(force: Boolean = false) {
        val hasPermission = deviceCallLogRepository.hasCallLogPermission()
        if (!hasPermission) {
            lastCallHistoryRefreshMs = 0L
            phoneUiState.update {
                it.copy(
                    hasCallLogPermission = false,
                    deviceCallLogs = emptyList(),
                    isLoadingCallHistory = false
                )
            }
            return
        }

        val current = phoneUiState.value
        val now = System.currentTimeMillis()
        if (!force && (current.isLoadingCallHistory ||
                (current.deviceCallLogs.isNotEmpty() && now - lastCallHistoryRefreshMs < REFRESH_THROTTLE_MS))
        ) {
            if (!current.hasCallLogPermission) {
                phoneUiState.update { it.copy(hasCallLogPermission = true) }
            }
            return
        }

        viewModelScope.launch {
            phoneUiState.update { it.copy(hasCallLogPermission = true, isLoadingCallHistory = true) }
            val recentCalls = deviceCallLogRepository.fetchRecentCalls()
            lastCallHistoryRefreshMs = System.currentTimeMillis()
            phoneUiState.update {
                it.copy(
                    hasCallLogPermission = true,
                    deviceCallLogs = recentCalls,
                    isLoadingCallHistory = false
                )
            }
        }
    }

    fun setSpamBlockerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            spamPrefsRepository.setSpamBlockerEnabled(enabled)
            _events.emit(CallGuardEvent.SpamBlockerToggled(enabled))
        }
    }

    fun setDoNotDisturbEnabled(enabled: Boolean) {
        viewModelScope.launch {
            spamPrefsRepository.setDoNotDisturbEnabled(enabled)
            _events.emit(CallGuardEvent.DoNotDisturbToggled(enabled))
        }
    }

    fun setBlockBuiltInSpamSeries(enabled: Boolean) {
        viewModelScope.launch {
            spamPrefsRepository.setBlockBuiltInSpamSeries(enabled)
        }
    }

    fun setBlockHiddenPrivateCalls(enabled: Boolean) {
        viewModelScope.launch {
            spamPrefsRepository.setBlockHiddenPrivateCalls(enabled)
        }
    }

    fun setBlockSpoofedStirShakenCalls(enabled: Boolean) {
        viewModelScope.launch {
            spamPrefsRepository.setBlockSpoofedStirShakenCalls(enabled)
        }
    }

    fun setBlockCarrierReportedSpam(enabled: Boolean) {
        viewModelScope.launch {
            spamPrefsRepository.setBlockCarrierReportedSpam(enabled)
        }
    }

    fun setCarrierSpamAction(action: CarrierSpamAction) {
        viewModelScope.launch {
            spamPrefsRepository.setCarrierSpamAction(action)
        }
    }

    fun setSilenceOnlyMode(enabled: Boolean) {
        viewModelScope.launch {
            spamPrefsRepository.setSilenceOnlyMode(enabled)
        }
    }

    fun setRingtoneEnabled(enabled: Boolean) {
        viewModelScope.launch {
            spamPrefsRepository.setRingtoneEnabled(enabled)
        }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            spamPrefsRepository.setVibrationEnabled(enabled)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            spamPrefsRepository.setNotificationsEnabled(enabled)
        }
    }

    fun setVolumeButtonSilenceEnabled(enabled: Boolean) {
        CallSessionManager.updateHardwareButtonSettings(
            volumeSilenceEnabled = enabled,
            powerRejectEnabled = CallSessionManager.isPowerButtonRejectEnabled
        )
        viewModelScope.launch {
            spamPrefsRepository.setVolumeButtonSilenceEnabled(enabled)
        }
    }

    fun setPowerButtonRejectEnabled(enabled: Boolean) {
        CallSessionManager.updateHardwareButtonSettings(
            volumeSilenceEnabled = CallSessionManager.isVolumeButtonSilenceEnabled,
            powerRejectEnabled = enabled
        )
        viewModelScope.launch {
            spamPrefsRepository.setPowerButtonRejectEnabled(enabled)
        }
    }

    fun updateRecordAudioPermissionStatus(granted: Boolean) {
        phoneUiState.update { it.copy(hasRecordAudioPermission = granted) }
    }

    fun setCallRecordingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            spamPrefsRepository.setCallRecordingEnabled(enabled)
            _events.emit(CallGuardEvent.CallRecordingToggled(enabled))
        }
    }

    fun setAutoRecordCalls(enabled: Boolean) {
        viewModelScope.launch {
            spamPrefsRepository.setAutoRecordCalls(enabled)
        }
    }

    fun togglePlayRecording(recording: CallRecordingEntity) {
        recordingPlayer.togglePlayPause(recording.id, recording.filePath)
    }

    fun seekRecordingPlayback(positionMs: Long) {
        recordingPlayer.seekTo(positionMs)
    }

    /**
     * Runs on-device audio decoding, offline speech recognition (Android 13+ when available),
     * and local NLP summarization for a recorded call and saves the result in Room.
     */
    fun summarizeCallRecording(recording: CallRecordingEntity) {
        if (recording.id in summarizingRecordingIds.value) return
        viewModelScope.launch {
            summarizingRecordingIds.update { it + recording.id }
            try {
                val summary = onDeviceCallSummarizer.summarizeRecording(recording)
                callRecordingRepository.saveRecordingSummary(
                    recordingId = recording.id,
                    transcript = summary.transcript,
                    summaryText = summary.summaryText,
                    keyPoints = summary.keyPoints,
                    topics = summary.topics,
                    processingMode = summary.processingMode
                )
                val label = recording.callerName.ifBlank { recording.phoneNumber }
                _events.emit(CallGuardEvent.RecordingSummarized(label))
            } finally {
                summarizingRecordingIds.update { it - recording.id }
            }
        }
    }

    /**
     * Re-runs the pure on-device NLP summarizer over updated conversation transcript text.
     */
    fun resummarizeRecordingFromTranscript(
        recording: CallRecordingEntity,
        transcriptText: String
    ) {
        if (recording.id in summarizingRecordingIds.value) return
        viewModelScope.launch {
            summarizingRecordingIds.update { it + recording.id }
            try {
                val summary = onDeviceCallSummarizer.summarizeTranscriptText(recording, transcriptText)
                callRecordingRepository.saveRecordingSummary(
                    recordingId = recording.id,
                    transcript = summary.transcript,
                    summaryText = summary.summaryText,
                    keyPoints = summary.keyPoints,
                    topics = summary.topics,
                    processingMode = summary.processingMode
                )
                val label = recording.callerName.ifBlank { recording.phoneNumber }
                _events.emit(CallGuardEvent.RecordingSummarized(label))
            } finally {
                summarizingRecordingIds.update { it - recording.id }
            }
        }
    }

    fun deleteCallRecording(recording: CallRecordingEntity) {
        recordingPlayer.stopIfPlaying(recording.id)
        viewModelScope.launch {
            callRecordingRepository.deleteRecording(recording)
            val label = recording.callerName.ifBlank { recording.phoneNumber }
            _events.emit(CallGuardEvent.RecordingDeleted(label))
        }
    }

    fun clearAllCallRecordings() {
        recordingPlayer.stop()
        viewModelScope.launch {
            callRecordingRepository.clearAllRecordings()
            _events.emit(CallGuardEvent.RecordingsCleared)
        }
    }

    fun exportCallRecordingToUri(recording: CallRecordingEntity, destinationUri: Uri) {
        viewModelScope.launch {
            when (val result = callRecordingRepository.exportRecordingToUri(recording, destinationUri)) {
                is RecordingExportResult.Success -> {
                    _events.emit(CallGuardEvent.RecordingExported(result.fileName))
                }
                is RecordingExportResult.Failure -> {
                    _events.emit(CallGuardEvent.RecordingExportFailed(result.reason))
                }
            }
        }
    }

    fun updateScreeningStatus(status: CallScreeningStatus) {
        screeningStatus.value = status
    }

    fun createSuggestedBackupFileName(): String =
        localBackupExporter.createSuggestedFileName()

    /**
     * Exports blocked numbers/prefixes, call settings, blocked call history, and/or device contacts
     * to the user-selected Storage Access Framework JSON document [destinationUri].
     */
    fun exportBackupToUri(
        destinationUri: Uri,
        includeBlockedNumbers: Boolean = true,
        includeCallSettings: Boolean = true,
        includeCallHistory: Boolean = true,
        includeBlockedHistory: Boolean = true,
        includeContacts: Boolean = true
    ) {
        if (phoneUiState.value.isExportingBackup || phoneUiState.value.isRestoringBackup) return

        viewModelScope.launch {
            phoneUiState.update { it.copy(isExportingBackup = true) }
            when (
                val result = localBackupExporter.exportToUri(
                    destinationUri = destinationUri,
                    includeBlockedNumbers = includeBlockedNumbers,
                    includeCallSettings = includeCallSettings,
                    includeCallHistory = includeCallHistory,
                    includeBlockedHistory = includeBlockedHistory,
                    includeContacts = includeContacts
                )
            ) {
                is BackupExportResult.Success -> {
                    phoneUiState.update {
                        it.copy(
                            isExportingBackup = false,
                            lastBackupResult = result
                        )
                    }
                    _events.emit(CallGuardEvent.BackupExported(result))
                }
                is BackupExportResult.Failure -> {
                    phoneUiState.update { it.copy(isExportingBackup = false) }
                    _events.emit(CallGuardEvent.BackupExportFailed(result.reason))
                }
            }
        }
    }

    /**
     * Restores blocked phone numbers/prefixes, call & shield settings, call history, and blocked
     * call history from a previously exported CallGuard JSON backup document [sourceUri].
     */
    fun restoreBackupFromUri(sourceUri: Uri) {
        if (phoneUiState.value.isRestoringBackup || phoneUiState.value.isExportingBackup) return

        viewModelScope.launch {
            phoneUiState.update { it.copy(isRestoringBackup = true) }
            when (val result = localBackupExporter.restoreFromUri(sourceUri)) {
                is BackupRestoreResult.Success -> {
                    phoneUiState.update {
                        it.copy(
                            isRestoringBackup = false,
                            lastRestoreResult = result
                        )
                    }
                    if (result.restoredCallHistory > 0) {
                        refreshDeviceCallHistory(force = true)
                    }
                    _events.emit(CallGuardEvent.BackupRestored(result))
                }
                is BackupRestoreResult.Failure -> {
                    phoneUiState.update { it.copy(isRestoringBackup = false) }
                    _events.emit(CallGuardEvent.BackupRestoreFailed(result.reason))
                }
            }
        }
    }

    class Factory(
        private val prefixRepository: PrefixRepository,
        private val whitelistRepository: WhitelistRepository,
        private val callLogRepository: BlockedCallLogRepository,
        private val callRecordingRepository: CallRecordingRepository,
        private val onDeviceCallSummarizer: OnDeviceCallSummarizer,
        private val deviceCallLogRepository: DeviceCallLogRepository,
        private val deviceContactsRepository: DeviceContactsRepository,
        private val spamPrefsRepository: SpamBlockerPreferencesRepository,
        private val localBackupExporter: LocalBackupExporter,
        private val initialStatus: CallScreeningStatus,
        private val initialHasRecordAudioPermission: Boolean = false,
        private val initialBatteryOptimizationStatus: BatteryOptimizationStatus = BatteryOptimizationStatus(),
        private val initialCanUseFullScreenIntent: Boolean = true
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(CallGuardViewModel::class.java)) {
                return CallGuardViewModel(
                    prefixRepository = prefixRepository,
                    whitelistRepository = whitelistRepository,
                    callLogRepository = callLogRepository,
                    callRecordingRepository = callRecordingRepository,
                    onDeviceCallSummarizer = onDeviceCallSummarizer,
                    deviceCallLogRepository = deviceCallLogRepository,
                    deviceContactsRepository = deviceContactsRepository,
                    spamPrefsRepository = spamPrefsRepository,
                    localBackupExporter = localBackupExporter,
                    initialStatus = initialStatus,
                    initialHasRecordAudioPermission = initialHasRecordAudioPermission,
                    initialBatteryOptimizationStatus = initialBatteryOptimizationStatus,
                    initialCanUseFullScreenIntent = initialCanUseFullScreenIntent
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    companion object {
        // Avoid redundant cold-start (init + ON_RESUME) and rapid tab-switch ContentResolver queries
        private const val REFRESH_THROTTLE_MS = 4_000L
    }
}
