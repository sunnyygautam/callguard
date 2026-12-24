package com.callguard.app

import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import com.callguard.app.telecom.BatteryOptimizationStatus
import com.callguard.app.telecom.CallAudioEndpointType
import com.callguard.app.telecom.CallScreeningStatus
import com.callguard.app.telecom.CallSessionManager
import com.callguard.app.telecom.DeviceCompatibilityHelper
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
}
