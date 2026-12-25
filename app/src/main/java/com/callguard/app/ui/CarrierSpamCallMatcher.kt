package com.callguard.app.ui

import com.callguard.app.data.local.BlockedCallLogEntity
import com.callguard.app.data.repository.DeviceCallLogEntry
import com.callguard.app.data.repository.DeviceCallType
import com.callguard.app.telecom.CarrierSpamDetector
import com.callguard.app.telecom.PhoneNumberMatcher
import kotlin.math.abs

/**
 * Filter options for the dedicated Carrier Spam Activity screen in the Shield tab.
 */
enum class CarrierSpamActivityFilter {
    ALL,
    SILENCED,
    BLOCKED
}

/**
 * Filter options for the unified Blocked & Screened Call History screen in the Shield tab.
 */
enum class BlockedHistoryFilter {
    ALL,
    CARRIER_SPAM,
    BLOCKED,
    SILENCED
}

/**
 * Compact badge metadata attached to a Home recent call log entry when it corresponds to a
 * carrier-reported spam call treated (silenced or blocked) by CallCalm.
 */
data class TreatedCallBadgeInfo(
    val isSilenced: Boolean,
    val carrierLabel: String
)

/**
 * Pure JVM-testable helper for filtering screened/carrier spam call logs and correlating
 * Home recent device call log entries with CallCalm's carrier spam treatment history.
 */
object CarrierSpamCallMatcher {

    /** ±2 minute tolerance between Android CallLog timestamps and CallScreeningService logs. */
    const val DEFAULT_CORRELATION_WINDOW_MS = 120_000L

    fun filterCarrierSpamLogs(
        allLogs: List<BlockedCallLogEntity>,
        filter: CarrierSpamActivityFilter
    ): List<BlockedCallLogEntity> {
        val carrierOnly = allLogs.filter { it.isCarrierReportedSpam }
        return when (filter) {
            CarrierSpamActivityFilter.ALL -> carrierOnly
            CarrierSpamActivityFilter.SILENCED -> carrierOnly.filter { it.isSilenced }
            CarrierSpamActivityFilter.BLOCKED -> carrierOnly.filter { it.isBlocked }
        }
    }

    fun filterBlockedHistoryLogs(
        allLogs: List<BlockedCallLogEntity>,
        filter: BlockedHistoryFilter
    ): List<BlockedCallLogEntity> {
        return when (filter) {
            BlockedHistoryFilter.ALL -> allLogs
            BlockedHistoryFilter.CARRIER_SPAM -> allLogs.filter { it.isCarrierReportedSpam }
            BlockedHistoryFilter.BLOCKED -> allLogs.filter { it.isBlocked }
            BlockedHistoryFilter.SILENCED -> allLogs.filter { it.isSilenced }
        }
    }

    /**
     * Correlates Android's recent [deviceLogs] with CallCalm's local [screenedLogs] so Home
     * recent call items display inline `Carrier Spam • Silenced` or `Carrier Spam • Blocked`
     * badges only for the specific incoming calls that were actually treated.
     */
    fun correlateDeviceCallLogs(
        deviceLogs: List<DeviceCallLogEntry>,
        screenedLogs: List<BlockedCallLogEntity>,
        windowMillis: Long = DEFAULT_CORRELATION_WINDOW_MS
    ): Map<Long, TreatedCallBadgeInfo> {
        val carrierLogs = screenedLogs.filter { it.isCarrierReportedSpam }
        if (deviceLogs.isEmpty() || carrierLogs.isEmpty()) return emptyMap()

        val result = HashMap<Long, TreatedCallBadgeInfo>()
        for (deviceEntry in deviceLogs) {
            if (deviceEntry.type == DeviceCallType.OUTGOING) continue

            var bestMatch: BlockedCallLogEntity? = null
            var bestDelta = Long.MAX_VALUE

            for (carrierLog in carrierLogs) {
                val delta = abs(deviceEntry.dateMillis - carrierLog.blockedAt)
                if (delta > windowMillis || delta >= bestDelta) continue

                val numberMatches = when {
                    deviceEntry.number.isBlank() && carrierLog.normalizedNumber.isBlank() -> true
                    deviceEntry.number.isBlank() || carrierLog.normalizedNumber.isBlank() -> false
                    else -> PhoneNumberMatcher.isExactNumberMatch(
                        incomingRawNumber = deviceEntry.number,
                        targetRawNumber = carrierLog.phoneNumber
                    )
                }
                if (numberMatches) {
                    bestMatch = carrierLog
                    bestDelta = delta
                }
            }

            if (bestMatch != null) {
                result[deviceEntry.id] = TreatedCallBadgeInfo(
                    isSilenced = bestMatch.isSilenced,
                    carrierLabel = bestMatch.effectiveCarrierLabel
                )
            }
        }
        return result
    }

    /**
     * Finds incoming/missed/rejected entries in Android's system [deviceLogs] whose cached
     * carrier display name matches an explicit spam warning (e.g., `"Spam Likely"`,
     * `"Suspected Spam"`, `"Scam Likely"`) and that are not already logged in [screenedLogs].
     */
    fun findDeviceCarrierSpamEntries(
        deviceLogs: List<DeviceCallLogEntry>,
        screenedLogs: List<BlockedCallLogEntity>,
        windowMillis: Long = DEFAULT_CORRELATION_WINDOW_MS
    ): List<DeviceCallLogEntry> {
        if (deviceLogs.isEmpty()) return emptyList()
        val correlatedIds = correlateDeviceCallLogs(
            deviceLogs = deviceLogs,
            screenedLogs = screenedLogs,
            windowMillis = windowMillis
        ).keys
        return deviceLogs.filter { entry ->
            entry.type != DeviceCallType.OUTGOING &&
                entry.id !in correlatedIds &&
                CarrierSpamDetector.isExplicitSpamLabel(entry.cachedName)
        }
    }
}
