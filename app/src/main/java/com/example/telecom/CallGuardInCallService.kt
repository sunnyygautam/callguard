package com.example.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.InCallService
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.local.CallGuardDatabase
import com.example.data.local.CallRecordingEntity
import com.example.data.repository.CallRecordingRepository
import com.example.data.repository.SpamBlockerPreferencesRepository
import com.example.ui.incall.InCallActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch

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
    private val autoRecordAttemptedCalls = mutableSetOf<Call>()
    private var isScreenOffReceiverRegistered = false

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
        if (ringingCalls.isEmpty()) {
            unregisterScreenOffReceiver()
        }
        autoRecordAttemptedCalls.remove(call)
        ringer.stop()
        stopAndPersistActiveRecording()

        CallSessionManager.onCallRemoved(call)
        CallNotificationManager.cancelCallNotification(applicationContext)
    }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        @Suppress("DEPRECATION")
        super.onCallAudioStateChanged(audioState)
        CallSessionManager.onAudioStateChanged(audioState)
    }

    override fun onUnbind(intent: Intent): Boolean {
        callCallbacks.forEach { (call, callback) ->
            call.unregisterCallback(callback)
        }
        callCallbacks.clear()
        ringingCalls.clear()
        unregisterScreenOffReceiver()
        autoRecordAttemptedCalls.clear()
        ringer.stop()
        stopAndPersistActiveRecording()
        CallNotificationManager.cancelCallNotification(applicationContext)
        CallSessionManager.detachService(this)
        serviceScope.coroutineContext.cancelChildren()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        unregisterScreenOffReceiver()
        serviceScope.cancel()
        persistenceScope.cancel()
        super.onDestroy()
    }

    /**
     * Immediately stops CallGuard's incoming ringtone and vibration (and requests Telecom
     * to silence any system ringer) without disconnecting the incoming call.
     */
    fun silenceIncomingRinger() {
        ringer.stop()
        runCatching {
            getSystemService(TelecomManager::class.java)?.silenceRinger()
        }
        CallSessionManager.onRingerSilenced()
    }

    private fun registerScreenOffReceiver() {
        if (isScreenOffReceiverRegistered) return
        runCatching {
            ContextCompat.registerReceiver(
                this,
                powerButtonScreenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            isScreenOffReceiverRegistered = true
        }.onFailure { err ->
            Log.w(TAG, "Unable to register screen-off receiver", err)
        }
    }

    private fun unregisterScreenOffReceiver() {
        if (!isScreenOffReceiverRegistered) return
        runCatching {
            unregisterReceiver(powerButtonScreenOffReceiver)
        }
        isScreenOffReceiverRegistered = false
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
                registerScreenOffReceiver()
                serviceScope.launch {
                    val settings = prefsRepository.getCurrentSettings()
                    CallSessionManager.updateHardwareButtonSettings(
                        volumeSilenceEnabled = settings.volumeButtonSilenceEnabled,
                        powerRejectEnabled = settings.powerButtonRejectEnabled
                    )
                    // Re-verify call is still ringing and was not already silenced by Volume button
                    val isAlreadySilenced =
                        CallSessionManager.activeCallState.value?.isRingerSilenced == true
                    if (extractCallState(call) == Call.STATE_RINGING) {
                        if (!isAlreadySilenced) {
                            ringer.start(
                                enableRingtone = settings.ringtoneEnabled,
                                enableVibration = settings.vibrationEnabled
                            )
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
                if (ringingCalls.isEmpty()) unregisterScreenOffReceiver()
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
                if (ringingCalls.isEmpty()) unregisterScreenOffReceiver()
                ringer.stop()
                syncActiveCallNotification()
            }

            Call.STATE_DISCONNECTING,
            Call.STATE_DISCONNECTED -> {
                val wasUnansweredIncoming = ringingCalls.remove(call)
                if (ringingCalls.isEmpty()) unregisterScreenOffReceiver()
                autoRecordAttemptedCalls.remove(call)
                ringer.stop()
                stopAndPersistActiveRecording()
                CallNotificationManager.cancelCallNotification(applicationContext)

                val disconnectCode = call.details?.disconnectCause?.code
                if (wasUnansweredIncoming && disconnectCode == DisconnectCause.MISSED) {
                    val callerLabel = call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
                        ?: call.details?.handle?.schemeSpecificPart?.takeIf { it.isNotBlank() }
                        ?: "Unknown Caller"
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

    @Suppress("DEPRECATION")
    private fun extractCallState(call: Call): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            call.details.state
        } else {
            call.state
        }
    }

    private fun launchInCallUi() {
        val intent = Intent(applicationContext, InCallActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
        }
        startActivity(intent)
    }

    companion object {
        private const val TAG = "CallGuardInCallService"
    }
}
