package com.callguard.app.ui.incall

import android.Manifest
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.callguard.app.R
import com.callguard.app.telecom.ActiveCallUiState
import com.callguard.app.telecom.CallAudioEndpointType
import com.callguard.app.telecom.CallAudioRecorder
import com.callguard.app.telecom.CallLifecycleState
import com.callguard.app.telecom.CallSessionManager
import com.callguard.app.ui.theme.CallGuardTheme
import com.callguard.app.ui.theme.CrimsonError
import com.callguard.app.ui.theme.JetBrainsMonoFontFamily
import com.callguard.app.ui.theme.LocalCallGuardHeroColors
import com.callguard.app.ui.theme.ShieldActiveEmerald
import kotlinx.coroutines.delay
import java.util.Locale

private val IN_CALL_DTMF_ROWS = listOf(
    listOf('1', '2', '3'),
    listOf('4', '5', '6'),
    listOf('7', '8', '9'),
    listOf('*', '0', '#')
)

/**
 * Full-screen In-Call Activity launched by [com.callguard.app.telecom.CallGuardInCallService].
 * Displays over the lockscreen and handles incoming Answer/Decline as well as active
 * call controls (Mute, Speaker, Hold, DTMF Keypad, End Call).
 */
class InCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenPresentation()
        enableEdgeToEdge()

        setContent {
            CallGuardTheme(darkTheme = true) {
                val activeCall by CallSessionManager.activeCallState.collectAsStateWithLifecycle()

                // Close cleanly once the call is disconnected or removed by Telecom.
                LaunchedEffect(activeCall?.state) {
                    val state = activeCall?.state
                    if (state == null) {
                        finishAndRemoveTask()
                    } else if (state == CallLifecycleState.DISCONNECTED) {
                        delay(900L)
                        finishAndRemoveTask()
                    }
                }

                val context = LocalContext.current
                val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        CallSessionManager.toggleRecording()
                    } else {
                        CallSessionManager.onRecordingStateChanged(
                            isRecording = false,
                            errorMessage = context.getString(R.string.incall_record_permission_denied)
                        )
                    }
                }

                activeCall?.let { callUiState ->
                    InCallScreen(
                        callState = callUiState,
                        onAnswer = CallSessionManager::answerCall,
                        onRejectOrEnd = CallSessionManager::rejectOrDisconnectCall,
                        onToggleMute = CallSessionManager::toggleMute,
                        onToggleSpeaker = CallSessionManager::toggleSpeaker,
                        onToggleHold = CallSessionManager::toggleHold,
                        onToggleRecord = {
                            if (callUiState.isRecording || CallAudioRecorder.hasRecordAudioPermission(context)) {
                                CallSessionManager.toggleRecording()
                            } else {
                                recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onPressDtmf = CallSessionManager::playDtmfDigit
                    )
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val currentState = CallSessionManager.activeCallState.value?.state
        if (currentState == CallLifecycleState.RINGING) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_VOLUME_MUTE -> {
                    if (CallSessionManager.isVolumeButtonSilenceEnabled) {
                        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                            CallSessionManager.silenceRinger()
                        }
                        return true
                    }
                }
                KeyEvent.KEYCODE_POWER -> {
                    if (CallSessionManager.isPowerButtonRejectEnabled) {
                        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                            CallSessionManager.rejectOrDisconnectCall()
                        }
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun configureLockScreenPresentation() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@Composable
private fun InCallScreen(
    callState: ActiveCallUiState,
    onAnswer: () -> Unit,
    onRejectOrEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleHold: () -> Unit,
    onToggleRecord: () -> Unit,
    onPressDtmf: (Char) -> Unit
) {
    var showKeypad by remember { mutableStateOf(false) }
    var elapsedSeconds by remember(callState.connectTimeMillis, callState.state) {
        mutableLongStateOf(0L)
    }
    var recordingElapsedSeconds by remember(callState.isRecording, callState.recordingStartedAtMillis) {
        mutableLongStateOf(0L)
    }

    LaunchedEffect(callState.state, callState.connectTimeMillis) {
        if (callState.state == CallLifecycleState.ACTIVE && callState.connectTimeMillis > 0L) {
            while (true) {
                elapsedSeconds =
                    ((System.currentTimeMillis() - callState.connectTimeMillis) / 1000L)
                        .coerceAtLeast(0L)
                delay(1_000L)
            }
        }
    }

    LaunchedEffect(callState.isRecording, callState.recordingStartedAtMillis) {
        if (callState.isRecording && callState.recordingStartedAtMillis > 0L) {
            while (true) {
                recordingElapsedSeconds =
                    ((System.currentTimeMillis() - callState.recordingStartedAtMillis) / 1000L)
                        .coerceAtLeast(0L)
                delay(1_000L)
            }
        } else {
            recordingElapsedSeconds = 0L
        }
    }

    val statusText = when (callState.state) {
        CallLifecycleState.RINGING -> stringResource(R.string.incall_state_ringing)
        CallLifecycleState.DIALING -> stringResource(R.string.incall_state_dialing)
        CallLifecycleState.CONNECTING -> stringResource(R.string.incall_state_connecting)
        CallLifecycleState.ACTIVE -> formatElapsedDuration(elapsedSeconds)
        CallLifecycleState.HOLDING -> stringResource(R.string.incall_state_holding)
        CallLifecycleState.DISCONNECTING -> stringResource(R.string.incall_state_disconnecting)
        CallLifecycleState.DISCONNECTED -> stringResource(R.string.incall_state_disconnected)
    }

    val heroColors = LocalCallGuardHeroColors.current
    val isRinging = callState.state == CallLifecycleState.RINGING
    val isCarrierSpamFlagged = !callState.carrierSpamLabel.isNullOrBlank()
    val ringingAccent = if (isCarrierSpamFlagged) CrimsonError else ShieldActiveEmerald

    val ringPulseTransition = rememberInfiniteTransition(label = "incall_ring_pulse")
    val outerRippleScale by ringPulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.62f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_ripple_scale"
    )
    val outerRippleAlpha by ringPulseTransition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_ripple_alpha"
    )
    val innerRippleScale by ringPulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.36f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, delayMillis = 550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_ripple_scale"
    )
    val innerRippleAlpha by ringPulseTransition.animateFloat(
        initialValue = 0.34f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, delayMillis = 550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_ripple_alpha"
    )
    val liveDotAlpha by ringPulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_status_dot_alpha"
    )

    val callerInitials = remember(callState.callerDisplayName) {
        extractCallerInitials(callState.callerDisplayName)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        heroColors.deepSurface,
                        heroColors.midSurface,
                        heroColors.bottomSurface
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        // Responsive ambient top radial aura behind the caller avatar
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(380.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            ringingAccent.copy(alpha = if (isRinging) 0.24f else 0.10f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Shield Badge & Caller Identity
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ringingAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, ringingAccent.copy(alpha = 0.48f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = ringingAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.incall_protected_badge),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium
                            ),
                            color = Color.White
                        )
                        if (isRinging) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .alpha(liveDotAlpha)
                                    .clip(CircleShape)
                                    .background(ringingAccent)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Luminous Caller Avatar with Concentric Pulsing Rings while Ringing
                Box(
                    modifier = Modifier.size(152.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isRinging) {
                        Box(
                            modifier = Modifier
                                .size(106.dp)
                                .scale(outerRippleScale)
                                .clip(CircleShape)
                                .border(
                                    width = 1.5.dp,
                                    color = ringingAccent.copy(alpha = outerRippleAlpha),
                                    shape = CircleShape
                                )
                        )
                        Box(
                            modifier = Modifier
                                .size(106.dp)
                                .scale(innerRippleScale)
                                .clip(CircleShape)
                                .background(ringingAccent.copy(alpha = innerRippleAlpha * 0.45f))
                                .border(
                                    width = 1.5.dp,
                                    color = ringingAccent.copy(alpha = innerRippleAlpha),
                                    shape = CircleShape
                                )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        ringingAccent.copy(alpha = 0.34f),
                                        Color.White.copy(alpha = 0.14f)
                                    )
                                )
                            )
                            .border(
                                width = 2.dp,
                                color = Color.White.copy(alpha = 0.28f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (callerInitials != null) {
                            Text(
                                text = callerInitials,
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 36.sp
                                ),
                                color = Color.White
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.92f),
                                modifier = Modifier.size(52.dp)
                            )
                        }
                    }
                }

                Text(
                    text = callState.callerDisplayName ?: callState.phoneNumber,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = if (callState.callerDisplayName == null) {
                            JetBrainsMonoFontFamily
                        } else {
                            MaterialTheme.typography.headlineLarge.fontFamily
                        }
                    ),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("incall_caller_title")
                )

                if (callState.callerDisplayName != null) {
                    Text(
                        text = callState.phoneNumber,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = if (callState.state == CallLifecycleState.ACTIVE) {
                                JetBrainsMonoFontFamily
                            } else {
                                MaterialTheme.typography.titleSmall.fontFamily
                            }
                        ),
                        color = ringingAccent,
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 5.dp)
                            .testTag("incall_status_text")
                    )
                }

                // SIM 1 / SIM 2 Slot Pill Indicator (Receiving on SIM 1 / Via SIM 2)
                val simInfo = callState.simSlotInfo
                AnimatedVisibility(visible = simInfo != null) {
                    if (simInfo != null) {
                        val isSim1 = simInfo.slotNumber == 1
                        val simAccent = if (isSim1) {
                            Color(0xFF38BDF8)
                        } else {
                            Color(0xFFC084FC)
                        }
                        val simLabel = if (callState.state == CallLifecycleState.RINGING) {
                            stringResource(R.string.incall_sim_receiving, simInfo.fullLabel)
                        } else {
                            stringResource(R.string.incall_sim_active, simInfo.fullLabel)
                        }
                        val simAccessibility = stringResource(R.string.cd_sim_slot, simInfo.slotNumber)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = simAccent.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, simAccent.copy(alpha = 0.58f)),
                            modifier = Modifier
                                .testTag("incall_sim_slot_badge")
                                .semantics { contentDescription = simAccessibility }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SimCard,
                                    contentDescription = null,
                                    tint = simAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = simLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Carrier-Reported Spam Alert Pill Indicator (shown when carrier spam is silenced)
                val carrierSpamLabel = callState.carrierSpamLabel
                AnimatedVisibility(visible = !carrierSpamLabel.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = CrimsonError.copy(alpha = 0.24f),
                        border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.72f)),
                        modifier = Modifier.testTag("incall_carrier_spam_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GppBad,
                                contentDescription = null,
                                tint = Color(0xFFFFB4AB),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.incall_carrier_spam_badge,
                                    carrierSpamLabel.orEmpty()
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Ringer Silenced Pill Indicator (after pressing Volume button while ringing)
                AnimatedVisibility(
                    visible = callState.state == CallLifecycleState.RINGING && callState.isRingerSilenced
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
                        modifier = Modifier.testTag("incall_ringer_silenced_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.90f),
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.incall_ringer_silenced_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }
                }

                // Live Call Recording Pill Indicator
                AnimatedVisibility(visible = callState.isRecording) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = CrimsonError.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.70f)),
                        modifier = Modifier.testTag("incall_recording_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FiberManualRecord,
                                contentDescription = null,
                                tint = CrimsonError,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.incall_recording_live_badge,
                                    formatElapsedDuration(recordingElapsedSeconds)
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = Color.White
                            )
                        }
                    }
                }

                // Recording Error Notice (e.g., mic denied or unavailable)
                val recError = callState.recordingError
                if (!recError.isNullOrBlank() && !callState.isRecording) {
                    Text(
                        text = recError,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFFB4AB),
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Optional In-Call DTMF Keypad
            AnimatedVisibility(visible = showKeypad && callState.state != CallLifecycleState.RINGING) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IN_CALL_DTMF_ROWS.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            row.forEach { digit ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.White.copy(alpha = 0.10f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onPressDtmf(digit) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = digit.toString(),
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 22.sp
                                            ),
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Call Controls
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                if (callState.state == CallLifecycleState.RINGING) {
                    // Incoming Call: Swipe up to Answer or Reject + Hardware Button Hints
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IncomingCallSwipeControls(
                            onAnswer = onAnswer,
                            onReject = onRejectOrEnd
                        )

                        val volEnabled = CallSessionManager.isVolumeButtonSilenceEnabled
                        val pwrEnabled = CallSessionManager.isPowerButtonRejectEnabled
                        val shortcutHint = when {
                            volEnabled && pwrEnabled -> stringResource(R.string.incall_hardware_hint_both)
                            volEnabled -> stringResource(R.string.incall_hardware_hint_volume)
                            pwrEnabled -> stringResource(R.string.incall_hardware_hint_power)
                            else -> null
                        }
                        if (shortcutHint != null) {
                            Text(
                                text = shortcutHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.60f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("incall_hardware_shortcut_hint")
                            )
                        }
                    }
                } else {
                    // Outgoing / Active Call Controls Grid + End Call CTA
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        InCallToggleControl(
                            icon = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = stringResource(R.string.incall_action_mute),
                            isActive = callState.isMuted,
                            onClick = onToggleMute,
                            testTag = "incall_mute_button"
                        )
                        InCallToggleControl(
                            icon = Icons.Outlined.Dialpad,
                            label = stringResource(R.string.incall_action_keypad),
                            isActive = showKeypad,
                            onClick = { showKeypad = !showKeypad },
                            testTag = "incall_keypad_button"
                        )
                        val (audioIcon, audioLabel, isAudioHighlighted) = when (callState.audioEndpointType) {
                            CallAudioEndpointType.SPEAKER -> Triple(
                                Icons.AutoMirrored.Rounded.VolumeUp,
                                stringResource(R.string.incall_action_speaker),
                                true
                            )
                            CallAudioEndpointType.BLUETOOTH -> Triple(
                                Icons.Rounded.BluetoothAudio,
                                stringResource(R.string.incall_action_bluetooth),
                                true
                            )
                            CallAudioEndpointType.WIRED_HEADSET -> Triple(
                                Icons.Rounded.HeadsetMic,
                                stringResource(R.string.incall_action_headset),
                                true
                            )
                            CallAudioEndpointType.STREAMING -> Triple(
                                Icons.Rounded.PhoneInTalk,
                                stringResource(R.string.incall_action_audio),
                                true
                            )
                            CallAudioEndpointType.EARPIECE -> Triple(
                                Icons.AutoMirrored.Rounded.VolumeUp,
                                stringResource(R.string.incall_action_speaker),
                                false
                            )
                        }
                        InCallToggleControl(
                            icon = audioIcon,
                            label = audioLabel,
                            isActive = isAudioHighlighted,
                            onClick = onToggleSpeaker,
                            testTag = "incall_speaker_button"
                        )
                        InCallToggleControl(
                            icon = if (callState.state == CallLifecycleState.HOLDING) {
                                Icons.Rounded.PlayArrow
                            } else {
                                Icons.Rounded.Pause
                            },
                            label = stringResource(R.string.incall_action_hold),
                            isActive = callState.state == CallLifecycleState.HOLDING,
                            onClick = onToggleHold,
                            testTag = "incall_hold_button"
                        )
                        InCallToggleControl(
                            icon = if (callState.isRecording) {
                                Icons.Rounded.StopCircle
                            } else {
                                Icons.Rounded.FiberManualRecord
                            },
                            label = if (callState.isRecording) {
                                stringResource(R.string.incall_action_stop_record)
                            } else {
                                stringResource(R.string.incall_action_record)
                            },
                            isActive = callState.isRecording,
                            activeContainerColor = CrimsonError,
                            activeIconTint = Color.White,
                            onClick = onToggleRecord,
                            testTag = "incall_record_button"
                        )
                    }

                    CircularCallActionButton(
                        icon = Icons.Rounded.CallEnd,
                        label = stringResource(R.string.incall_action_end),
                        containerColor = CrimsonError,
                        onClick = onRejectOrEnd,
                        testTag = "incall_end_button"
                    )
                }
            }
        }
    }
}

@Composable
private fun CircularCallActionButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(containerColor)
                .clickable(onClick = onClick)
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.9f)
        )
    }
}

@Composable
private fun InCallToggleControl(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    testTag: String,
    activeContainerColor: Color = Color.White,
    activeIconTint: Color = LocalCallGuardHeroColors.current.deepSurface
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(
                    if (isActive) activeContainerColor else Color.White.copy(alpha = 0.14f)
                )
                .clickable(onClick = onClick)
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) activeIconTint else Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f)
        )
    }
}

private fun extractCallerInitials(displayName: String?): String? {
    val trimmed = displayName?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val parts = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
    val initials = when {
        parts.size >= 2 -> "${parts.first().first()}${parts.last().first()}"
        parts.size == 1 -> parts.first().take(2)
        else -> ""
    }.uppercase(Locale.getDefault())
    return initials.takeIf { it.any(Char::isLetter) }
}

private fun formatElapsedDuration(totalSeconds: Long): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
