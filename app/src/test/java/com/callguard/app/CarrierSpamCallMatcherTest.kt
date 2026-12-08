package com.callguard.app

import com.callguard.app.data.backup.BackupJsonSerializer
import com.callguard.app.data.backup.CallGuardBackupPayload
import com.callguard.app.data.local.BlockedCallLogEntity
import com.callguard.app.data.local.CallScreeningActionType
import com.callguard.app.data.repository.DeviceCallLogEntry
import com.callguard.app.data.repository.DeviceCallType
import com.callguard.app.ui.BlockedHistoryFilter
import com.callguard.app.ui.CarrierSpamActivityFilter
import com.callguard.app.ui.CarrierSpamCallMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarrierSpamCallMatcherTest {

    @Test
    fun blockedCallLogEntity_identifiesExplicitSilencedAndBlockedCarrierSpamRecords() {
        val silencedCarrier = BlockedCallLogEntity(
            id = 1L,
            phoneNumber = "+14155550100",
            normalizedNumber = "+14155550100",
            matchedPrefix = BlockedCallLogEntity.CARRIER_SPAM_PREFIX_KEY,
            matchedLabel = "Carrier reported: Spam Likely (Silenced)",
            blockedAt = 1_765_000_000_000L,
            actionTaken = CallScreeningActionType.SILENCED,
            carrierSpamLabel = "Spam Likely"
        )
        val blockedCarrier = BlockedCallLogEntity(
            id = 2L,
            phoneNumber = "+14155550101",
            normalizedNumber = "+14155550101",
            matchedPrefix = BlockedCallLogEntity.CARRIER_SPAM_PREFIX_KEY,
            matchedLabel = "Carrier reported: Scam Likely",
            blockedAt = 1_765_000_010_000L,
            actionTaken = CallScreeningActionType.BLOCKED,
            carrierSpamLabel = "Scam Likely"
        )
        val prefixBlocked = BlockedCallLogEntity(
            id = 3L,
            phoneNumber = "+911408829911",
            normalizedNumber = "+911408829911",
            matchedPrefix = "+91140",
            matchedLabel = "Telemarketer Series",
            blockedAt = 1_765_000_020_000L,
            actionTaken = CallScreeningActionType.BLOCKED,
            carrierSpamLabel = ""
        )

        assertTrue(silencedCarrier.isCarrierReportedSpam)
        assertTrue(silencedCarrier.isSilenced)
        assertFalse(silencedCarrier.isBlocked)
        assertEquals("Spam Likely", silencedCarrier.effectiveCarrierLabel)

        assertTrue(blockedCarrier.isCarrierReportedSpam)
        assertFalse(blockedCarrier.isSilenced)
        assertTrue(blockedCarrier.isBlocked)
        assertEquals("Scam Likely", blockedCarrier.effectiveCarrierLabel)

        assertFalse(prefixBlocked.isCarrierReportedSpam)
        assertFalse(prefixBlocked.isSilenced)
        assertTrue(prefixBlocked.isBlocked)
    }

    @Test
    fun blockedCallLogEntity_infersSilencedAndCleanCarrierLabelForLegacyRecords() {
        val legacySilenced = BlockedCallLogEntity(
            id = 10L,
            phoneNumber = "+18005550123",
            normalizedNumber = "+18005550123",
            matchedPrefix = BlockedCallLogEntity.CARRIER_SPAM_PREFIX_KEY,
            matchedLabel = "Carrier reported: Suspected Spam (Silenced)",
            blockedAt = 1_765_000_000_000L,
            actionTaken = CallScreeningActionType.BLOCKED,
            carrierSpamLabel = ""
        )

        assertTrue(legacySilenced.isCarrierReportedSpam)
        assertTrue(legacySilenced.isSilenced)
        assertFalse(legacySilenced.isBlocked)
        assertEquals("Suspected Spam", legacySilenced.effectiveCarrierLabel)
    }

    @Test
    fun filterCarrierSpamLogs_excludesNonCarrierLogsAndAppliesActionFilters() {
        val logs = sampleMixedLogs()

        val allCarrier = CarrierSpamCallMatcher.filterCarrierSpamLogs(logs, CarrierSpamActivityFilter.ALL)
        val silencedCarrier = CarrierSpamCallMatcher.filterCarrierSpamLogs(logs, CarrierSpamActivityFilter.SILENCED)
        val blockedCarrier = CarrierSpamCallMatcher.filterCarrierSpamLogs(logs, CarrierSpamActivityFilter.BLOCKED)

        assertEquals(listOf(1L, 2L), allCarrier.map { it.id })
        assertEquals(listOf(1L), silencedCarrier.map { it.id })
        assertEquals(listOf(2L), blockedCarrier.map { it.id })
    }

    @Test
    fun filterBlockedHistoryLogs_supportsAllCarrierSpamBlockedAndSilencedFilters() {
        val logs = sampleMixedLogs()

        assertEquals(
            listOf(1L, 2L, 3L, 4L),
            CarrierSpamCallMatcher.filterBlockedHistoryLogs(logs, BlockedHistoryFilter.ALL).map { it.id }
        )
        assertEquals(
            listOf(1L, 2L),
            CarrierSpamCallMatcher.filterBlockedHistoryLogs(logs, BlockedHistoryFilter.CARRIER_SPAM).map { it.id }
        )
        assertEquals(
            listOf(2L, 3L),
            CarrierSpamCallMatcher.filterBlockedHistoryLogs(logs, BlockedHistoryFilter.BLOCKED).map { it.id }
        )
        assertEquals(
            listOf(1L, 4L),
            CarrierSpamCallMatcher.filterBlockedHistoryLogs(logs, BlockedHistoryFilter.SILENCED).map { it.id }
        )
    }

    @Test
    fun correlateDeviceCallLogs_matchesFormattedIncomingAndMissedCallsWithinWindow() {
        val baseTime = 1_765_000_000_000L
        val screenedLogs = listOf(
            BlockedCallLogEntity(
                id = 100L,
                phoneNumber = "+919876543210",
                normalizedNumber = "+919876543210",
                matchedPrefix = BlockedCallLogEntity.CARRIER_SPAM_PREFIX_KEY,
                matchedLabel = "Carrier reported: Spam Likely (Silenced)",
                blockedAt = baseTime,
                actionTaken = CallScreeningActionType.SILENCED,
                carrierSpamLabel = "Spam Likely"
            ),
            BlockedCallLogEntity(
                id = 101L,
                phoneNumber = "+14155550199",
                normalizedNumber = "+14155550199",
                matchedPrefix = BlockedCallLogEntity.CARRIER_SPAM_PREFIX_KEY,
                matchedLabel = "Carrier reported: Scam Likely",
                blockedAt = baseTime + 500_000L,
                actionTaken = CallScreeningActionType.BLOCKED,
                carrierSpamLabel = "Scam Likely"
            ),
            BlockedCallLogEntity(
                id = 102L,
                phoneNumber = "+911408829911",
                normalizedNumber = "+911408829911",
                matchedPrefix = "+91140",
                matchedLabel = "Telemarketer Series",
                blockedAt = baseTime + 600_000L,
                actionTaken = CallScreeningActionType.BLOCKED,
                carrierSpamLabel = ""
            )
        )

        val deviceLogs = listOf(
            // Formatted incoming/missed call 15 seconds after carrier spam silence
            DeviceCallLogEntry(
                id = 1L,
                number = "+91 98765 43210",
                cachedName = null,
                type = DeviceCallType.MISSED,
                dateMillis = baseTime + 15_000L,
                durationSeconds = 0L
            ),
            // Outgoing call to the same number within window must NOT be badged
            DeviceCallLogEntry(
                id = 2L,
                number = "+919876543210",
                cachedName = null,
                type = DeviceCallType.OUTGOING,
                dateMillis = baseTime + 20_000L,
                durationSeconds = 12L
            ),
            // Rejected call matching blocked carrier spam within window
            DeviceCallLogEntry(
                id = 3L,
                number = "+1 (415) 555-0199",
                cachedName = null,
                type = DeviceCallType.REJECTED,
                dateMillis = baseTime + 505_000L,
                durationSeconds = 0L
            ),
            // Incoming call outside ±2 minute window must NOT be badged
            DeviceCallLogEntry(
                id = 4L,
                number = "+919876543210",
                cachedName = null,
                type = DeviceCallType.INCOMING,
                dateMillis = baseTime + 300_000L,
                durationSeconds = 45L
            ),
            // Non-carrier prefix-blocked call must NOT get a carrier spam badge
            DeviceCallLogEntry(
                id = 5L,
                number = "+911408829911",
                cachedName = null,
                type = DeviceCallType.REJECTED,
                dateMillis = baseTime + 602_000L,
                durationSeconds = 0L
            )
        )

        val treatments = CarrierSpamCallMatcher.correlateDeviceCallLogs(deviceLogs, screenedLogs)

        val missedBadge = treatments[1L]
        assertNotNull(missedBadge)
        assertTrue(missedBadge!!.isSilenced)
        assertEquals("Spam Likely", missedBadge.carrierLabel)

        assertNull(treatments[2L])

        val rejectedBadge = treatments[3L]
        assertNotNull(rejectedBadge)
        assertFalse(rejectedBadge!!.isSilenced)
        assertEquals("Scam Likely", rejectedBadge.carrierLabel)

        assertNull(treatments[4L])
        assertNull(treatments[5L])
    }

    @Test
    fun correlateDeviceCallLogs_selectsClosestCarrierLogTimestampWhenMultipleExist() {
        val baseTime = 1_765_000_000_000L
        val screenedLogs = listOf(
            BlockedCallLogEntity(
                id = 201L,
                phoneNumber = "+14155550155",
                normalizedNumber = "+14155550155",
                matchedPrefix = BlockedCallLogEntity.CARRIER_SPAM_PREFIX_KEY,
                matchedLabel = "Carrier reported: Spam Likely (Silenced)",
                blockedAt = baseTime,
                actionTaken = CallScreeningActionType.SILENCED,
                carrierSpamLabel = "Spam Likely"
            ),
            BlockedCallLogEntity(
                id = 202L,
                phoneNumber = "+14155550155",
                normalizedNumber = "+14155550155",
                matchedPrefix = BlockedCallLogEntity.CARRIER_SPAM_PREFIX_KEY,
                matchedLabel = "Carrier reported: Fraud Risk",
                blockedAt = baseTime + 50_000L,
                actionTaken = CallScreeningActionType.BLOCKED,
                carrierSpamLabel = "Fraud Risk"
            )
        )

        val deviceLogs = listOf(
            DeviceCallLogEntry(
                id = 10L,
                number = "+14155550155",
                cachedName = null,
                type = DeviceCallType.REJECTED,
                dateMillis = baseTime + 52_000L,
                durationSeconds = 0L
            )
        )

        val badge = CarrierSpamCallMatcher.correlateDeviceCallLogs(deviceLogs, screenedLogs)[10L]
        assertNotNull(badge)
        assertFalse(badge!!.isSilenced)
        assertEquals("Fraud Risk", badge.carrierLabel)
    }

    @Test
    fun backupJsonSerializer_roundTripsActionTakenAndCarrierSpamLabelAndSupportsLegacySilenced() {
        val payload = CallGuardBackupPayload(
            exportedAtMillis = 1_765_000_000_000L,
            blockedCallHistory = listOf(
                BlockedCallLogEntity(
                    id = 1L,
                    phoneNumber = "+14155550188",
                    normalizedNumber = "+14155550188",
                    matchedPrefix = BlockedCallLogEntity.CARRIER_SPAM_PREFIX_KEY,
                    matchedLabel = "Carrier reported: Spam Likely (Silenced)",
                    blockedAt = 1_765_000_000_000L,
                    actionTaken = CallScreeningActionType.SILENCED,
                    carrierSpamLabel = "Spam Likely"
                )
            )
        )

        val json = BackupJsonSerializer.serialize(payload)
        assertTrue(json.contains("\"actionTaken\": \"SILENCED\""))
        assertTrue(json.contains("\"carrierSpamLabel\": \"Spam Likely\""))

        val restored = BackupJsonSerializer.deserialize(json)
        assertEquals(1, restored.blockedCallHistory.size)
        assertEquals(CallScreeningActionType.SILENCED, restored.blockedCallHistory[0].actionTaken)
        assertEquals("Spam Likely", restored.blockedCallHistory[0].carrierSpamLabel)
        assertTrue(restored.blockedCallHistory[0].isSilenced)

        val legacySilencedJson = """
            {
              "schemaVersion": 2,
              "appName": "CallGuard",
              "exportedAtMillis": 1765000000000,
              "blockedCallHistory": [
                {
                  "id": 9,
                  "phoneNumber": "+14155550199",
                  "normalizedNumber": "+14155550199",
                  "matchedPrefix": "Carrier Spam",
                  "matchedLabel": "Carrier reported: Telemarketer (Silenced)",
                  "blockedAtMillis": 1765000000000
                }
              ],
              "contacts": []
            }
        """.trimIndent()

        val legacyRestored = BackupJsonSerializer.deserialize(legacySilencedJson)
        assertEquals(1, legacyRestored.blockedCallHistory.size)
        assertEquals(CallScreeningActionType.SILENCED, legacyRestored.blockedCallHistory[0].actionTaken)
        assertTrue(legacyRestored.blockedCallHistory[0].isSilenced)
        assertEquals("Telemarketer", legacyRestored.blockedCallHistory[0].effectiveCarrierLabel)
    }

    private fun sampleMixedLogs(): List<BlockedCallLogEntity> = listOf(
        BlockedCallLogEntity(
            id = 1L,
            phoneNumber = "+14155550100",
            normalizedNumber = "+14155550100",
            matchedPrefix = BlockedCallLogEntity.CARRIER_SPAM_PREFIX_KEY,
            matchedLabel = "Carrier reported: Spam Likely (Silenced)",
            blockedAt = 4_000L,
            actionTaken = CallScreeningActionType.SILENCED,
            carrierSpamLabel = "Spam Likely"
        ),
        BlockedCallLogEntity(
            id = 2L,
            phoneNumber = "+14155550101",
            normalizedNumber = "+14155550101",
            matchedPrefix = BlockedCallLogEntity.CARRIER_SPAM_PREFIX_KEY,
            matchedLabel = "Carrier reported: Scam Likely",
            blockedAt = 3_000L,
            actionTaken = CallScreeningActionType.BLOCKED,
            carrierSpamLabel = "Scam Likely"
        ),
        BlockedCallLogEntity(
            id = 3L,
            phoneNumber = "+911408829911",
            normalizedNumber = "+911408829911",
            matchedPrefix = "+91140",
            matchedLabel = "Telemarketer Series",
            blockedAt = 2_000L,
            actionTaken = CallScreeningActionType.BLOCKED,
            carrierSpamLabel = ""
        ),
        BlockedCallLogEntity(
            id = 4L,
            phoneNumber = "+18005550122",
            normalizedNumber = "+18005550122",
            matchedPrefix = "+1800",
            matchedLabel = "Promo Series (Silenced)",
            blockedAt = 1_000L,
            actionTaken = CallScreeningActionType.SILENCED,
            carrierSpamLabel = ""
        )
    )
}
