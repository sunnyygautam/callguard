package com.callguard.app.ui

import com.callguard.app.data.repository.DeviceCallLogEntry
import com.callguard.app.data.repository.DeviceCallType
import com.callguard.app.telecom.PhoneNumberMatcher

/**
 * Aggregated call statistics for a single contact or phone number.
 */
data class ContactCallStats(
    val totalCalls: Int = 0,
    val incomingCount: Int = 0,
    val outgoingCount: Int = 0,
    val missedCount: Int = 0
)

/**
 * Pure Kotlin helper matching call history entries to a contact's phone numbers
 * (normalizing formatting and matching country-code/local last-10-digit equivalents).
 */
object ContactHistoryMatcher {

    /**
     * Returns true when two raw or normalized phone numbers represent the same endpoint.
     */
    fun numbersMatch(firstRaw: String, secondRaw: String): Boolean {
        val firstDigits = extractDigits(firstRaw)
        val secondDigits = extractDigits(secondRaw)
        if (firstDigits.isEmpty() || secondDigits.isEmpty()) return false
        if (firstDigits == secondDigits) return true
        return firstDigits.length >= 10 &&
            secondDigits.length >= 10 &&
            firstDigits.takeLast(10) == secondDigits.takeLast(10)
    }

    /**
     * Filters [allLogs] down to entries belonging to any phone number in [targetNumbers],
     * sorted most-recent first.
     */
    fun filterHistoryForNumbers(
        allLogs: List<DeviceCallLogEntry>,
        targetNumbers: Collection<String>
    ): List<DeviceCallLogEntry> {
        val normalizedTargets = targetNumbers
            .map { extractDigits(it) }
            .filter { it.isNotEmpty() }
            .toSet()

        if (normalizedTargets.isEmpty()) return emptyList()

        val last10Targets = normalizedTargets
            .filter { it.length >= 10 }
            .map { it.takeLast(10) }
            .toSet()

        return allLogs
            .filter { entry ->
                val digits = extractDigits(entry.number)
                digits.isNotEmpty() && (
                    digits in normalizedTargets ||
                        (digits.length >= 10 && digits.takeLast(10) in last10Targets)
                    )
            }
            .sortedByDescending { it.dateMillis }
    }

    /**
     * Computes incoming / outgoing / missed counts for a contact's call history.
     */
    fun computeStats(history: List<DeviceCallLogEntry>): ContactCallStats {
        var incoming = 0
        var outgoing = 0
        var missed = 0
        for (entry in history) {
            when (entry.type) {
                DeviceCallType.INCOMING -> incoming++
                DeviceCallType.OUTGOING -> outgoing++
                DeviceCallType.MISSED,
                DeviceCallType.REJECTED -> missed++
            }
        }
        return ContactCallStats(
            totalCalls = history.size,
            incomingCount = incoming,
            outgoingCount = outgoing,
            missedCount = missed
        )
    }

    private fun extractDigits(raw: String): String {
        return PhoneNumberMatcher.normalize(raw).removePrefix("+")
    }
}
