package com.callguard.app.telecom

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * Snapshot of Android's battery optimization and background restriction state for CallGuard.
 *
 * When [isIgnoringBatteryOptimizations] is true and [isBackgroundRestricted] is false,
 * [PrefixCallScreeningService] and background call recording can operate reliably without
 * being throttled by Doze mode or OEM task killers.
 */
data class BatteryOptimizationStatus(
    val isIgnoringBatteryOptimizations: Boolean = false,
    val isBackgroundRestricted: Boolean = false
) {
    /** True when CallGuard is excluded from battery optimizations and not background-restricted. */
    val isUnrestricted: Boolean
        get() = isIgnoringBatteryOptimizations && !isBackgroundRestricted
}

/**
 * Helper for inspecting Android battery optimization status and launching the system
 * battery optimization exemption flow with safe fallbacks across OEM devices.
 */
object BatteryOptimizationHelper {

    fun getStatus(context: Context): BatteryOptimizationStatus {
        val powerManager = context.getSystemService(PowerManager::class.java)
        val isIgnoring = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true

        val activityManager = context.getSystemService(ActivityManager::class.java)
        val isRestricted = activityManager?.isBackgroundRestricted == true

        return BatteryOptimizationStatus(
            isIgnoringBatteryOptimizations = isIgnoring,
            isBackgroundRestricted = isRestricted
        )
    }

    /**
     * Returns true when Android's background restriction toggle is enabled for CallCalm.
     * On Android 13–16, `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` cannot clear background
     * restriction; users must switch **App battery usage → Unrestricted** on the App Info screen.
     */
    fun shouldOpenAppInfoDirectly(status: BatteryOptimizationStatus): Boolean {
        return status.isBackgroundRestricted
    }

    /**
     * Builds the recommended [Intent] to fix CallCalm's battery status based on [status]:
     * opens App Info directly when background-restricted (or when the direct system prompt is
     * unavailable), otherwise invokes the direct battery exemption dialog.
     */
    fun createRecommendedFixIntent(
        context: Context,
        status: BatteryOptimizationStatus
    ): Intent {
        if (shouldOpenAppInfoDirectly(status)) {
            return createAppBatteryInfoIntent(context)
        }
        return createRequestExemptionIntent(context)
    }

    /**
     * Builds the direct system dialog [Intent] requesting battery optimization exemption for
     * CallGuard. Falls back gracefully to CallGuard's App Info screen or the global battery
     * optimization settings list if an OEM firmware does not resolve the direct prompt.
     */
    fun createRequestExemptionIntent(context: Context): Intent {
        val directPromptIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        )
        if (directPromptIntent.resolveActivity(context.packageManager) != null) {
            return directPromptIntent
        }
        return createBatterySettingsIntent(context)
    }

    /**
     * Builds an [Intent] opening CallCalm's own App Info screen where users on Android 13–16
     * (including AI+ / nxtQ) can set **App battery usage → Unrestricted** directly.
     */
    fun createAppBatteryInfoIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
    }

    /**
     * Builds an [Intent] opening CallCalm's App Info page (where **App battery usage → Unrestricted**
     * lives on Android 13–16), falling back to the global Battery Optimization settings list if needed.
     */
    fun createBatterySettingsIntent(context: Context): Intent {
        val appInfoIntent = createAppBatteryInfoIntent(context)
        if (appInfoIntent.resolveActivity(context.packageManager) != null) {
            return appInfoIntent
        }
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    }

    /**
     * Pure gating rule deciding whether to automatically display the guided battery
     * optimization rationale modal after a user enables a background-sensitive feature
     * (such as Call Screening or Call Recording).
     */
    fun shouldShowGuidedPrompt(
        status: BatteryOptimizationStatus,
        isPromptDismissed: Boolean,
        isBackgroundFeatureActive: Boolean
    ): Boolean {
        if (!isBackgroundFeatureActive) return false
        if (status.isUnrestricted) return false
        return !isPromptDismissed
    }
}
