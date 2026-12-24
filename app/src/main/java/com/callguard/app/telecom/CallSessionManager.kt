package com.callguard.app.telecom

import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.VideoProfile
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.lang.ref.WeakReference

/**
 * Simplified Telecom call lifecycle states observed by [com.callguard.app.ui.incall.InCallActivity].
 */
enum class CallLifecycleState {
    RINGING,
    DIALING,
    CONNECTING,
    ACTIVE,
    HOLDING,
    DISCONNECTING,
    DISCONNECTED
}

/**
 * Normalized audio endpoint categories across API 33 ([CallAudioState]) and API 34+ ([CallEndpoint]).
 */
enum class CallAudioEndpointType {
    EARPIECE,
    SPEAKER,
    WIRED_HEADSET,
    BLUETOOTH,
    STREAMING
}

/**
 * Immutable UI representation of an available Telecom audio endpoint.
 */
data class CallAudioEndpointUi(
    val id: String,
    val name: String,
    val type: CallAudioEndpointType
)

/**
 * Immutable UI snapshot of the active Telecom call owned by [CallGuardInCallService].
 */
data class ActiveCallUiState(
    val phoneNumber: String,
    val callerDisplayName: String?,
    val state: CallLifecycleState,
    val isIncoming: Boolean,
    val connectTimeMillis: Long,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val audioEndpointType: CallAudioEndpointType = CallAudioEndpointType.EARPIECE,
    val availableAudioEndpoints: List<CallAudioEndpointUi> = emptyList(),
    val isRingerSilenced: Boolean = false,
    val carrierSpamLabel: String? = null,
    val simSlotInfo: SimSlotInfo? = null,
    val isRecording: Boolean = false,
    val recordingStartedAtMillis: Long = 0L,
    val recordingError: String? = null
)

/**
 * Short-lived handoff written by [PrefixCallScreeningService] when a call is silenced
 * (rather than rejected) during pre-ring screening, consumed by [CallGuardInCallService]
 * so it suppresses its local [IncomingCallRinger] and surfaces any carrier spam badge.
 */
data class ScreeningSilenceRecord(
    val normalizedDigits: String,
    val carrierSpamLabel: String?,
    val timestampMs: Long
)

/**
 * Thread-safe bridge between Android Telecom's [CallGuardInCallService] and the
 * Jetpack Compose [com.callguard.app.ui.incall.InCallActivity].
 */
object CallSessionManager {

    private const val SCREENING_SILENCE_TTL_MS = 15_000L

    private var activeCall: Call? = null
    private var serviceRef: WeakReference<CallGuardInCallService>? = null
    private val screeningSilenceLock = Any()
    private var pendingScreeningSilence: ScreeningSilenceRecord? = null

    @Volatile
    var isVolumeButtonSilenceEnabled: Boolean = true
        private set

    @Volatile
    var isPowerButtonRejectEnabled: Boolean = true
        private set

    private val _activeCallState = MutableStateFlow<ActiveCallUiState?>(null)
    val activeCallState: StateFlow<ActiveCallUiState?> = _activeCallState.asStateFlow()

    fun updateHardwareButtonSettings(
        volumeSilenceEnabled: Boolean,
        powerRejectEnabled: Boolean
    ) {
        isVolumeButtonSilenceEnabled = volumeSilenceEnabled
        isPowerButtonRejectEnabled = powerRejectEnabled
    }

    /**
     * Records that [PrefixCallScreeningService] silenced an incoming call so
     * [CallGuardInCallService] does not start its own ringtone/vibration when Telecom
     * hands the ringing call to the default dialer.
     */
    fun markCallSilencedByScreening(
        rawNumber: String?,
        carrierSpamLabel: String? = null
    ) {
        val digits = rawNumber.orEmpty().filter { it.isDigit() }
        synchronized(screeningSilenceLock) {
            pendingScreeningSilence = ScreeningSilenceRecord(
                normalizedDigits = digits,
                carrierSpamLabel = carrierSpamLabel?.takeIf { it.isNotBlank() },
                timestampMs = System.currentTimeMillis()
            )
        }
    }

