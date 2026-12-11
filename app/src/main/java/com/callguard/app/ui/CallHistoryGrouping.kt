package com.callguard.app.ui

import com.callguard.app.data.repository.DeviceCallLogEntry
import com.callguard.app.data.repository.DeviceContactEntry
import com.callguard.app.telecom.PhoneNumberMatcher
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Chronological bucket for grouping call history entries under Today, Yesterday, and Older headers.
 */
enum class CallDateSection {
    TODAY,
    YESTERDAY,
    OLDER
}

/**
 * A non-empty date group of recent call log entries.
 */
data class GroupedCallHistorySection(
    val section: CallDateSection,
    val calls: List<DeviceCallLogEntry>
)

/**
 * Pure utility that groups recent calls into Today, Yesterday, and Older sections
 * while preserving the original descending chronological order within each group.
 */
object CallHistoryGrouper {

    fun groupByDateSection(
        calls: List<DeviceCallLogEntry>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<GroupedCallHistorySection> {
        if (calls.isEmpty()) return emptyList()

        val startOfToday = startOfDayMillis(nowMillis, timeZone)
        val startOfYesterday = startOfPreviousDayMillis(startOfToday, timeZone)

        val todayCalls = mutableListOf<DeviceCallLogEntry>()
        val yesterdayCalls = mutableListOf<DeviceCallLogEntry>()
        val olderCalls = mutableListOf<DeviceCallLogEntry>()

        for (entry in calls) {
            when {
                entry.dateMillis >= startOfToday -> todayCalls.add(entry)
                entry.dateMillis >= startOfYesterday -> yesterdayCalls.add(entry)
                else -> olderCalls.add(entry)
            }
        }

        return buildList {
            if (todayCalls.isNotEmpty()) {
                add(GroupedCallHistorySection(CallDateSection.TODAY, todayCalls))
            }
            if (yesterdayCalls.isNotEmpty()) {
                add(GroupedCallHistorySection(CallDateSection.YESTERDAY, yesterdayCalls))
            }
            if (olderCalls.isNotEmpty()) {
                add(GroupedCallHistorySection(CallDateSection.OLDER, olderCalls))
            }
        }
    }

    internal fun startOfDayMillis(timestampMillis: Long, timeZone: TimeZone): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = timestampMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    internal fun startOfPreviousDayMillis(startOfTodayMillis: Long, timeZone: TimeZone): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = startOfTodayMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        return cal.timeInMillis
    }
}

/**
 * Formats recent call timestamps in Google Phone style:
 * - Under 1 minute ago -> "Just now"
 * - 1 to 59 minutes ago -> "3 min. ago"
 * - Earlier today -> "12:11"
 * - Yesterday or within last 6 days -> "Thu, 20:58"
 * - Older in same year -> "Dec 4, 14:20"
 * - Previous years -> "Dec 4, 2025"
 */
object CallTimestampFormatter {

    private const val ONE_MINUTE_MS = 60_000L
    private const val ONE_HOUR_MS = 3_600_000L

    fun formatRecentCallTime(
        timestampMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale.getDefault()
    ): String {
        val diffMillis = nowMillis - timestampMillis
        if (diffMillis in 0L until ONE_MINUTE_MS) {
            return "Just now"
        }
        if (diffMillis in ONE_MINUTE_MS until ONE_HOUR_MS) {
            val minutes = (diffMillis / ONE_MINUTE_MS).coerceAtLeast(1L)
            return "$minutes min. ago"
        }

        val startOfToday = CallHistoryGrouper.startOfDayMillis(nowMillis, timeZone)
        if (timestampMillis >= startOfToday && diffMillis >= 0L) {
            return formatWithPattern(timestampMillis, "HH:mm", timeZone, locale)
        }

        val sixDaysAgoCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = startOfToday
            add(Calendar.DAY_OF_YEAR, -6)
        }
        if (timestampMillis >= sixDaysAgoCal.timeInMillis && diffMillis >= 0L) {
            return formatWithPattern(timestampMillis, "EEE, HH:mm", timeZone, locale)
        }

        val nowYear = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }.get(Calendar.YEAR)
        val entryYear = Calendar.getInstance(timeZone).apply { timeInMillis = timestampMillis }.get(Calendar.YEAR)
        return if (nowYear == entryYear) {
            formatWithPattern(timestampMillis, "MMM d, HH:mm", timeZone, locale)
        } else {
            formatWithPattern(timestampMillis, "MMM d, yyyy", timeZone, locale)
        }
    }

    private fun formatWithPattern(
        timestampMillis: Long,
        pattern: String,
        timeZone: TimeZone,
        locale: Locale
    ): String {
        val sdf = SimpleDateFormat(pattern, locale).apply {
            this.timeZone = timeZone
        }
        return sdf.format(Date(timestampMillis))
    }
}

/**
 * Resolves the Favourites carousel shown on the Home tab:
 * 1. Always prioritizes Android starred contacts and in-app pinned favourites.
 * 2. When no starred/pinned favourites exist yet, surfaces top frequent saved contacts
 *    so the Favourites strip is immediately useful out of the box.
 */
object FavouritesResolver {

    fun buildFavourites(
        contacts: List<DeviceContactEntry>,
        recentCalls: List<DeviceCallLogEntry>,
        pinnedNumbers: Set<String>,
        maxFallback: Int = 8
    ): List<DeviceContactEntry> {
        if (contacts.isEmpty()) return emptyList()

        val explicit = mutableListOf<DeviceContactEntry>()
        val seenKeys = HashSet<String>()

        for (contact in contacts) {
            val key = contact.normalizedNumber.ifBlank { contact.phoneNumber }
            val isExplicitFavourite = contact.isStarred || key in pinnedNumbers
            if (isExplicitFavourite && seenKeys.add(key)) {
                explicit.add(contact)
            }
        }
        if (explicit.isNotEmpty()) {
            return explicit
        }

        // Fallback: rank saved contacts by recent call interactions so Favourites is populated
        val frequencyByNormalized = HashMap<String, Int>()
        val recencyOrder = HashMap<String, Int>()
        recentCalls.forEachIndexed { index, call ->
            val key = PhoneNumberMatcher.normalize(call.number).ifBlank { call.number.trim() }
            if (key.isNotEmpty()) {
                frequencyByNormalized[key] = (frequencyByNormalized[key] ?: 0) + 1
                recencyOrder.putIfAbsent(key, index)
            }
        }

        val uniqueContacts = contacts.distinctBy { it.normalizedNumber.ifBlank { it.phoneNumber } }
        return uniqueContacts
            .sortedWith(
                compareByDescending<DeviceContactEntry> {
                    val key = it.normalizedNumber.ifBlank { it.phoneNumber }
                    frequencyByNormalized[key] ?: 0
                }.thenBy {
                    val key = it.normalizedNumber.ifBlank { it.phoneNumber }
                    recencyOrder[key] ?: Int.MAX_VALUE
                }.thenBy { it.displayName.lowercase() }
            )
            .take(maxFallback)
    }
}
