package com.callguard.app.telecom

import android.os.Build

/**
 * Runtime device and Android OS compatibility metadata surfaced in Shield -> Permissions & System.
 */
data class DeviceCompatibilityInfo(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val apiLevel: Int,
    val isAiPlusOrNxtQ: Boolean,
    val isAndroid13To16Supported: Boolean
) {
    val displayDeviceName: String
        get() {
            val cleanManufacturer = manufacturer.trim()
            val cleanModel = model.trim()
            return when {
                cleanManufacturer.isEmpty() -> cleanModel.ifEmpty { "Android Device" }
                cleanModel.isEmpty() -> cleanManufacturer
                cleanModel.startsWith(cleanManufacturer, ignoreCase = true) -> cleanModel
                else -> "$cleanManufacturer $cleanModel"
            }
        }
}

/**
 * Pure, JVM-testable rollup of required system permissions and roles needed for reliable
 * calling, screening, lockscreen alerts, and background recording on Android 13–16.
 */
data class SystemHealthSnapshot(
    val isDefaultDialer: Boolean,
    val isCallScreeningHeld: Boolean,
    val hasPhonePermissions: Boolean,
    val hasNotificationPermission: Boolean,
    val canUseFullScreenIntent: Boolean,
    val isBatteryUnrestricted: Boolean,
    val canDrawOverlays: Boolean
) {
    val requiredReadyCount: Int
        get() = listOf(
            isDefaultDialer,
            isCallScreeningHeld,
            hasPhonePermissions,
            hasNotificationPermission,
            canUseFullScreenIntent,
            isBatteryUnrestricted
        ).count { it }

    val requiredTotalCount: Int = 6

    val allRequiredReady: Boolean
        get() = requiredReadyCount == requiredTotalCount
}

object DeviceCompatibilityHelper {

    const val MIN_SUPPORTED_API = Build.VERSION_CODES.TIRAMISU // Android 13 (API 33)
    const val MAX_TARGETED_API = 36 // Android 16 (API 36)

    fun currentDeviceInfo(): DeviceCompatibilityInfo {
        return buildDeviceInfo(
            manufacturer = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
            display = Build.DISPLAY.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            apiLevel = Build.VERSION.SDK_INT
        )
    }

    internal fun buildDeviceInfo(
        manufacturer: String,
        model: String,
        display: String,
        androidVersion: String,
        apiLevel: Int
    ): DeviceCompatibilityInfo {
        val combined = "$manufacturer $model $display".lowercase()
        val isAiPlusOrNxtQ = combined.contains("ai+") ||
            combined.contains("aiplus") ||
            combined.contains("nova 2") ||
            combined.contains("nxtq") ||
            combined.contains("nxtquantum")
        val isSupported = apiLevel in MIN_SUPPORTED_API..MAX_TARGETED_API
        return DeviceCompatibilityInfo(
            manufacturer = manufacturer.trim(),
            model = model.trim(),
            androidVersion = androidVersion.trim().ifEmpty { apiLevel.toString() },
            apiLevel = apiLevel,
            isAiPlusOrNxtQ = isAiPlusOrNxtQ,
            isAndroid13To16Supported = isSupported
        )
    }

    fun buildHealthSnapshot(
        screeningStatus: CallScreeningStatus,
        hasNotificationPermission: Boolean,
        canUseFullScreenIntent: Boolean,
        batteryOptimizationStatus: BatteryOptimizationStatus
    ): SystemHealthSnapshot {
        return SystemHealthSnapshot(
            isDefaultDialer = screeningStatus.isDefaultDialer,
            isCallScreeningHeld = screeningStatus.isRoleHeld,
            hasPhonePermissions = screeningStatus.hasPhonePermissions,
            hasNotificationPermission = hasNotificationPermission,
            canUseFullScreenIntent = canUseFullScreenIntent,
            isBatteryUnrestricted = batteryOptimizationStatus.isUnrestricted,
            canDrawOverlays = screeningStatus.canDrawOverlays
        )
    }
}