    /**
     * Consumes and returns a matching recent silence handoff if [PrefixCallScreeningService]
     * just silenced this incoming call within the last [SCREENING_SILENCE_TTL_MS].
     */
    fun consumeScreeningSilenceState(rawNumber: String?): ScreeningSilenceRecord? {
        val incomingDigits = rawNumber.orEmpty().filter { it.isDigit() }
        val now = System.currentTimeMillis()
        synchronized(screeningSilenceLock) {
            val record = pendingScreeningSilence ?: return null
            if (now - record.timestampMs > SCREENING_SILENCE_TTL_MS) {
                pendingScreeningSilence = null
                return null
            }
            val matches = when {
                record.normalizedDigits.isEmpty() && incomingDigits.isEmpty() -> true
                record.normalizedDigits.isEmpty() || incomingDigits.isEmpty() -> false
                record.normalizedDigits == incomingDigits -> true
                record.normalizedDigits.length >= 7 && incomingDigits.length >= 7 -> {
                    val compareLen = minOf(10, record.normalizedDigits.length, incomingDigits.length)
                    record.normalizedDigits.takeLast(compareLen) ==
                        incomingDigits.takeLast(compareLen)
                }
                else -> false
            }
            return if (matches) {
                pendingScreeningSilence = null
                record
            } else {
                null
            }
        }
    }

    /**
     * Clears any pending screening silence record for [rawNumber] (or any expired/empty record)
     * when [PrefixCallScreeningService] explicitly allows an incoming call, preventing a
     * previously silenced call from leaking into a subsequent allowed call.
     */
    fun clearScreeningSilenceState(rawNumber: String?) {
        val incomingDigits = rawNumber.orEmpty().filter { it.isDigit() }
        val now = System.currentTimeMillis()
        synchronized(screeningSilenceLock) {
            val record = pendingScreeningSilence ?: return
            if (now - record.timestampMs > SCREENING_SILENCE_TTL_MS ||
                record.normalizedDigits == incomingDigits ||
                (record.normalizedDigits.isEmpty() && incomingDigits.isEmpty())
            ) {
                pendingScreeningSilence = null
            }
        }
    }

    fun attachService(service: CallGuardInCallService) {
        serviceRef = WeakReference(service)
    }

    fun detachService(service: CallGuardInCallService) {
        if (serviceRef?.get() === service) {
            serviceRef = null
            activeCall = null
            _activeCallState.value = null
        }
    }

    fun onCallAdded(service: CallGuardInCallService, call: Call) {
        attachService(service)
        activeCall = call
        publishCallState(call, isNewCall = true)
    }

    fun onCallUpdated(call: Call) {
        if (activeCall === call) {
            publishCallState(call, isNewCall = false)
        }
    }

    fun onCallRemoved(call: Call) {
        if (activeCall === call) {
            activeCall = null
            _activeCallState.value = null
        }
    }

    @Suppress("DEPRECATION")
    fun onAudioStateChanged(audioState: CallAudioState) {
        val mappedType = mapAudioRouteToEndpointType(audioState.route)
        val isSpeaker = mappedType == CallAudioEndpointType.SPEAKER
        _activeCallState.update { current ->
            current?.copy(
                isMuted = audioState.isMuted,
                isSpeakerOn = isSpeaker,
                audioEndpointType = mappedType
            )
        }
    }

