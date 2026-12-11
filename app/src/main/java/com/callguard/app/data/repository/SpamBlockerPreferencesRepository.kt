package com.callguard.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.spamBlockerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "call_guard_spam_blocker_prefs"
)

/**
 * Action to take when a mobile carrier reports an incoming call as spam (e.g., "Spam Likely",
 * "Scam Likely", or carrier spam metadata).
 */
enum class CarrierSpamAction {
    BLOCK,
    SILENCE;

    companion object {
        fun fromStoredValue(raw: String?): CarrierSpamAction {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BLOCK
        }
    }
}

/**
 * Policy controlling how CallCalm matches whitelisted transactional callers after a CLI
 * or campaign number change.
 */
enum class WhitelistTrustMode {
    /**
     * Strict mode: only allow whitelisted entries verified by a saved contact or exact
     * whitelisted phone number. Network business-name entries are ignored.
     */
    VERIFIED_CONTACT_ONLY,

    /**
     * Flexible mode: allow whitelisted verified contacts AND legitimate transactional callers
     * whose business identity is cryptographically attested by the mobile network
     * (STIR/SHAKEN passed + matching network business display name).
     */
    VERIFIED_CONTACT_AND_ATTESTED_BUSINESS;

    companion object {
        fun fromStoredValue(raw: String?): WhitelistTrustMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: VERIFIED_CONTACT_ONLY
        }
    }
}

/**
 * User-configurable spam blocking, ringtone, vibration, and notification settings
 * persisted locally via Jetpack DataStore.
 */
data class SpamBlockerSettings(
    val isSpamBlockerEnabled: Boolean = true,
    val doNotDisturbEnabled: Boolean = false,
    val blockBuiltInSpamSeries: Boolean = true,
    val blockHiddenPrivateCalls: Boolean = false,
    val blockSpoofedStirShakenCalls: Boolean = true,
    val blockCarrierReportedSpam: Boolean = true,
    val carrierSpamAction: CarrierSpamAction = CarrierSpamAction.BLOCK,
    val whitelistTrustMode: WhitelistTrustMode = WhitelistTrustMode.VERIFIED_CONTACT_ONLY,
    val silenceOnlyMode: Boolean = false,
    val ringtoneEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val callRecordingEnabled: Boolean = false,
    val autoRecordCalls: Boolean = false,
    val batteryOptimizationPromptDismissed: Boolean = false,
    val volumeButtonSilenceEnabled: Boolean = true,
    val powerButtonRejectEnabled: Boolean = true,
    val pinnedFavouriteNumbers: Set<String> = emptySet()
)

/**
 * Persists and streams [SpamBlockerSettings] for the Compose UI, [com.callguard.app.telecom.PrefixCallScreeningService],
 * and [com.callguard.app.telecom.CallGuardInCallService].
 */
