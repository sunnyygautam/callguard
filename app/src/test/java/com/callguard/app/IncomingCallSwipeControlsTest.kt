package com.callguard.app

import com.callguard.app.ui.incall.HorizontalSwipeDecision
import com.callguard.app.ui.incall.SWIPE_HORIZONTAL_CONFIRM_THRESHOLD
import com.callguard.app.ui.incall.computeHorizontalSwipeProgress
import com.callguard.app.ui.incall.resolveHorizontalSwipeDecision
import org.junit.Assert.assertEquals
import org.junit.Test

class IncomingCallSwipeControlsTest {

    @Test
    fun computeHorizontalSwipeProgress_returnsSignedNormalizedValues() {
        assertEquals(0f, computeHorizontalSwipeProgress(0f, 200f), 0.0001f)
        assertEquals(0.5f, computeHorizontalSwipeProgress(100f, 200f), 0.0001f)
        assertEquals(-0.5f, computeHorizontalSwipeProgress(-100f, 200f), 0.0001f)
        assertEquals(1f, computeHorizontalSwipeProgress(350f, 200f), 0.0001f)
        assertEquals(-1f, computeHorizontalSwipeProgress(-350f, 200f), 0.0001f)
        assertEquals(0f, computeHorizontalSwipeProgress(100f, 0f), 0.0001f)
    }

    @Test
    fun resolveHorizontalSwipeDecision_swipeLeftEndsCallPastThreshold() {
        val travel = 200f
        val belowThreshold = -(travel * (SWIPE_HORIZONTAL_CONFIRM_THRESHOLD - 0.05f))
        val atThreshold = -(travel * SWIPE_HORIZONTAL_CONFIRM_THRESHOLD)
        val fullLeft = -travel

        assertEquals(
            HorizontalSwipeDecision.NONE,
            resolveHorizontalSwipeDecision(belowThreshold, travel)
        )
        assertEquals(
            HorizontalSwipeDecision.END_CALL,
            resolveHorizontalSwipeDecision(atThreshold, travel)
        )
        assertEquals(
            HorizontalSwipeDecision.END_CALL,
            resolveHorizontalSwipeDecision(fullLeft, travel)
        )
    }

    @Test
    fun resolveHorizontalSwipeDecision_swipeRightAcceptsCallPastThreshold() {
        val travel = 200f
        val belowThreshold = travel * (SWIPE_HORIZONTAL_CONFIRM_THRESHOLD - 0.05f)
        val atThreshold = travel * SWIPE_HORIZONTAL_CONFIRM_THRESHOLD
        val fullRight = travel

        assertEquals(
            HorizontalSwipeDecision.NONE,
            resolveHorizontalSwipeDecision(belowThreshold, travel)
        )
        assertEquals(
            HorizontalSwipeDecision.ACCEPT_CALL,
            resolveHorizontalSwipeDecision(atThreshold, travel)
        )
        assertEquals(
            HorizontalSwipeDecision.ACCEPT_CALL,
            resolveHorizontalSwipeDecision(fullRight, travel)
        )
    }
}
