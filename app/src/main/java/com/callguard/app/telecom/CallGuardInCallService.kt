package com.callguard.app.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.OutcomeReceiver
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.Connection
import android.telecom.DisconnectCause
import android.telecom.InCallService
import android.telecom.TelecomManager
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.callguard.app.data.local.BlockedCallLogEntity
import com.callguard.app.data.local.CallGuardDatabase
import com.callguard.app.data.local.CallRecordingEntity
import com.callguard.app.data.local.CallScreeningActionType
import com.callguard.app.data.repository.BlockedCallLogRepository
import com.callguard.app.data.repository.CallRecordingRepository
import com.callguard.app.data.repository.CarrierSpamAction
import com.callguard.app.data.repository.DeviceContactsRepository
import com.callguard.app.data.repository.SpamBlockerPreferencesRepository
import com.callguard.app.data.repository.SpamBlockerSettings
import com.callguard.app.data.repository.WhitelistRepository
import com.callguard.app.ml.SpamMlAnalysisService
import com.callguard.app.ui.incall.InCallActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Android Telecom [InCallService] implementation giving CallGuard complete ownership of
 * incoming and outgoing call states, ringtone, vibration, call recording, call notifications,
 * and UI once the user grants [android.app.role.RoleManager.ROLE_DIALER].
 */
