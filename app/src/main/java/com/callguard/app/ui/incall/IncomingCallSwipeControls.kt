package com.callguard.app.ui.incall

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.callguard.app.R
import com.callguard.app.ui.theme.CrimsonError
import com.callguard.app.ui.theme.ShieldActiveEmerald
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val SWIPE_HORIZONTAL_CONFIRM_THRESHOLD = 0.65f

private val SWIPE_TRACK_HEIGHT = 86.dp
private val SWIPE_HANDLE_SIZE = 70.dp
private val SWIPE_ENDPOINT_SIZE = 54.dp
private val SWIPE_TRACK_HORIZONTAL_PADDING = 8.dp

/**
 * Resolved incoming-call action from dragging the center Call button horizontally.
 */
internal enum class HorizontalSwipeDecision {
    NONE,
    END_CALL,
    ACCEPT_CALL
}

/**
 * Computes signed horizontal drag progress in `[-1f, 1f]`, where negative values represent
 * dragging left toward **End Call** and positive values represent dragging right toward **Accept Call**.
 */
internal fun computeHorizontalSwipeProgress(offsetX: Float, maxTravelPx: Float): Float {
    if (maxTravelPx <= 0f) return 0f
    return (offsetX / maxTravelPx).coerceIn(-1f, 1f)
}

/**
 * Determines whether the current horizontal drag [offsetX] has crossed the confirmation threshold
 * to end (left) or accept (right) the incoming call.
 */
internal fun resolveHorizontalSwipeDecision(
    offsetX: Float,
    maxTravelPx: Float,
    threshold: Float = SWIPE_HORIZONTAL_CONFIRM_THRESHOLD
): HorizontalSwipeDecision {
    val progress = computeHorizontalSwipeProgress(offsetX, maxTravelPx)
    return when {
        progress <= -threshold -> HorizontalSwipeDecision.END_CALL
        progress >= threshold -> HorizontalSwipeDecision.ACCEPT_CALL
        else -> HorizontalSwipeDecision.NONE
    }
}

private enum class HorizontalSwipePrompt {
    IDLE,
    DRAGGING_END,
    READY_END,
    DRAGGING_ACCEPT,
    READY_ACCEPT
}

/**
 * Modern horizontal incoming-call slider placing the Call button at the exact center:
 * - **Swipe Left** -> End / Reject Call (crimson target zone)
 * - **Swipe Right** -> Accept / Answer Call (emerald target zone)
 *
 * Includes smooth color morphing, directional animated chevron waves, threshold haptic ticks,
 * spring-back physics, and TalkBack click actions on both endpoints.
 */