class SpamBlockerPreferencesRepository(
    private val context: Context
) {
    private object Keys {
        val SPAM_BLOCKER_ENABLED = booleanPreferencesKey("spam_blocker_enabled")
        val DO_NOT_DISTURB_ENABLED = booleanPreferencesKey("do_not_disturb_enabled")
        val BLOCK_BUILTIN_SPAM_SERIES = booleanPreferencesKey("block_builtin_spam_series")
        val BLOCK_HIDDEN_PRIVATE_CALLS = booleanPreferencesKey("block_hidden_private_calls")
        val BLOCK_SPOOFED_STIR_SHAKEN = booleanPreferencesKey("block_spoofed_stir_shaken")
        val BLOCK_CARRIER_REPORTED_SPAM = booleanPreferencesKey("block_carrier_reported_spam")
        val CARRIER_SPAM_ACTION = stringPreferencesKey("carrier_spam_action")
        val WHITELIST_TRUST_MODE = stringPreferencesKey("whitelist_trust_mode")
        val SILENCE_ONLY_MODE = booleanPreferencesKey("silence_only_mode")
        val RINGTONE_ENABLED = booleanPreferencesKey("ringtone_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val CALL_RECORDING_ENABLED = booleanPreferencesKey("call_recording_enabled")
        val AUTO_RECORD_CALLS = booleanPreferencesKey("auto_record_calls")
        val BATTERY_OPT_PROMPT_DISMISSED = booleanPreferencesKey("battery_opt_prompt_dismissed")
        val VOLUME_BUTTON_SILENCE_ENABLED = booleanPreferencesKey("volume_button_silence_enabled")
        val POWER_BUTTON_REJECT_ENABLED = booleanPreferencesKey("power_button_reject_enabled")
        val PINNED_FAVOURITE_NUMBERS = stringSetPreferencesKey("pinned_favourite_numbers")
    }

    val settings: Flow<SpamBlockerSettings> = context.spamBlockerDataStore.data.map { prefs ->
        SpamBlockerSettings(
            isSpamBlockerEnabled = prefs[Keys.SPAM_BLOCKER_ENABLED] ?: true,
            doNotDisturbEnabled = prefs[Keys.DO_NOT_DISTURB_ENABLED] ?: false,
            blockBuiltInSpamSeries = prefs[Keys.BLOCK_BUILTIN_SPAM_SERIES] ?: true,
            blockHiddenPrivateCalls = prefs[Keys.BLOCK_HIDDEN_PRIVATE_CALLS] ?: false,
            blockSpoofedStirShakenCalls = prefs[Keys.BLOCK_SPOOFED_STIR_SHAKEN] ?: true,
            blockCarrierReportedSpam = prefs[Keys.BLOCK_CARRIER_REPORTED_SPAM] ?: true,
            carrierSpamAction = CarrierSpamAction.fromStoredValue(prefs[Keys.CARRIER_SPAM_ACTION]),
            whitelistTrustMode = WhitelistTrustMode.fromStoredValue(prefs[Keys.WHITELIST_TRUST_MODE]),
            silenceOnlyMode = prefs[Keys.SILENCE_ONLY_MODE] ?: false,
            ringtoneEnabled = prefs[Keys.RINGTONE_ENABLED] ?: true,
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            callRecordingEnabled = prefs[Keys.CALL_RECORDING_ENABLED] ?: false,
            autoRecordCalls = prefs[Keys.AUTO_RECORD_CALLS] ?: false,
            batteryOptimizationPromptDismissed = prefs[Keys.BATTERY_OPT_PROMPT_DISMISSED] ?: false,
            volumeButtonSilenceEnabled = prefs[Keys.VOLUME_BUTTON_SILENCE_ENABLED] ?: true,
            powerButtonRejectEnabled = prefs[Keys.POWER_BUTTON_REJECT_ENABLED] ?: true,
            pinnedFavouriteNumbers = prefs[Keys.PINNED_FAVOURITE_NUMBERS] ?: emptySet()
        )
    }

    suspend fun getCurrentSettings(): SpamBlockerSettings = settings.first()

    suspend fun setSpamBlockerEnabled(enabled: Boolean) {
        context.spamBlockerDataStore.edit { it[Keys.SPAM_BLOCKER_ENABLED] = enabled }
    }

    suspend fun setDoNotDisturbEnabled(enabled: Boolean) {
        context.spamBlockerDataStore.edit { it[Keys.DO_NOT_DISTURB_ENABLED] = enabled }
    }

    suspend fun setBlockBuiltInSpamSeries(enabled: Boolean) {
        context.spamBlockerDataStore.edit { it[Keys.BLOCK_BUILTIN_SPAM_SERIES] = enabled }
    }

    suspend fun setBlockHiddenPrivateCalls(enabled: Boolean) {
        context.spamBlockerDataStore.edit { it[Keys.BLOCK_HIDDEN_PRIVATE_CALLS] = enabled }
    }

    suspend fun setBlockSpoofedStirShakenCalls(enabled: Boolean) {
        context.spamBlockerDataStore.edit { it[Keys.BLOCK_SPOOFED_STIR_SHAKEN] = enabled }
    }

    suspend fun setBlockCarrierReportedSpam(enabled: Boolean) {
        context.spamBlockerDataStore.edit { it[Keys.BLOCK_CARRIER_REPORTED_SPAM] = enabled }
    }

    suspend fun setCarrierSpamAction(action: CarrierSpamAction) {
        context.spamBlockerDataStore.edit { it[Keys.CARRIER_SPAM_ACTION] = action.name }
    }

    suspend fun setWhitelistTrustMode(mode: WhitelistTrustMode) {
        context.spamBlockerDataStore.edit { it[Keys.WHITELIST_TRUST_MODE] = mode.name }
    }

    suspend fun setSilenceOnlyMode(enabled: Boolean) {
        context.spamBlockerDataStore.edit { it[Keys.SILENCE_ONLY_MODE] = enabled }
    }

    suspend fun setRingtoneEnabled(enabled: Boolean) {
        context.spamBlockerDataStore.edit { it[Keys.RINGTONE_ENABLED] = enabled }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        context.spamBlockerDataStore.edit { it[Keys.VIBRATION_ENABLED] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.spamBlockerDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setCallRecordingEnabled(enabled: Boolean) {
        context.spamBlockerDataStore.edit { prefs ->
            prefs[Keys.CALL_RECORDING_ENABLED] = enabled
            if (!enabled) {
                prefs[Keys.AUTO_RECORD_CALLS] = false
            }
        }
    }

    suspend fun setAutoRecordCalls(enabled: Boolean) {
        context.spamBlockerDataStore.edit { prefs ->
            prefs[Keys.AUTO_RECORD_CALLS] = enabled
            if (enabled) {
                prefs[Keys.CALL_RECORDING_ENABLED] = true
            }
        }
    }

    suspend fun setBatteryOptimizationPromptDismissed(dismissed: Boolean) {
        context.spamBlockerDataStore.edit { it[Keys.BATTERY_OPT_PROMPT_DISMISSED] = dismissed }
    }

    suspend fun setVolumeButtonSilenceEnabled(enabled: Boolean) {
        context.spamBlockerDataStore.edit { it[Keys.VOLUME_BUTTON_SILENCE_ENABLED] = enabled }
    }

    suspend fun setPowerButtonRejectEnabled(enabled: Boolean) {
        context.spamBlockerDataStore.edit { it[Keys.POWER_BUTTON_REJECT_ENABLED] = enabled }
    }

    suspend fun togglePinnedFavourite(normalizedNumber: String) {
        val cleaned = normalizedNumber.trim()
        if (cleaned.isEmpty()) return
        context.spamBlockerDataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_FAVOURITE_NUMBERS].orEmpty().toMutableSet()
            if (!current.remove(cleaned)) {
                current.add(cleaned)
            }
            prefs[Keys.PINNED_FAVOURITE_NUMBERS] = current
        }
    }

    /**
     * Atomically restores all CallGuard call & shield settings parsed from a local JSON backup.
     */
    suspend fun restoreSettings(restored: SpamBlockerSettings) {
        context.spamBlockerDataStore.edit { prefs ->
            prefs[Keys.SPAM_BLOCKER_ENABLED] = restored.isSpamBlockerEnabled
            prefs[Keys.DO_NOT_DISTURB_ENABLED] = restored.doNotDisturbEnabled
            prefs[Keys.BLOCK_BUILTIN_SPAM_SERIES] = restored.blockBuiltInSpamSeries
            prefs[Keys.BLOCK_HIDDEN_PRIVATE_CALLS] = restored.blockHiddenPrivateCalls
            prefs[Keys.BLOCK_SPOOFED_STIR_SHAKEN] = restored.blockSpoofedStirShakenCalls
            prefs[Keys.BLOCK_CARRIER_REPORTED_SPAM] = restored.blockCarrierReportedSpam
            prefs[Keys.CARRIER_SPAM_ACTION] = restored.carrierSpamAction.name
            prefs[Keys.WHITELIST_TRUST_MODE] = restored.whitelistTrustMode.name
            prefs[Keys.SILENCE_ONLY_MODE] = restored.silenceOnlyMode
            prefs[Keys.RINGTONE_ENABLED] = restored.ringtoneEnabled
            prefs[Keys.VIBRATION_ENABLED] = restored.vibrationEnabled
            prefs[Keys.NOTIFICATIONS_ENABLED] = restored.notificationsEnabled
            prefs[Keys.CALL_RECORDING_ENABLED] = restored.callRecordingEnabled
            prefs[Keys.AUTO_RECORD_CALLS] = restored.autoRecordCalls && restored.callRecordingEnabled
            prefs[Keys.BATTERY_OPT_PROMPT_DISMISSED] = restored.batteryOptimizationPromptDismissed
            prefs[Keys.VOLUME_BUTTON_SILENCE_ENABLED] = restored.volumeButtonSilenceEnabled
            prefs[Keys.POWER_BUTTON_REJECT_ENABLED] = restored.powerButtonRejectEnabled
        }
    }
}
