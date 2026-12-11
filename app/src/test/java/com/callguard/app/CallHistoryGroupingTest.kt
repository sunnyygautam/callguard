package com.callguard.app

import com.callguard.app.data.repository.DeviceCallLogEntry
import com.callguard.app.data.repository.DeviceCallType
import com.callguard.app.data.repository.DeviceContactEntry
import com.callguard.app.ui.CallDateSection
import com.callguard.app.ui.CallHistoryGrouper
import com.callguard.app.ui.CallTimestampFormatter
import com.callguard.app.ui.FavouritesResolver
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class CallHistoryGroupingTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun utcMillis(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(utc).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun formatRecentCallTime_formatsJustNowMinutesAgoTodayYesterdayAndOlder() {
        val now = utcMillis(2026, Calendar.DECEMBER, 11, 15, 5) // Fri Dec 11, 15:05 UTC

        assertEquals(
            "Just now",
            CallTimestampFormatter.formatRecentCallTime(now - 25_000L, now, utc, Locale.US)
        )
        assertEquals(
            "3 min. ago",
            CallTimestampFormatter.formatRecentCallTime(now - 3 * 60_000L, now, utc, Locale.US)
        )
        assertEquals(
            "59 min. ago",
            CallTimestampFormatter.formatRecentCallTime(now - 59 * 60_000L, now, utc, Locale.US)
        )
        assertEquals(
            "12:11",
            CallTimestampFormatter.formatRecentCallTime(
                utcMillis(2026, Calendar.DECEMBER, 11, 12, 11),
                now,
                utc,
                Locale.US
            )
        )
        assertEquals(
            "Thu, 20:58",
            CallTimestampFormatter.formatRecentCallTime(
                utcMillis(2026, Calendar.DECEMBER, 10, 20, 58),
                now,
                utc,
                Locale.US
            )
        )
        assertEquals(
            "Nov 20, 09:30",
            CallTimestampFormatter.formatRecentCallTime(
                utcMillis(2026, Calendar.NOVEMBER, 20, 9, 30),
                now,
                utc,
                Locale.US
            )
        )
    }

    @Test
    fun groupByDateSection_groupsIntoTodayYesterdayAndOlderInOrder() {
        val now = utcMillis(2026, Calendar.DECEMBER, 11, 15, 5)
        val calls = listOf(
            DeviceCallLogEntry(1L, "+919899000001", "Alice", DeviceCallType.INCOMING, now - 3 * 60_000L, 45),
            DeviceCallLogEntry(2L, "+919899000002", "Bob", DeviceCallType.OUTGOING, utcMillis(2026, Calendar.DECEMBER, 11, 9, 10), 120),
            DeviceCallLogEntry(3L, "+919899000003", "Charlie", DeviceCallType.MISSED, utcMillis(2026, Calendar.DECEMBER, 10, 20, 58), 0),
            DeviceCallLogEntry(4L, "+919899000004", "Dana", DeviceCallType.INCOMING, utcMillis(2026, Calendar.DECEMBER, 8, 11, 0), 30)
        )

        val groups = CallHistoryGrouper.groupByDateSection(calls, now, utc)

        assertEquals(3, groups.size)
        assertEquals(CallDateSection.TODAY, groups[0].section)
        assertEquals(listOf(1L, 2L), groups[0].calls.map { it.id })
        assertEquals(CallDateSection.YESTERDAY, groups[1].section)
        assertEquals(listOf(3L), groups[1].calls.map { it.id })
        assertEquals(CallDateSection.OLDER, groups[2].section)
        assertEquals(listOf(4L), groups[2].calls.map { it.id })
    }

    @Test
    fun favouritesResolver_prioritizesStarredAndPinnedThenFallsBackToFrequent() {
        val c1 = DeviceContactEntry(1L, "Aadhar Number", "+919800000001", "+919800000001", isStarred = true)
        val c2 = DeviceContactEntry(2L, "Papa Airtel", "+919800000002", "+919800000002", isStarred = false)
        val c3 = DeviceContactEntry(3L, "Sunny Jio2", "+919800000003", "+919800000003", isStarred = false)

        val explicit = FavouritesResolver.buildFavourites(
            contacts = listOf(c1, c2, c3),
            recentCalls = emptyList(),
            pinnedNumbers = setOf("+919800000002")
        )
        assertEquals(listOf(1L, 2L), explicit.map { it.id })

        val fallback = FavouritesResolver.buildFavourites(
            contacts = listOf(c2, c3),
            recentCalls = listOf(
                DeviceCallLogEntry(10L, "+919800000003", "Sunny Jio2", DeviceCallType.OUTGOING, 1000L, 10),
                DeviceCallLogEntry(11L, "+919800000003", "Sunny Jio2", DeviceCallType.INCOMING, 900L, 10)
            ),
            pinnedNumbers = emptySet()
        )
        assertEquals(listOf(3L, 2L), fallback.map { it.id })
    }
}