class CallGuardInCallService : InCallService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val callCallbacks = mutableMapOf<Call, Call.Callback>()
    private val ringingCalls = mutableSetOf<Call>()
    private val silencedRingingCalls = mutableSetOf<Call>()
    private val autoRecordAttemptedCalls = mutableSetOf<Call>()
    private val carrierSpamHandledCalls = mutableSetOf<Call>()
    private var isPowerReceiverRegistered = false
    private var isVolumeReceiverRegistered = false
    private var ringerStartedElapsedMs = 0L
    private var ringerModeAtRingStart = AudioManager.RINGER_MODE_NORMAL
    private var cachedEndpoints: List<CallEndpoint> = emptyList()

    /**
     * Listens for [Intent.ACTION_SCREEN_OFF] strictly while an incoming call is ringing.
     * Because [InCallActivity] holds FLAG_KEEP_SCREEN_ON and turns the screen on for incoming calls,
     * a screen-off transition while ringing indicates a physical Power button press and rejects the call.
     */
    private val powerButtonScreenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_SCREEN_OFF) return
            if (ringingCalls.isEmpty()) return
            if (!CallSessionManager.isPowerButtonRejectEnabled) return

            Log.i(TAG, "Power button pressed while ringing — rejecting incoming call")
            ringer.stop()
            CallSessionManager.rejectOrDisconnectCall()
        }
    }

    /**
     * Fallback listener for physical Volume Up/Down presses on Android devices or OEM builds
     * where volume keys change stream volume / ringer mode directly instead of dispatching to
     * [InCallService.onSilenceRinger] or [InCallActivity.dispatchKeyEvent] (for example, on
     * pre-Android 10 devices or when an incoming call is shown as a heads-up notification).
     *
     * Registered strictly AFTER [IncomingCallRinger.start] begins and filtered via
     * [VolumeSilenceBroadcastFilter] so Telecom call-setup audio routing and sticky ringer-mode
     * broadcasts can never auto-silence a legitimate incoming call.
     */
    private val volumeButtonSilenceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (isInitialStickyBroadcast) return
            if (ringingCalls.isEmpty()) return
            if (!CallSessionManager.isVolumeButtonSilenceEnabled) return
            if (ringerStartedElapsedMs == 0L) return

            val elapsedSinceRingStart = SystemClock.elapsedRealtime() - ringerStartedElapsedMs
            when (intent?.action) {
                ACTION_VOLUME_CHANGED -> {
                    val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
                    val newVolume = intent.getIntExtra(EXTRA_VOLUME_STREAM_VALUE, -1)
                    val prevVolume = intent.getIntExtra(EXTRA_PREV_VOLUME_STREAM_VALUE, -1)
                    if (VolumeSilenceBroadcastFilter.shouldSilenceOnVolumeChanged(
                            streamType = streamType,
                            newVolume = newVolume,
                            prevVolume = prevVolume,
                            elapsedSinceRingerStartMs = elapsedSinceRingStart
                        )
                    ) {
                        Log.i(TAG, "Ring volume key change detected while ringing — silencing incoming call")
                        silenceIncomingRinger()
                    }
                }
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    val newMode = intent.getIntExtra(
                        AudioManager.EXTRA_RINGER_MODE,
                        AudioManager.RINGER_MODE_NORMAL
                    )
                    if (VolumeSilenceBroadcastFilter.shouldSilenceOnRingerModeChanged(
                            newMode = newMode,
                            initialModeAtRingStart = ringerModeAtRingStart,
                            elapsedSinceRingerStartMs = elapsedSinceRingStart
                        )
                    ) {
                        Log.i(TAG, "Ringer mode changed to $newMode while ringing — silencing incoming call")
                        silenceIncomingRinger()
                    }
                }
            }
        }
    }

    private val ringer: IncomingCallRinger by lazy {
        IncomingCallRinger(applicationContext)
    }

    private val audioRecorder: CallAudioRecorder by lazy {
        CallAudioRecorder(applicationContext)
    }

    private val recordingRepository: CallRecordingRepository by lazy {
        val db = CallGuardDatabase.getInstance(applicationContext)
        CallRecordingRepository(applicationContext, db.callRecordingDao())
    }

    private val prefsRepository: SpamBlockerPreferencesRepository by lazy {
        SpamBlockerPreferencesRepository(applicationContext)
    }

    private val blockedCallLogRepository: BlockedCallLogRepository by lazy {
        val db = CallGuardDatabase.getInstance(applicationContext)
        BlockedCallLogRepository(db.blockedCallLogDao())
    }

    private val deviceContactsRepository: DeviceContactsRepository by lazy {
        DeviceContactsRepository(applicationContext)
    }

    private val whitelistRepository: WhitelistRepository by lazy {
        val db = CallGuardDatabase.getInstance(applicationContext)
        WhitelistRepository(db.whitelistedCallerDao())
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        Log.i(TAG, "onCallAdded: handle=${call.details?.handle}")

        val initialState = extractCallState(call)
        if (initialState == Call.STATE_RINGING) {
            ringingCalls.add(call)
        }

        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                Log.i(TAG, "onStateChanged: state=$state")
                CallSessionManager.onCallUpdated(call)
                handleCallStateTransition(call, state)
            }

            override fun onDetailsChanged(call: Call, details: Call.Details) {
                CallSessionManager.onCallUpdated(call)
                syncActiveCallNotification()
                if (extractCallState(call) == Call.STATE_RINGING) {
                    serviceScope.launch {
                        val settings = prefsRepository.getCurrentSettings()
                        evaluateCarrierSpamWhileRinging(call, settings)
                    }
                }
            }
        }

        callCallbacks[call] = callback
        call.registerCallback(callback)
        CallSessionManager.onCallAdded(this, call)

        handleCallStateTransition(call, initialState)
        launchInCallUi()
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        Log.i(TAG, "onCallRemoved: handle=${call.details?.handle}")

        callCallbacks.remove(call)?.let { callback ->
            call.unregisterCallback(callback)
        }
        ringingCalls.remove(call)
        silencedRingingCalls.remove(call)
        if (ringingCalls.isEmpty()) {
            unregisterRingingReceivers()
        }
        autoRecordAttemptedCalls.remove(call)
        carrierSpamHandledCalls.remove(call)
        ringer.stop()
        stopAndPersistActiveRecording()

        CallSessionManager.onCallRemoved(call)
        CallNotificationManager.cancelCallNotification(applicationContext)
    }

    /**
     * Invoked by Android Telecom (API 29+) whenever the system silences the ringer — most
     * notably when the user presses Volume Up or Volume Down during an incoming call while
     * `IN_CALL_SERVICE_RINGING=true` is declared in AndroidManifest.xml.
     * Because `PhoneWindowManager` consumes Volume keys at the OS level during ringing calls
     * before `InCallActivity.dispatchKeyEvent()` sees them, overriding this callback is
     * essential to stop [IncomingCallRinger].
     */
    override fun onSilenceRinger() {
        super.onSilenceRinger()
        if (ringingCalls.isEmpty()) return
        if (CallSessionManager.isVolumeButtonSilenceEnabled ||
            CallSessionManager.activeCallState.value?.isRingerSilenced == true
        ) {
            Log.i(TAG, "onSilenceRinger() invoked by Android Telecom — stopping ringer")
            silencedRingingCalls.addAll(ringingCalls)
            ringerStartedElapsedMs = 0L
            ringer.stop()
            CallSessionManager.onRingerSilenced()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        @Suppress("DEPRECATION")
        super.onCallAudioStateChanged(audioState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Audio endpoint routing is handled by onCallEndpointChanged on API 34+;
            // still keep mute state synchronized here.
            CallSessionManager.onMuteStateChanged(audioState.isMuted)
        } else {
            CallSessionManager.onAudioStateChanged(audioState)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        CallSessionManager.onCallEndpointChanged(callEndpoint)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: MutableList<CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        cachedEndpoints = availableEndpoints.toList()
        CallSessionManager.onAvailableCallEndpointsChanged(cachedEndpoints)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun toggleOrCycleCallEndpoint(currentType: CallAudioEndpointType) {
        val available = cachedEndpoints
        if (available.isEmpty()) {
            Log.w(TAG, "No CallEndpoints available yet for audio route switch")
            return
        }
        val orderedTypes = available.map { CallSessionManager.mapCallEndpointType(it.endpointType) }
        val targetType = CallSessionManager.chooseNextAudioEndpointType(currentType, orderedTypes)
        val targetEndpoint = available.firstOrNull {
            CallSessionManager.mapCallEndpointType(it.endpointType) == targetType
        } ?: available.first()
        requestCallEndpointChange(
            targetEndpoint,
            ContextCompat.getMainExecutor(this),
            object : OutcomeReceiver<Void, CallEndpointException> {
                override fun onResult(result: Void?) {
                    Log.i(TAG, "Switched call endpoint to ${targetEndpoint.endpointName}")
                }

                override fun onError(error: CallEndpointException) {
                    Log.w(TAG, "CallEndpoint switch failed: ${error.message}")
                }
            }
        )
    }

    override fun onUnbind(intent: Intent): Boolean {
        callCallbacks.forEach { (call, callback) ->
            call.unregisterCallback(callback)
        }
        callCallbacks.clear()
        ringingCalls.clear()
        silencedRingingCalls.clear()
        unregisterRingingReceivers()
        autoRecordAttemptedCalls.clear()
        carrierSpamHandledCalls.clear()
        ringer.stop()
        stopAndPersistActiveRecording()
        cachedEndpoints = emptyList()
        CallNotificationManager.cancelCallNotification(applicationContext)
        CallSessionManager.detachService(this)
        serviceScope.coroutineContext.cancelChildren()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        unregisterRingingReceivers()
        serviceScope.cancel()
        persistenceScope.cancel()
        super.onDestroy()
    }

    /**
     * Immediately stops CallGuard's incoming ringtone and vibration (and requests Telecom
     * to silence any system ringer) without disconnecting the incoming call.
     */
    fun silenceIncomingRinger() {
        silencedRingingCalls.addAll(ringingCalls)
        ringerStartedElapsedMs = 0L
        unregisterVolumeSilenceReceiver()
        ringer.stop()
        CallSessionManager.onRingerSilenced()
        runCatching {
            getSystemService(TelecomManager::class.java)?.silenceRinger()
        }
    }

    private fun registerPowerButtonReceiver() {
        if (isPowerReceiverRegistered) return
        runCatching {
            ContextCompat.registerReceiver(
                this,
                powerButtonScreenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            isPowerReceiverRegistered = true
        }.onFailure { err ->
            Log.w(TAG, "Unable to register power button screen-off receiver", err)
        }
    }

    private fun registerVolumeSilenceReceiver() {
        ringerStartedElapsedMs = SystemClock.elapsedRealtime()
        ringerModeAtRingStart = getSystemService(AudioManager::class.java)?.ringerMode
            ?: AudioManager.RINGER_MODE_NORMAL
        if (isVolumeReceiverRegistered) return
        runCatching {
            ContextCompat.registerReceiver(
                this,
                volumeButtonSilenceReceiver,
                IntentFilter().apply {
                    addAction(ACTION_VOLUME_CHANGED)
                    addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
                },
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            isVolumeReceiverRegistered = true
        }.onFailure { err ->
            Log.w(TAG, "Unable to register volume button silence receiver", err)
        }
    }

    private fun unregisterVolumeSilenceReceiver() {
        ringerStartedElapsedMs = 0L
        if (!isVolumeReceiverRegistered) return
        runCatching {
            unregisterReceiver(volumeButtonSilenceReceiver)
        }
        isVolumeReceiverRegistered = false
    }

    private fun unregisterRingingReceivers() {
        unregisterVolumeSilenceReceiver()
        if (!isPowerReceiverRegistered) return
        runCatching {
            unregisterReceiver(powerButtonScreenOffReceiver)
        }
        isPowerReceiverRegistered = false
    }

    /**
     * Toggles manual call recording during an active/outgoing call from [InCallActivity].
     */
    fun toggleCallRecording() {
        val currentCall = CallSessionManager.activeCallState.value ?: return
        if (audioRecorder.isRecording) {
            stopAndPersistActiveRecording()
            syncActiveCallNotification()
        } else {
            startRecordingForCall(
                phoneNumber = currentCall.phoneNumber,
                callerName = currentCall.callerDisplayName,
                isIncoming = currentCall.isIncoming
            )
        }
    }

    private fun startRecordingForCall(
        phoneNumber: String,
        callerName: String?,
        isIncoming: Boolean
    ) {
        when (
            val result = audioRecorder.startRecording(
                phoneNumber = phoneNumber,
                callerName = callerName,
                isIncoming = isIncoming
            )
        ) {
            is StartRecordingResult.Started -> {
                CallSessionManager.onRecordingStateChanged(
                    isRecording = true,
                    startedAtMillis = result.startedAtMillis,
                    errorMessage = null
                )
                syncActiveCallNotification()
            }
            StartRecordingResult.MissingPermission -> {
                CallSessionManager.onRecordingStateChanged(
                    isRecording = false,
                    errorMessage = "Microphone permission is required to record calls."
                )
            }
            is StartRecordingResult.Failed -> {
                CallSessionManager.onRecordingStateChanged(
                    isRecording = false,
                    errorMessage = result.reason
                )
            }
        }
    }

    private fun stopAndPersistActiveRecording() {
        if (!audioRecorder.isRecording) {
            CallSessionManager.onRecordingStateChanged(isRecording = false)
            return
        }
        val completed = audioRecorder.stopRecording()
        CallSessionManager.onRecordingStateChanged(isRecording = false)
        if (completed != null) {
            persistenceScope.launch {
                runCatching {
                    recordingRepository.saveRecording(
                        CallRecordingEntity(
                            phoneNumber = completed.phoneNumber,
                            callerName = completed.callerName,
                            isIncoming = completed.isIncoming,
                            filePath = completed.filePath,
                            fileName = completed.fileName,
                            durationMillis = completed.durationMillis,
                            fileSizeBytes = completed.fileSizeBytes,
                            recordedAt = completed.recordedAt
                        )
                    )
                }.onFailure { err ->
                    Log.e(TAG, "Failed to save call recording metadata to Room", err)
                }
            }
        }
    }

    private fun handleCallStateTransition(call: Call, state: Int) {
        when (state) {
            Call.STATE_RINGING -> {
                ringingCalls.add(call)
                registerPowerButtonReceiver()

                // Check if PrefixCallScreeningService already silenced this incoming call
                val rawNumber = call.details?.handle?.schemeSpecificPart
                val screeningSilence = CallSessionManager.consumeScreeningSilenceState(rawNumber)
                if (screeningSilence != null) {
                    silenceIncomingRinger()
                    if (!screeningSilence.carrierSpamLabel.isNullOrBlank()) {
                        carrierSpamHandledCalls.add(call)
                        CallSessionManager.onCarrierSpamDetected(
                            label = screeningSilence.carrierSpamLabel,
                            silenced = true
                        )
                    }
                }

                serviceScope.launch {
                    val settings = prefsRepository.getCurrentSettings()
                    CallSessionManager.updateHardwareButtonSettings(
                        volumeSilenceEnabled = settings.volumeButtonSilenceEnabled,
                        powerRejectEnabled = settings.powerButtonRejectEnabled
                    )

                    // Inspect Telecom details for carrier-reported spam (handles late CNAP
                    // labels or devices where CallScreeningService was bypassed).
                    val rejectedAsCarrierSpam = evaluateCarrierSpamWhileRinging(call, settings)
                    if (rejectedAsCarrierSpam) {
                        return@launch
                    }

                    // Re-verify call is still ringing and was not silenced by screening,
                    // carrier spam action, Telecom onSilenceRinger, or hardware Volume button.
                    val isAlreadySilenced = screeningSilence != null ||
                        call in silencedRingingCalls ||
                        CallSessionManager.activeCallState.value?.isRingerSilenced == true
                    if (extractCallState(call) == Call.STATE_RINGING) {
                        if (!isAlreadySilenced) {
                            ringer.start(
                                enableRingtone = settings.ringtoneEnabled,
                                enableVibration = settings.vibrationEnabled
                            )
                            registerVolumeSilenceReceiver()
                        }
                        if (settings.notificationsEnabled) {
                            CallSessionManager.activeCallState.value?.let { callState ->
                                CallNotificationManager.showCallNotification(
                                    applicationContext,
                                    callState
                                )
                            }
                        }
                    }
                }
            }

            Call.STATE_ACTIVE -> {
                ringingCalls.remove(call)
                silencedRingingCalls.remove(call)
                if (ringingCalls.isEmpty()) unregisterRingingReceivers()
                ringer.stop()
                if (autoRecordAttemptedCalls.add(call)) {
                    serviceScope.launch {
                        val settings = prefsRepository.getCurrentSettings()
                        if (settings.callRecordingEnabled &&
                            settings.autoRecordCalls &&
                            extractCallState(call) == Call.STATE_ACTIVE &&
                            !audioRecorder.isRecording
                        ) {
                            val current = CallSessionManager.activeCallState.value
                            startRecordingForCall(
                                phoneNumber = current?.phoneNumber
                                    ?: call.details?.handle?.schemeSpecificPart.orEmpty(),
                                callerName = current?.callerDisplayName
                                    ?: call.details?.callerDisplayName,
                                isIncoming = current?.isIncoming ?: true
                            )
                        }
                    }
                }
                syncActiveCallNotification()
            }

            Call.STATE_DIALING,
            Call.STATE_CONNECTING,
            Call.STATE_HOLDING -> {
                ringingCalls.remove(call)
                silencedRingingCalls.remove(call)
                if (ringingCalls.isEmpty()) unregisterRingingReceivers()
                ringer.stop()
                syncActiveCallNotification()
            }

            Call.STATE_DISCONNECTING,
            Call.STATE_DISCONNECTED -> {
                val wasUnansweredIncoming = ringingCalls.remove(call)
                silencedRingingCalls.remove(call)
                if (ringingCalls.isEmpty()) unregisterRingingReceivers()
                autoRecordAttemptedCalls.remove(call)
                carrierSpamHandledCalls.remove(call)
                ringer.stop()
                stopAndPersistActiveRecording()
                CallNotificationManager.cancelCallNotification(applicationContext)

                val disconnectCode = call.details?.disconnectCause?.code
                if (wasUnansweredIncoming && disconnectCode == DisconnectCause.MISSED) {
                    val baseCallerLabel = call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
                        ?: call.details?.handle?.schemeSpecificPart?.takeIf { it.isNotBlank() }
                        ?: "Unknown Caller"
                    val missedSim = SimSlotResolver.resolveForCall(applicationContext, call.details)
                        ?: CallSessionManager.activeCallState.value?.simSlotInfo
                    val callerLabel = if (missedSim != null) {
                        "$baseCallerLabel (${missedSim.shortLabel})"
                    } else {
                        baseCallerLabel
                    }
                    serviceScope.launch {
                        val settings = prefsRepository.getCurrentSettings()
                        if (settings.notificationsEnabled) {
                            CallNotificationManager.showMissedCallNotification(
                                applicationContext,
                                callerLabel
                            )
                        }
                    }
                }
            }
        }
    }

    private fun syncActiveCallNotification() {
        val currentState = CallSessionManager.activeCallState.value ?: return
        if (currentState.state == CallLifecycleState.DISCONNECTED ||
            currentState.state == CallLifecycleState.DISCONNECTING
        ) {
            CallNotificationManager.cancelCallNotification(applicationContext)
            return
        }
        serviceScope.launch {
            val settings = prefsRepository.getCurrentSettings()
            if (settings.notificationsEnabled) {
                CallNotificationManager.showCallNotification(applicationContext, currentState)
            }
        }
    }

    /**
     * Checks [Call.Details] while ringing for carrier-reported spam CNAP/IMS flags.
     *
     * @return `true` if the incoming call was actively rejected/blocked (caller should NOT
     * start the ringer); `false` if the call remains ringing (either normal or silenced).
     */
    private suspend fun evaluateCarrierSpamWhileRinging(
        call: Call,
        settings: SpamBlockerSettings
    ): Boolean {
        if (extractCallState(call) != Call.STATE_RINGING) return false
        if (!settings.isSpamBlockerEnabled || !settings.blockCarrierReportedSpam) return false
        if (call in carrierSpamHandledCalls) return false

        val details = call.details
        val rawNumber = details?.handle?.schemeSpecificPart
        val isHiddenOrPrivate = details == null ||
            details.handlePresentation == TelecomManager.PRESENTATION_RESTRICTED ||
            details.handlePresentation == TelecomManager.PRESENTATION_UNKNOWN ||
            details.handlePresentation == TelecomManager.PRESENTATION_PAYPHONE ||
            rawNumber.isNullOrBlank()
        val isStirShakenFailed =
            details?.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED

        val matchedContactName = if (!isHiddenOrPrivate && !rawNumber.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                deviceContactsRepository.lookupContactDisplayName(rawNumber)
            }
        } else {
            null
        }
        val isCallerInContacts = matchedContactName != null

        val activeWhitelist = withContext(Dispatchers.IO) {
            whitelistRepository.getActiveEntries()
        }
        val attestedBusiness = WhitelistMatcher.extractAttestedBusinessIdentity(details)
        val whitelistedMatch = WhitelistMatcher.findMatchingWhitelistEntry(
            rawIncomingNumber = rawNumber,
            isHiddenOrPrivateCaller = isHiddenOrPrivate,
            isStirShakenVerificationFailed = isStirShakenFailed,
            activeWhitelistEntries = activeWhitelist,
            trustMode = settings.whitelistTrustMode,
            isCallerInContacts = isCallerInContacts,
            matchedContactName = matchedContactName,
            attestedBusinessName = attestedBusiness.businessName,
            isBusinessIdentityNetworkAttested = attestedBusiness.isNetworkAttested
        )
        if (whitelistedMatch != null) {
            Log.i(TAG, "Allowing whitelisted transactional caller '${whitelistedMatch.displayName}'")
            return false
        }

        val report = CarrierSpamDetector.extractFromCallDetails(
            callDetails = details,
            isCallerInContacts = isCallerInContacts
        )
        if (!report.isCarrierSpam) return false
        if (extractCallState(call) != Call.STATE_RINGING) return false

        carrierSpamHandledCalls.add(call)
        val shouldSilenceOnly = settings.silenceOnlyMode ||
            settings.carrierSpamAction == CarrierSpamAction.SILENCE

        val mlAnalysis = SpamMlAnalysisService.analyzeNumber(
            rawNumber = rawNumber,
            activeManualPrefixes = emptyList(),
            isHiddenOrPrivate = rawNumber.isNullOrBlank(),
            isStirShakenFailed = isStirShakenFailed,
            isKnownContact = false,
            isCarrierReportedSpam = true,
            carrierSpamLabel = report.reportedLabel
        )

        if (shouldSilenceOnly) {
            Log.i(TAG, "Silencing carrier-reported spam call (${report.reportedLabel})")
            silenceIncomingRinger()
            CallSessionManager.onCarrierSpamDetected(
                label = report.reportedLabel,
                silenced = true
            )
            syncActiveCallNotification()
            persistenceScope.launch {
                runCatching {
                    val logged = blockedCallLogRepository.logBlockedCall(
                        incomingRawNumber = rawNumber,
                        matchedPrefix = BlockedCallLogEntity.CARRIER_SPAM_PREFIX_KEY,
                        reasonLabel = "${report.reportedLabel} (Silenced)",
                        spamProbability = mlAnalysis.probabilityPercent,
                        mlReason = mlAnalysis.topReason,
                        actionTaken = CallScreeningActionType.SILENCED,
                        carrierSpamLabel = report.reportedLabel
                    )
                    if (settings.notificationsEnabled) {
                        CallNotificationManager.showCarrierSpamTreatedNotification(
                            context = applicationContext,
                            phoneNumber = logged.phoneNumber,
                            carrierLabel = report.reportedLabel,
                            wasSilenced = true
                        )
                    }
                }.onFailure { err ->
                    Log.e(TAG, "Failed to log silenced carrier spam call into Room", err)
                }
            }
            return false
        }

        Log.i(TAG, "Blocking carrier-reported spam call (${report.reportedLabel})")
        ringer.stop()
        call.reject(Call.REJECT_REASON_DECLINED)

        persistenceScope.launch {
            runCatching {
                val logged = blockedCallLogRepository.logBlockedCall(
                    incomingRawNumber = rawNumber,
                    matchedPrefix = BlockedCallLogEntity.CARRIER_SPAM_PREFIX_KEY,
                    reasonLabel = report.reportedLabel,
                    spamProbability = mlAnalysis.probabilityPercent,
                    mlReason = mlAnalysis.topReason,
                    actionTaken = CallScreeningActionType.BLOCKED,
                    carrierSpamLabel = report.reportedLabel
                )
                if (settings.notificationsEnabled) {
                    CallNotificationManager.showCarrierSpamTreatedNotification(
                        context = applicationContext,
                        phoneNumber = logged.phoneNumber,
                        carrierLabel = report.reportedLabel,
                        wasSilenced = false
                    )
                }
            }.onFailure { err ->
                Log.e(TAG, "Failed to log carrier-reported spam call into Room", err)
            }
        }
        return true
    }

    private fun extractCallState(call: Call): Int = call.details.state

    private fun launchInCallUi() {
        val intent = Intent(applicationContext, InCallActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
        }
        runCatching {
            startActivity(intent)
        }.onFailure { err ->
            Log.w(TAG, "Direct InCallActivity launch blocked; relying on CallStyle full-screen intent", err)
        }
    }

    companion object {
        private const val TAG = "CallGuardInCallService"
        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        private const val EXTRA_VOLUME_STREAM_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"
        private const val EXTRA_PREV_VOLUME_STREAM_VALUE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE"
    }
}

/**
 * Pure JVM-testable filter deciding whether an Android audio/ringer broadcast represents an
 * intentional user Volume key press while ringing rather than a spurious call-setup or sticky
 * broadcast.
 */
internal object VolumeSilenceBroadcastFilter {

    const val VOLUME_BROADCAST_GUARD_MS = 500L

    fun shouldSilenceOnVolumeChanged(
        streamType: Int,
        newVolume: Int,
        prevVolume: Int,
        elapsedSinceRingerStartMs: Long
    ): Boolean {
        if (elapsedSinceRingerStartMs < VOLUME_BROADCAST_GUARD_MS) return false
        val isRingerStream = streamType == AudioManager.STREAM_RING ||
            streamType == AudioManager.STREAM_NOTIFICATION
        if (!isRingerStream) return false
        if (newVolume < 0 || prevVolume < 0) return false
        return newVolume != prevVolume
    }

    fun shouldSilenceOnRingerModeChanged(
        newMode: Int,
        initialModeAtRingStart: Int,
        elapsedSinceRingerStartMs: Long
    ): Boolean {
        if (elapsedSinceRingerStartMs < VOLUME_BROADCAST_GUARD_MS) return false
        if (newMode == initialModeAtRingStart) return false
        return newMode == AudioManager.RINGER_MODE_SILENT ||
            newMode == AudioManager.RINGER_MODE_VIBRATE
    }
}