@Composable
internal fun IncomingCallSwipeControls(
    onAnswer: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val currentOnAnswer by rememberUpdatedState(onAnswer)
    val currentOnReject by rememberUpdatedState(onReject)

    val offsetX = remember { Animatable(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var isCommitted by remember { mutableStateOf(false) }
    var lastThresholdDecision by remember { mutableStateOf(HorizontalSwipeDecision.NONE) }

    val centerIdleAccent = MaterialTheme.colorScheme.primary

    // Gentle idle animations inviting horizontal swipe from center
    val infiniteTransition = rememberInfiniteTransition(label = "incoming_horizontal_swipe")
    val idleGlowScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "center_handle_glow_scale"
    )
    val idleGlowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.34f,
        targetValue = 0.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "center_handle_glow_alpha"
    )
    val chevronWave by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "horizontal_chevron_wave"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("incall_swipe_controls"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth()
        ) {
            val maxTravelPx = remember(maxWidth, density) {
                with(density) {
                    val usable = (maxWidth - SWIPE_HANDLE_SIZE - SWIPE_TRACK_HORIZONTAL_PADDING * 2).toPx()
                    (usable / 2f).coerceAtLeast(1f)
                }
            }

            val signedProgress = computeHorizontalSwipeProgress(offsetX.value, maxTravelPx)
            val endProgress = (-signedProgress).coerceIn(0f, 1f)
            val acceptProgress = signedProgress.coerceIn(0f, 1f)
            val decision = resolveHorizontalSwipeDecision(offsetX.value, maxTravelPx)

            val promptState = when {
                decision == HorizontalSwipeDecision.END_CALL -> HorizontalSwipePrompt.READY_END
                decision == HorizontalSwipeDecision.ACCEPT_CALL -> HorizontalSwipePrompt.READY_ACCEPT
                isDragging && signedProgress < -0.05f -> HorizontalSwipePrompt.DRAGGING_END
                isDragging && signedProgress > 0.05f -> HorizontalSwipePrompt.DRAGGING_ACCEPT
                else -> HorizontalSwipePrompt.IDLE
            }

            val promptText = when (promptState) {
                HorizontalSwipePrompt.IDLE -> stringResource(R.string.incall_swipe_horizontal_hint)
                HorizontalSwipePrompt.DRAGGING_END -> stringResource(R.string.incall_swipe_left_end_prompt)
                HorizontalSwipePrompt.READY_END -> stringResource(R.string.incall_release_to_reject)
                HorizontalSwipePrompt.DRAGGING_ACCEPT -> stringResource(R.string.incall_swipe_right_accept_prompt)
                HorizontalSwipePrompt.READY_ACCEPT -> stringResource(R.string.incall_release_to_answer)
            }

            val promptTint = when (promptState) {
                HorizontalSwipePrompt.READY_END -> CrimsonError
                HorizontalSwipePrompt.READY_ACCEPT -> ShieldActiveEmerald
                else -> Color.White.copy(alpha = 0.88f)
            }

            val handleColor = when {
                signedProgress < 0f -> lerp(centerIdleAccent, CrimsonError, endProgress)
                signedProgress > 0f -> lerp(centerIdleAccent, ShieldActiveEmerald, acceptProgress)
                else -> centerIdleAccent
            }

            val trackBorderColor = when {
                decision == HorizontalSwipeDecision.END_CALL -> CrimsonError.copy(alpha = 0.90f)
                decision == HorizontalSwipeDecision.ACCEPT_CALL -> ShieldActiveEmerald.copy(alpha = 0.90f)
                endProgress > 0.08f -> CrimsonError.copy(alpha = 0.30f + 0.50f * endProgress)
                acceptProgress > 0.08f -> ShieldActiveEmerald.copy(alpha = 0.30f + 0.50f * acceptProgress)
                else -> Color.White.copy(alpha = 0.22f)
            }

            val endLabel = stringResource(R.string.incall_action_reject)
            val acceptLabel = stringResource(R.string.incall_action_accept)
            val endCd = stringResource(R.string.incall_cd_swipe_left_end)
            val acceptCd = stringResource(R.string.incall_cd_swipe_right_accept)
            val centerHandleCd = stringResource(R.string.incall_cd_center_call_handle)

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Status Prompt Pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = when (promptState) {
                        HorizontalSwipePrompt.READY_END -> CrimsonError.copy(alpha = 0.22f)
                        HorizontalSwipePrompt.READY_ACCEPT -> ShieldActiveEmerald.copy(alpha = 0.22f)
                        else -> Color.White.copy(alpha = 0.10f)
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = when (promptState) {
                            HorizontalSwipePrompt.READY_END -> CrimsonError.copy(alpha = 0.65f)
                            HorizontalSwipePrompt.READY_ACCEPT -> ShieldActiveEmerald.copy(alpha = 0.65f)
                            else -> Color.White.copy(alpha = 0.18f)
                        }
                    )
                ) {
                    AnimatedContent(
                        targetState = promptText,
                        label = "incoming_horizontal_prompt"
                    ) { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Medium
                            ),
                            color = promptTint,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .testTag("incall_swipe_hint_text")
                        )
                    }
                }

                // Horizontal Glass Capsule Track with Center Call Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(SWIPE_TRACK_HEIGHT)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    CrimsonError.copy(alpha = 0.16f + 0.34f * endProgress),
                                    Color.White.copy(alpha = 0.10f),
                                    ShieldActiveEmerald.copy(alpha = 0.16f + 0.34f * acceptProgress)
                                )
                            )
                        )
                        .border(
                            width = if (decision != HorizontalSwipeDecision.NONE) 2.dp else 1.25.dp,
                            color = trackBorderColor,
                            shape = RoundedCornerShape(999.dp)
                        )
                        .pointerInput(maxTravelPx) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    if (isCommitted) return@detectHorizontalDragGestures
                                    isDragging = true
                                    lastThresholdDecision = HorizontalSwipeDecision.NONE
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    if (isCommitted) return@detectHorizontalDragGestures
                                    change.consume()
                                    val nextOffset = (offsetX.value + dragAmount)
                                        .coerceIn(-maxTravelPx, maxTravelPx)
                                    val nextDecision = resolveHorizontalSwipeDecision(nextOffset, maxTravelPx)
                                    if (nextDecision != HorizontalSwipeDecision.NONE &&
                                        nextDecision != lastThresholdDecision
                                    ) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    lastThresholdDecision = nextDecision
                                    coroutineScope.launch {
                                        offsetX.snapTo(nextOffset)
                                    }
                                },
                                onDragEnd = {
                                    if (isCommitted) return@detectHorizontalDragGestures
                                    when (resolveHorizontalSwipeDecision(offsetX.value, maxTravelPx)) {
                                        HorizontalSwipeDecision.END_CALL -> {
                                            isCommitted = true
                                            isDragging = false
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            coroutineScope.launch {
                                                offsetX.animateTo(
                                                    targetValue = -maxTravelPx,
                                                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                                )
                                                currentOnReject()
                                            }
                                        }
                                        HorizontalSwipeDecision.ACCEPT_CALL -> {
                                            isCommitted = true
                                            isDragging = false
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            coroutineScope.launch {
                                                offsetX.animateTo(
                                                    targetValue = maxTravelPx,
                                                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                                )
                                                currentOnAnswer()
                                            }
                                        }
                                        HorizontalSwipeDecision.NONE -> {
                                            isDragging = false
                                            lastThresholdDecision = HorizontalSwipeDecision.NONE
                                            coroutineScope.launch {
                                                offsetX.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                        stiffness = Spring.StiffnessMedium
                                                    )
                                                )
                                            }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    if (isCommitted) return@detectHorizontalDragGestures
                                    isDragging = false
                                    lastThresholdDecision = HorizontalSwipeDecision.NONE
                                    coroutineScope.launch {
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                    }
                                }
                            )
                        }
                        .testTag("incall_horizontal_swipe_track"),
                    contentAlignment = Alignment.Center
                ) {
                    // Left Endpoint (End Call target + accessibility click)
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 14.dp)
                            .size(SWIPE_ENDPOINT_SIZE)
                            .scale(1f + 0.12f * endProgress)
                            .clip(CircleShape)
                            .background(
                                CrimsonError.copy(
                                    alpha = if (decision == HorizontalSwipeDecision.END_CALL) {
                                        0.42f
                                    } else {
                                        0.16f + 0.18f * endProgress
                                    }
                                )
                            )
                            .border(
                                width = 1.dp,
                                color = CrimsonError.copy(alpha = 0.45f + 0.45f * endProgress),
                                shape = CircleShape
                            )
                            .semantics(mergeDescendants = true) {
                                contentDescription = endCd
                                onClick(label = endLabel) {
                                    if (!isCommitted) {
                                        isCommitted = true
                                        currentOnReject()
                                    }
                                    true
                                }
                            }
                            .testTag("incall_decline_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = null,
                            tint = if (endProgress > 0.25f) Color.White else CrimsonError,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Animated Leftward Chevrons (between center button and left End target)
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 74.dp)
                            .alpha((1f - abs(signedProgress) * 1.6f).coerceIn(0f, 1f)),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy((-10).dp)
                    ) {
                        for (step in 2 downTo 0) {
                            val distance = abs(chevronWave - step.toFloat())
                            val chevronAlpha = (1f - (distance / 1.4f)).coerceIn(0.20f, 0.90f)
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = null,
                                tint = CrimsonError.copy(alpha = chevronAlpha),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Animated Rightward Chevrons (between center button and right Accept target)
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 74.dp)
                            .alpha((1f - abs(signedProgress) * 1.6f).coerceIn(0f, 1f)),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy((-10).dp)
                    ) {
                        for (step in 0..2) {
                            val distance = abs(chevronWave - step.toFloat())
                            val chevronAlpha = (1f - (distance / 1.4f)).coerceIn(0.20f, 0.90f)
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = ShieldActiveEmerald.copy(alpha = chevronAlpha),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Right Endpoint (Accept Call target + accessibility click)
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 14.dp)
                            .size(SWIPE_ENDPOINT_SIZE)
                            .scale(1f + 0.12f * acceptProgress)
                            .clip(CircleShape)
                            .background(
                                ShieldActiveEmerald.copy(
                                    alpha = if (decision == HorizontalSwipeDecision.ACCEPT_CALL) {
                                        0.42f
                                    } else {
                                        0.16f + 0.18f * acceptProgress
                                    }
                                )
                            )
                            .border(
                                width = 1.dp,
                                color = ShieldActiveEmerald.copy(alpha = 0.45f + 0.45f * acceptProgress),
                                shape = CircleShape
                            )
                            .semantics(mergeDescendants = true) {
                                contentDescription = acceptCd
                                onClick(label = acceptLabel) {
                                    if (!isCommitted) {
                                        isCommitted = true
                                        currentOnAnswer()
                                    }
                                    true
                                }
                            }
                            .testTag("incall_answer_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = null,
                            tint = if (acceptProgress > 0.25f) Color.White else ShieldActiveEmerald,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Center Draggable Call Button + Idle Breathing Halo
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = SWIPE_TRACK_HORIZONTAL_PADDING),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!isDragging && !isCommitted) {
                            Box(
                                modifier = Modifier
                                    .size(SWIPE_HANDLE_SIZE)
                                    .scale(idleGlowScale)
                                    .clip(CircleShape)
                                    .background(centerIdleAccent.copy(alpha = idleGlowAlpha))
                            )
                        }

                        Box(
                            modifier = Modifier
                                .offset { IntOffset(x = offsetX.value.roundToInt(), y = 0) }
                                .scale(1f + 0.08f * abs(signedProgress))
                                .size(SWIPE_HANDLE_SIZE)
                                .clip(CircleShape)
                                .background(handleColor)
                                .border(
                                    width = if (decision != HorizontalSwipeDecision.NONE) 2.5.dp else 2.dp,
                                    color = Color.White.copy(
                                        alpha = if (decision != HorizontalSwipeDecision.NONE) 0.95f else 0.72f
                                    ),
                                    shape = CircleShape
                                )
                                .semantics {
                                    contentDescription = centerHandleCd
                                }
                                .testTag("incall_center_call_handle"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (endProgress >= 0.35f) {
                                    Icons.Rounded.CallEnd
                                } else {
                                    Icons.Rounded.Call
                                },
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                // Clear Directional Endpoint Labels Beneath the Track
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = endLabel,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (endProgress > 0.15f) {
                            CrimsonError
                        } else {
                            Color.White.copy(alpha = 0.82f)
                        },
                        modifier = Modifier.testTag("incall_end_direction_label")
                    )
                    Text(
                        text = acceptLabel,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (acceptProgress > 0.15f) {
                            ShieldActiveEmerald
                        } else {
                            Color.White.copy(alpha = 0.82f)
                        },
                        modifier = Modifier.testTag("incall_accept_direction_label")
                    )
                }
            }
        }
    }
}
