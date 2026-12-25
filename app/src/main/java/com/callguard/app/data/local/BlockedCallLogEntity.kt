package com.callguard.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Screening treatment applied to an intercepted incoming call.
 */
object CallScreeningActionType {
    const val BLOCKED = "BLOCKED"
    const val SILENCED = "SILENCED"

    fun fromSilenceOnly(silenceOnly: Boolean): String = if (silenceOnly) SILENCED else BLOCKED
}

/**
 * Room entity logging each incoming call that was automatically intercepted (blocked or silenced)
 * by [com.callguard.app.telecom.PrefixCallScreeningService] or
 * [com.callguard.app.telecom.CallGuardInCallService].
 *
 * Stores a snapshot of the matched rule, treatment action, carrier-reported spam label, and ML
 * score so historical records remain intact even if the user later edits or deletes rules.
 */
@Entity(
    tableName = "blocked_call_logs",
    indices = [Index(value = ["blocked_at"])]
)
data class BlockedCallLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,

    /** Incoming caller number as delivered by Android Telecom (e.g., "+911408829911"). */
    @ColumnInfo(name = "phone_number")
    val phoneNumber: String,

    /** Normalized caller number stripped of formatting separators. */
    @ColumnInfo(name = "normalized_number")
    val normalizedNumber: String,

    /** The prefix rule or category that triggered screening (e.g., "+91140", "Carrier Spam"). */
    @ColumnInfo(name = "matched_prefix")
    val matchedPrefix: String,

    /** Snapshot of the rule's label/reason at the time the call was treated. */
    @ColumnInfo(name = "matched_label")
    val matchedLabel: String = "",

    /** Epoch timestamp (ms) when the call was intercepted. */
    @ColumnInfo(name = "blocked_at")
    val blockedAt: Long = System.currentTimeMillis(),

    /** On-device ML spam probability score (0..100), or -1 for legacy records prior to v3. */
    @ColumnInfo(name = "spam_probability", defaultValue = "-1")
    val spamProbability: Int = -1,

    /** Concise primary ML analysis factor explaining the spam probability score. */
    @ColumnInfo(name = "ml_reason", defaultValue = "''")
    val mlReason: String = "",

    /** Treatment applied to the call: [CallScreeningActionType.BLOCKED] or [CallScreeningActionType.SILENCED]. */
    @ColumnInfo(name = "action_taken", defaultValue = "'BLOCKED'")
    val actionTaken: String = CallScreeningActionType.BLOCKED,

    /** Exact carrier-supplied spam/scam label when flagged by the mobile carrier (e.g. "Spam Likely"). */
    @ColumnInfo(name = "carrier_spam_label", defaultValue = "''")
    val carrierSpamLabel: String = ""
) {
    /** True when the call was silenced rather than actively rejected/hung up. */
    val isSilenced: Boolean
        get() = actionTaken.equals(CallScreeningActionType.SILENCED, ignoreCase = true) ||
            matchedLabel.contains("(Silenced)", ignoreCase = true)

    /** True when the call was actively rejected/blocked. */
    val isBlocked: Boolean
        get() = !isSilenced

    /** True when this record originated from a carrier-reported spam or verification warning. */
    val isCarrierReportedSpam: Boolean
        get() = matchedPrefix.equals(CARRIER_SPAM_PREFIX_KEY, ignoreCase = true) ||
            matchedPrefix.equals(STIR_SHAKEN_PREFIX_KEY, ignoreCase = true) ||
            carrierSpamLabel.isNotBlank()

    /**
     * Clean human-readable carrier spam label (e.g. "Spam Likely", "Scam Likely"), falling back
     * gracefully for legacy records stored before [carrierSpamLabel] existed.
     */
    val effectiveCarrierLabel: String
        get() {
            val explicit = carrierSpamLabel.trim()
            if (explicit.isNotEmpty()) return explicit
            val cleanedFromReason = matchedLabel
                .replace("Carrier reported:", "", ignoreCase = true)
                .replace("(Silenced)", "", ignoreCase = true)
                .trim()
            val isStirShaken = matchedPrefix.equals(STIR_SHAKEN_PREFIX_KEY, ignoreCase = true)
            if (cleanedFromReason.isNotEmpty()) {
                return if (isStirShaken && !cleanedFromReason.contains("STIR/SHAKEN", ignoreCase = true)) {
                    "$cleanedFromReason (STIR/SHAKEN)"
                } else {
                    cleanedFromReason
                }
            }
            return if (isStirShaken) {
                "Suspected Spoofed Caller (STIR/SHAKEN)"
            } else {
                "Carrier Reported Spam"
            }
        }

    companion object {
        const val CARRIER_SPAM_PREFIX_KEY = "Carrier Spam"
        const val STIR_SHAKEN_PREFIX_KEY = "STIR/SHAKEN"
    }
}
