package com.callguard.app

import com.callguard.app.data.repository.DeviceCallLogEntry
import com.callguard.app.data.repository.DeviceCallType
import com.callguard.app.telecom.CallSessionManager
import com.callguard.app.ui.ContactHistoryMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactHistoryMatcherTest {

    @Test
    fun numbersMatch_handlesCountryCodeAndFormattingVariants() {
        assertTrue(ContactHistoryMatcher.numbersMatch("+1 (415) 555-0192", "4155550192"))
        assertTrue(ContactHistoryMatcher.numbersMatch("+91 98765-43210", "9876543210"))
        assertTrue(ContactHistoryMatcher.numbersMatch("1409", "1409"))
        assertFalse(ContactHistoryMatcher.numbersMatch("+1 415 555 0192", "+1 415 555 0199"))
        assertFalse(ContactHistoryMatcher.numbersMatch("", "4155550192"))
    }

    @Test
    fun filterHistoryForNumbers_returnsAllMatchingContactNumbersNewestFirst() {
        val logs = listOf(
            DeviceCallLogEntry(1L, "(415) 555-0192", "Alice", DeviceCallType.INCOMING, 1_000L, 45L),
            DeviceCallLogEntry(2L, "+1 212 555 0100", "Bob", DeviceCallType.OUTGOING, 2_000L, 120L),
            DeviceCallLogEntry(3L, "+14155550192", "Alice", DeviceCallType.OUTGOING, 4_000L, 90L),
            DeviceCallLogEntry(4L, "+1 650 555 0144", "Alice", DeviceCallType.MISSED, 3_000L, 0L)
        )

        val matched = ContactHistoryMatcher.filterHistoryForNumbers(
            allLogs = logs,
            targetNumbers = listOf("+14155550192", "650-555-0144")
        )

        assertEquals(listOf(3L, 4L, 1L), matched.map { it.id })
    }

    @Test
    fun computeStats_countsIncomingOutgoingAndMissedOrRejected() {
        val history = listOf(
            DeviceCallLogEntry(1L, "4155550192", "Alice", DeviceCallType.INCOMING, 1_000L, 30L),
            DeviceCallLogEntry(2L, "4155550192", "Alice", DeviceCallType.OUTGOING, 2_000L, 60L),
            DeviceCallLogEntry(3L, "4155550192", "Alice", DeviceCallType.MISSED, 3_000L, 0L),
            DeviceCallLogEntry(4L, "4155550192", "Alice", DeviceCallType.REJECTED, 4_000L, 0L),
            DeviceCallLogEntry(5L, "4155550192", "Alice", DeviceCallType.INCOMING, 5_000L, 15L)
        )

        val stats = ContactHistoryMatcher.computeStats(history)
        assertEquals(5, stats.totalCalls)
        assertEquals(2, stats.incomingCount)
        assertEquals(1, stats.outgoingCount)
        assertEquals(2, stats.missedCount)
    }

    @Test
    fun callSessionManager_hardwareButtonSettingsUpdateCleanly() {
        CallSessionManager.updateHardwareButtonSettings(
            volumeSilenceEnabled = false,
            powerRejectEnabled = true
        )
        assertFalse(CallSessionManager.isVolumeButtonSilenceEnabled)
        assertTrue(CallSessionManager.isPowerButtonRejectEnabled)

        // Restore defaults
        CallSessionManager.updateHardwareButtonSettings(
            volumeSilenceEnabled = true,
            powerRejectEnabled = true
        )
        assertTrue(CallSessionManager.isVolumeButtonSilenceEnabled)
        assertTrue(CallSessionManager.isPowerButtonRejectEnabled)
    }
}
