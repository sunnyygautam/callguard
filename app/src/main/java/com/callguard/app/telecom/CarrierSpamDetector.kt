package com.callguard.app.telecom

import android.os.Bundle
import android.telecom.Call

/**
 * Result of inspecting an incoming call's carrier-supplied metadata (CNAP display name and
 * Telecom/IMS carrier extras) for carrier-reported spam or scam flags.
 */
data class CarrierSpamReport(
    val isCarrierSpam: Boolean,
    val reportedLabel: String = ""
) {
    companion object {
        val NONE = CarrierSpamReport(isCarrierSpam = false, reportedLabel = "")
    }
}

/**
 * Pure Kotlin detector identifying incoming calls flagged as spam, scam, fraud, telemarketing,
 * or nuisance by mobile carriers (via CNAP caller display name or Telecom carrier extras).
 */
object CarrierSpamDetector {

    /**
     * Matches real-world carrier CNAP spam/scam labels (T-Mobile, AT&T, Verizon, Airtel, Jio,
     * Vodafone, EE, Telstra, etc.) while using word boundaries to avoid false positives on
     * ordinary names.
     */
    private val CARRIER_SPAM_LABEL_REGEX = Regex(
        pattern = "\\b(" +
            "spam(\\s*(likely|risk|call|alert|suspected|detected|warning))?" +
            "|potential\\s+spam" +
            "|suspected\\s+(spam|scam|fraud|telemarketer)" +
            "|possible\\s+(spam|scam|fraud)" +
            "|likely\\s+(spam|scam|fraud)" +
            "|scam(\\s*(likely|risk|call|alert))?" +
            "|fraud(\\s*(risk|likely|alert|suspected))?" +
            "|potential\\s+fraud" +
            "|telemarketer" +
            "|robocall(er)?" +
            "|nuisance(\\s*(likely|call|risk))?" +
            "|political\\s+call" +
            ")\\b",
        option = RegexOption.IGNORE_CASE
    )

    private val CARRIER_EXTRA_KEY_REGEX = Regex(
        pattern = "(spam|scam|fraud|nuisance|verstat|caller_id_category)",
        option = RegexOption.IGNORE_CASE
    )

    /**
     * Evaluates carrier-supplied caller display name and optional Telecom extra signals.
     * Saved contacts ([isCallerInContacts] == true) are never flagged as carrier spam to avoid
     * false positives.
     */
    fun detectFromSignals(
        callerDisplayName: String?,
        carrierExtraSignals: List<String> = emptyList(),
        isCallerInContacts: Boolean = false
    ): CarrierSpamReport {
        if (isCallerInContacts) return CarrierSpamReport.NONE

        val trimmedName = callerDisplayName?.trim().orEmpty()
        if (trimmedName.isNotEmpty() && CARRIER_SPAM_LABEL_REGEX.containsMatchIn(trimmedName)) {
            return CarrierSpamReport(
                isCarrierSpam = true,
                reportedLabel = trimmedName
            )
        }

        for (signal in carrierExtraSignals) {
            val cleaned = signal.trim()
            if (cleaned.isNotEmpty() &&
                (cleaned.equals("true", ignoreCase = true) ||
                    CARRIER_SPAM_LABEL_REGEX.containsMatchIn(cleaned))
            ) {
                val label = if (cleaned.equals("true", ignoreCase = true)) {
                    "Carrier Reported Spam"
                } else {
                    cleaned
                }
                return CarrierSpamReport(
                    isCarrierSpam = true,
                    reportedLabel = label
                )
            }
        }

        return CarrierSpamReport.NONE
    }

    /**
     * Extracts carrier CNAP display name and any carrier spam extras from Android Telecom's
     * [Call.Details] and evaluates them safely.
     */
    fun extractFromCallDetails(
        callDetails: Call.Details?,
        isCallerInContacts: Boolean = false
    ): CarrierSpamReport {
        if (callDetails == null || isCallerInContacts) return CarrierSpamReport.NONE

        val cnapName = callDetails.callerDisplayName?.trim()
        val extraSignals = extractSpamSignalsFromBundle(callDetails.extras)
        return detectFromSignals(
            callerDisplayName = cnapName,
            carrierExtraSignals = extraSignals,
            isCallerInContacts = false
        )
    }

    @Suppress("DEPRECATION")
    private fun extractSpamSignalsFromBundle(extras: Bundle?): List<String> {
        if (extras == null || extras.isEmpty) return emptyList()
        val collected = mutableListOf<String>()
        try {
            for (key in extras.keySet()) {
                if (!CARRIER_EXTRA_KEY_REGEX.containsMatchIn(key)) continue
                val value = extras.get(key) ?: continue
                when (value) {
                    is Boolean -> if (value) collected.add("Carrier Reported Spam")
                    is String -> if (value.isNotBlank()) collected.add(value)
                    is Int -> if (value > 0 && key.contains("spam", ignoreCase = true)) {
                        collected.add("Carrier Reported Spam")
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore malformed or unparcelable OEM carrier extras
        }
        return collected
    }
}
