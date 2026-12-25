package com.callguard.app

import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import com.callguard.app.data.local.BlockedCallLogEntity
import com.callguard.app.data.repository.DeviceCallLogEntry
import com.callguard.app.data.repository.DeviceCallType
import com.callguard.app.data.repository.DeviceContactEntry
import com.callguard.app.telecom.BatteryOptimizationHelper
import com.callguard.app.telecom.BatteryOptimizationStatus
import com.callguard.app.telecom.CallAudioEndpointType
import com.callguard.app.telecom.CallScreeningStatus
import com.callguard.app.telecom.CallSessionManager
import com.callguard.app.telecom.CarrierSpamDetector
import com.callguard.app.telecom.DeviceCompatibilityHelper
import com.callguard.app.ui.CarrierSpamCallMatcher
import com.callguard.app.ui.ContactsAlphabetGrouper
import com.callguard.app.ui.ContactsTabFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallCompatibilityTest {

    @Test
    fun mapCallEndpointType_mapsStandardTelecomConstants() {
        assertEquals(
            CallAudioEndpointType.SPEAKER,
            CallSessionManager.mapCallEndpointType(CallEndpoint.TYPE_SPEAKER)
        )
        assertEquals(
            CallAudioEndpointType.BLUETOOTH,
            CallSessionManager.mapCallEndpointType(CallEndpoint.TYPE_BLUETOOTH)
        )
        assertEquals(
            CallAudioEndpointType.WIRED_HEADSET,
            CallSessionManager.mapCallEndpointType(CallEndpoint.TYPE_WIRED_HEADSET)
        )
        assertEquals(
            CallAudioEndpointType.STREAMING,
            CallSessionManager.mapCallEndpointType(CallEndpoint.TYPE_STREAMING)
        )
        assertEquals(
            CallAudioEndpointType.EARPIECE,
            CallSessionManager.mapCallEndpointType(CallEndpoint.TYPE_EARPIECE)
        )
    }

    @Test
    @Suppress("DEPRECATION")
    fun mapAudioRouteToEndpointType_mapsApi33Routes() {
        assertEquals(
            CallAudioEndpointType.SPEAKER,
            CallSessionManager.mapAudioRouteToEndpointType(CallAudioState.ROUTE_SPEAKER)
        )
        assertEquals(
            CallAudioEndpointType.BLUETOOTH,
            CallSessionManager.mapAudioRouteToEndpointType(CallAudioState.ROUTE_BLUETOOTH)
        )
        assertEquals(
            CallAudioEndpointType.WIRED_HEADSET,
            CallSessionManager.mapAudioRouteToEndpointType(CallAudioState.ROUTE_WIRED_HEADSET)
        )
        assertEquals(
            CallAudioEndpointType.EARPIECE,
            CallSessionManager.mapAudioRouteToEndpointType(CallAudioState.ROUTE_EARPIECE)
        )
    }

    @Test
    fun chooseNextAudioEndpointType_togglesTwoRoutesAndCyclesBluetooth() {
        val twoRoutes = listOf(CallAudioEndpointType.EARPIECE, CallAudioEndpointType.SPEAKER)
        assertEquals(
            CallAudioEndpointType.SPEAKER,
            CallSessionManager.chooseNextAudioEndpointType(CallAudioEndpointType.EARPIECE, twoRoutes)
        )
        assertEquals(
            CallAudioEndpointType.EARPIECE,
            CallSessionManager.chooseNextAudioEndpointType(CallAudioEndpointType.SPEAKER, twoRoutes)
        )

        val threeRoutes = listOf(
            CallAudioEndpointType.EARPIECE,
            CallAudioEndpointType.SPEAKER,
            CallAudioEndpointType.BLUETOOTH
        )
        assertEquals(
            CallAudioEndpointType.SPEAKER,
            CallSessionManager.chooseNextAudioEndpointType(CallAudioEndpointType.EARPIECE, threeRoutes)
        )
        assertEquals(
            CallAudioEndpointType.BLUETOOTH,
            CallSessionManager.chooseNextAudioEndpointType(CallAudioEndpointType.SPEAKER, threeRoutes)
        )
        assertEquals(
            CallAudioEndpointType.EARPIECE,
            CallSessionManager.chooseNextAudioEndpointType(CallAudioEndpointType.BLUETOOTH, threeRoutes)
        )
    }

    @Test
    fun buildDeviceInfo_detectsAiPlusNova2UltraOnAndroid16() {
        val info = DeviceCompatibilityHelper.buildDeviceInfo(
            manufacturer = "AI+",
            model = "Nova 2 Ultra",
            display = "nxtQ v1.0",
            androidVersion = "16",
            apiLevel = 36
        )
        assertTrue(info.isAiPlusOrNxtQ)
        assertTrue(info.isAndroid13To16Supported)
        assertEquals("AI+ Nova 2 Ultra", info.displayDeviceName)
    }

    @Test
    fun buildDeviceInfo_flagsUnsupportedPreApi33() {
        val info = DeviceCompatibilityHelper.buildDeviceInfo(
            manufacturer = "Google",
            model = "Pixel 6",
            display = "SP2A",
            androidVersion = "12",
            apiLevel = 32
        )
        assertFalse(info.isAiPlusOrNxtQ)
        assertFalse(info.isAndroid13To16Supported)
    }

    @Test
    fun buildHealthSnapshot_excludesOptionalOverlayFromRequiredCount() {
        val allRequired = DeviceCompatibilityHelper.buildHealthSnapshot(
            screeningStatus = CallScreeningStatus(
                isRoleSupported = true,
                isRoleAvailable = true,
                isRoleHeld = true,
                isDialerRoleAvailable = true,
                isDefaultDialer = true,
                hasPhonePermissions = true,
                canDrawOverlays = false
            ),
            hasNotificationPermission = true,
            canUseFullScreenIntent = true,
            batteryOptimizationStatus = BatteryOptimizationStatus(
                isIgnoringBatteryOptimizations = true,
                isBackgroundRestricted = false
            )
        )
        assertEquals(6, allRequired.requiredReadyCount)
        assertTrue(allRequired.allRequiredReady)

        val missingFsi = allRequired.copy(canUseFullScreenIntent = false)
        assertEquals(5, missingFsi.requiredReadyCount)
        assertFalse(missingFsi.allRequiredReady)
    }

    @Test
    fun carrierSpamDetector_recognizesNewLabelsAndRejectsNegatives() {
        assertTrue(CarrierSpamDetector.isExplicitSpamLabel("Suspected Spam"))
        assertTrue(CarrierSpamDetector.isExplicitSpamLabel("Telemarketer"))
        assertTrue(CarrierSpamDetector.isExplicitSpamLabel("Potential Risk"))
        assertTrue(CarrierSpamDetector.isExplicitSpamLabel("Spam Caller"))
        assertTrue(CarrierSpamDetector.isExplicitSpamLabel("Promotional Call"))
        assertFalse(CarrierSpamDetector.isExplicitSpamLabel("Not Spam"))
        assertFalse(CarrierSpamDetector.isExplicitSpamLabel("Non-Spam"))
        assertFalse(CarrierSpamDetector.isExplicitSpamLabel("Verified Business"))
        assertFalse(CarrierSpamDetector.isExplicitSpamLabel("Rahul Jio"))
    }

    @Test
    fun blockedCallLog_countsStirShakenAndCarrierLabelAsCarrierReportedSpam() {
        val stirShakenLog = BlockedCallLogEntity(
            id = 1L,
            phoneNumber = "+919876543210",
            normalizedNumber = "+919876543210",
            matchedPrefix = BlockedCallLogEntity.STIR_SHAKEN_PREFIX_KEY,
            matchedLabel = "Caller ID verification failed",
            blockedAt = 1000L
        )
        assertTrue(stirShakenLog.isCarrierReportedSpam)
        assertTrue(stirShakenLog.effectiveCarrierLabel.contains("STIR/SHAKEN"))

        val manualRuleWithCarrierLabel = BlockedCallLogEntity(
            id = 2L,
            phoneNumber = "+911408881234",
            normalizedNumber = "+911408881234",
            matchedPrefix = "+91140",
            matchedLabel = "Telemarketer prefix",
            blockedAt = 2000L,
            carrierSpamLabel = "Suspected Spam"
        )
        assertTrue(manualRuleWithCarrierLabel.isCarrierReportedSpam)
        assertEquals("Suspected Spam", manualRuleWithCarrierLabel.effectiveCarrierLabel)
    }

    @Test
    fun findDeviceCarrierSpamEntries_returnsUncorrelatedIncomingSpamCallsOnly() {
        val now = 1_700_000_000_000L
        val alreadyLogged = BlockedCallLogEntity(
            id = 10L,
            phoneNumber = "+919999900001",
            normalizedNumber = "+919999900001",
            matchedPrefix = BlockedCallLogEntity.CARRIER_SPAM_PREFIX_KEY,
            matchedLabel = "Spam Likely",
            blockedAt = now,
            carrierSpamLabel = "Spam Likely"
        )
        val deviceLogs = listOf(
            DeviceCallLogEntry(
                id = 1L,
                number = "+919999900001",
                cachedName = "Spam Likely",
                dateMillis = now + 5_000L,
                durationSeconds = 0L,
                type = DeviceCallType.REJECTED
            ),
            DeviceCallLogEntry(
                id = 2L,
                number = "+919999900002",
                cachedName = "Suspected Spam",
                dateMillis = now + 20_000L,
                durationSeconds = 0L,
                type = DeviceCallType.MISSED
            ),
            DeviceCallLogEntry(
                id = 3L,
                number = "+919999900003",
                cachedName = "Scam Likely",
                dateMillis = now + 30_000L,
                durationSeconds = 0L,
                type = DeviceCallType.OUTGOING
            ),
            DeviceCallLogEntry(
                id = 4L,
                number = "+919999900004",
                cachedName = "Mom",
                dateMillis = now + 40_000L,
                durationSeconds = 120L,
                type = DeviceCallType.INCOMING
            )
        )

        val result = CarrierSpamCallMatcher.findDeviceCarrierSpamEntries(
            deviceLogs = deviceLogs,
            screenedLogs = listOf(alreadyLogged)
        )
        assertEquals(listOf(2L), result.map { it.id })
    }

    @Test
    fun batteryHelper_opensAppInfoDirectlyWhenBackgroundRestricted() {
        assertTrue(
            BatteryOptimizationHelper.shouldOpenAppInfoDirectly(
                BatteryOptimizationStatus(
                    isIgnoringBatteryOptimizations = true,
                    isBackgroundRestricted = true
                )
            )
        )
        assertFalse(
            BatteryOptimizationHelper.shouldOpenAppInfoDirectly(
                BatteryOptimizationStatus(
                    isIgnoringBatteryOptimizations = false,
                    isBackgroundRestricted = false
                )
            )
        )
    }

    @Test
    fun contactsAlphabetGrouper_groupsAlphabeticallyAndPlacesSymbolsLast() {
        val contacts = listOf(
            DeviceContactEntry(id = 1L, displayName = "Zoya", phoneNumber = "+91100", normalizedNumber = "+91100"),
            DeviceContactEntry(id = 2L, displayName = "alice", phoneNumber = "+91101", normalizedNumber = "+91101"),
            DeviceContactEntry(id = 3L, displayName = "123 Support", phoneNumber = "123", normalizedNumber = "123"),
            DeviceContactEntry(id = 4L, displayName = "Arjun", phoneNumber = "+91102", normalizedNumber = "+91102", isStarred = true)
        )
        val sections = ContactsAlphabetGrouper.groupAlphabetically(contacts)
        assertEquals(listOf("A", "Z", "#"), sections.map { it.letter })
        assertEquals(listOf("alice", "Arjun"), sections.first().contacts.map { it.displayName })

        val favOnly = ContactsAlphabetGrouper.filterContacts(
            contacts = contacts,
            filter = ContactsTabFilter.FAVOURITES,
            query = "",
            pinnedFavouriteNumbers = setOf("+91100")
        )
        assertEquals(listOf(1L, 4L), favOnly.map { it.id })

        val searchResult = ContactsAlphabetGrouper.filterContacts(
            contacts = contacts,
            filter = ContactsTabFilter.ALL,
            query = "rju",
            pinnedFavouriteNumbers = emptySet()
        )
        assertEquals(listOf(4L), searchResult.map { it.id })
    }
}