    fun onMuteStateChanged(isMuted: Boolean) {
        _activeCallState.update { current ->
            current?.copy(isMuted = isMuted)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun onCallEndpointChanged(endpoint: CallEndpoint) {
        val mappedType = mapCallEndpointType(endpoint.endpointType)
        _activeCallState.update { current ->
            current?.copy(
                isSpeakerOn = mappedType == CallAudioEndpointType.SPEAKER,
                audioEndpointType = mappedType
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun onAvailableCallEndpointsChanged(endpoints: List<CallEndpoint>) {
        val mappedList = endpoints.map { endpoint ->
            CallAudioEndpointUi(
                id = endpoint.identifier.toString(),
                name = endpoint.endpointName.toString(),
                type = mapCallEndpointType(endpoint.endpointType)
            )
        }
        _activeCallState.update { current ->
            current?.copy(availableAudioEndpoints = mappedList)
        }
    }

    fun onRecordingStateChanged(
        isRecording: Boolean,
        startedAtMillis: Long = 0L,
        errorMessage: String? = null
    ) {
        _activeCallState.update { current ->
            current?.copy(
                isRecording = isRecording,
                recordingStartedAtMillis = if (isRecording) startedAtMillis else 0L,
                recordingError = errorMessage
            )
        }
    }

    fun onCarrierSpamDetected(label: String, silenced: Boolean) {
        val cleanLabel = label.trim().ifEmpty { return }
        _activeCallState.update { current ->
            current?.copy(
                carrierSpamLabel = cleanLabel,
                isRingerSilenced = if (current.state == CallLifecycleState.RINGING) {
                    silenced || current.isRingerSilenced
                } else {
                    current.isRingerSilenced
                }
            )
        }
    }

    fun answerCall() {
        activeCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun rejectOrDisconnectCall() {
        val call = activeCall ?: return
        val currentState = extractCallState(call)
        if (currentState == Call.STATE_RINGING) {
            call.reject(Call.REJECT_REASON_DECLINED)
        } else {
            call.disconnect()
        }
    }

    /**
     * Silences the active incoming call ringtone and vibration without rejecting the call
     * (e.g., when the user presses a hardware Volume button while ringing).
     */
    fun silenceRinger(): Boolean {
        val current = _activeCallState.value ?: return false
        if (current.state != CallLifecycleState.RINGING) return false
        serviceRef?.get()?.silenceIncomingRinger()
        onRingerSilenced()
        return true
    }

    fun onRingerSilenced() {
        _activeCallState.update { current ->
            if (current?.state == CallLifecycleState.RINGING) {
                current.copy(isRingerSilenced = true)
            } else {
                current
            }
        }
    }

    fun toggleMute() {
        val service = serviceRef?.get() ?: return
        val currentlyMuted = _activeCallState.value?.isMuted ?: false
        service.setMuted(!currentlyMuted)
    }

    fun toggleSpeaker() {
        val service = serviceRef?.get() ?: return
        val currentState = _activeCallState.value
        val currentType = currentState?.audioEndpointType ?: CallAudioEndpointType.EARPIECE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            service.toggleOrCycleCallEndpoint(currentType)
        } else {
            @Suppress("DEPRECATION")
            val targetRoute = if (currentType == CallAudioEndpointType.SPEAKER) {
                CallAudioState.ROUTE_WIRED_OR_EARPIECE
            } else {
                CallAudioState.ROUTE_SPEAKER
            }
            @Suppress("DEPRECATION")
            service.setAudioRoute(targetRoute)
        }
    }

    fun toggleHold() {
        val call = activeCall ?: return
        when (extractCallState(call)) {
            Call.STATE_HOLDING -> call.unhold()
            Call.STATE_ACTIVE -> call.hold()
        }
    }

    fun toggleRecording() {
        val service = serviceRef?.get() ?: return
        service.toggleCallRecording()
    }

    fun playDtmfDigit(digit: Char) {
        val call = activeCall ?: return
        call.playDtmfTone(digit)
        call.stopDtmfTone()
    }

    private fun publishCallState(call: Call, isNewCall: Boolean) {
        val details = call.details
        val rawNumber = details?.handle?.schemeSpecificPart.orEmpty().trim()
        val callerName = details?.callerDisplayName?.takeIf { it.isNotBlank() }
        val callState = mapTelecomState(extractCallState(call))
        val isIncoming = details?.callDirection == Call.Details.DIRECTION_INCOMING
        val previous = if (isNewCall) null else _activeCallState.value
        val connectTime = when {
            details != null && details.connectTimeMillis > 0L -> details.connectTimeMillis
            callState == CallLifecycleState.ACTIVE && (previous?.connectTimeMillis ?: 0L) == 0L ->
                System.currentTimeMillis()
            else -> previous?.connectTimeMillis ?: 0L
        }

        val resolvedSimInfo = serviceRef?.get()?.let { service ->
            SimSlotResolver.resolveForCall(service.applicationContext, details)
        } ?: previous?.simSlotInfo

        _activeCallState.value = ActiveCallUiState(
            phoneNumber = rawNumber.ifEmpty { "Unknown Caller" },
            callerDisplayName = callerName,
            state = callState,
            isIncoming = isIncoming,
            connectTimeMillis = connectTime,
            isMuted = previous?.isMuted ?: false,
            isSpeakerOn = previous?.isSpeakerOn ?: false,
            audioEndpointType = previous?.audioEndpointType ?: CallAudioEndpointType.EARPIECE,
            availableAudioEndpoints = previous?.availableAudioEndpoints ?: emptyList(),
            isRingerSilenced = if (callState == CallLifecycleState.RINGING) {
                previous?.isRingerSilenced ?: false
            } else {
                false
            },
            carrierSpamLabel = previous?.carrierSpamLabel,
            simSlotInfo = resolvedSimInfo,
            isRecording = previous?.isRecording ?: false,
            recordingStartedAtMillis = previous?.recordingStartedAtMillis ?: 0L,
            recordingError = previous?.recordingError
        )
    }

    private fun extractCallState(call: Call): Int = call.details.state

    internal fun mapCallEndpointType(endpointType: Int): CallAudioEndpointType {
        return when (endpointType) {
            CallEndpoint.TYPE_SPEAKER -> CallAudioEndpointType.SPEAKER
            CallEndpoint.TYPE_BLUETOOTH -> CallAudioEndpointType.BLUETOOTH
            CallEndpoint.TYPE_WIRED_HEADSET -> CallAudioEndpointType.WIRED_HEADSET
            CallEndpoint.TYPE_STREAMING -> CallAudioEndpointType.STREAMING
            else -> CallAudioEndpointType.EARPIECE
        }
    }

    @Suppress("DEPRECATION")
    internal fun mapAudioRouteToEndpointType(route: Int): CallAudioEndpointType {
        return when (route) {
            CallAudioState.ROUTE_SPEAKER -> CallAudioEndpointType.SPEAKER
            CallAudioState.ROUTE_BLUETOOTH -> CallAudioEndpointType.BLUETOOTH
            CallAudioState.ROUTE_WIRED_HEADSET -> CallAudioEndpointType.WIRED_HEADSET
            CallAudioState.ROUTE_STREAMING -> CallAudioEndpointType.STREAMING
            else -> CallAudioEndpointType.EARPIECE
        }
    }

    /**
     * Picks the next audio endpoint when the user taps the audio route control.
     * - With 2 routes (e.g., Earpiece & Speaker): toggles between them.
     * - With Bluetooth/additional routes: cycles cleanly through available endpoints.
     */
    internal fun chooseNextAudioEndpointType(
        current: CallAudioEndpointType,
        available: List<CallAudioEndpointType>
    ): CallAudioEndpointType {
        val unique = available.distinct()
        if (unique.isEmpty()) {
            return if (current == CallAudioEndpointType.SPEAKER) {
                CallAudioEndpointType.EARPIECE
            } else {
                CallAudioEndpointType.SPEAKER
            }
        }
        val currentIdx = unique.indexOf(current)
        if (currentIdx == -1) {
            return unique.firstOrNull { it != current } ?: unique.first()
        }
        return unique[(currentIdx + 1) % unique.size]
    }

    internal fun mapTelecomState(telecomState: Int): CallLifecycleState {
        return when (telecomState) {
            Call.STATE_RINGING -> CallLifecycleState.RINGING
            Call.STATE_DIALING -> CallLifecycleState.DIALING
            Call.STATE_CONNECTING,
            Call.STATE_SELECT_PHONE_ACCOUNT -> CallLifecycleState.CONNECTING
            Call.STATE_ACTIVE -> CallLifecycleState.ACTIVE
            Call.STATE_HOLDING -> CallLifecycleState.HOLDING
            Call.STATE_DISCONNECTING -> CallLifecycleState.DISCONNECTING
            Call.STATE_DISCONNECTED -> CallLifecycleState.DISCONNECTED
            else -> CallLifecycleState.CONNECTING
        }
    }
}
