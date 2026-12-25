package com.callguard.app.telecom

import android.os.Bundle
import android.telecom.Call
import android.util.Log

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
 * or nuisance by mobile carriers (via CNAP caller display name or explicit Telecom carrier extras).
 *
 * Intentionally strict about Telecom/IMS extras to avoid false positives from benign carrier
 * capability/status flags such as `verstat_supported=true`, `ims_verstat_passed=true`,
 * `spam_check_enabled=true`, `not_spam=true`, or integer status codes like `spam_status=1`.
 */
object CarrierSpamDetector {

    private const val TAG = "CarrierSpamDetector"

    /**
     * Matches real-world carrier CNAP spam/scam labels (T-Mobile, AT&T, Verizon, Airtel, Jio,
     * Vodafone, EE, Telstra, etc.) while using word boundaries to avoid false positives on
     * ordinary names.
     */
    private val CARRIER_SPAM_LABEL_REGEX = Regex(
        pattern = "\\b(" +
            "spam(\\s*(likely|risk|call|alert|suspected|detected|warning|caller|number))?" +
            "|potential\\s+(spam|scam|fraud|risk)" +
            "|suspected\\s+(spam|scam|fraud|telemarketer|robocall|caller)?" +
            "|possible\\s+(spam|scam|fraud)" +
            "|likely\\s+(spam|scam|fraud)" +
            "|scam(\\s*(likely|risk|call|alert|suspected|warning))?" +
            "|fraud(\\s*(risk|likely|alert|suspected|warning))?" +
            "|telemarket(er|ing)" +
            "|robocall(er)?" +
            "|nuisance(\\s*(likely|call|risk))?" +
            "|political\\s+call" +
            "|junk\\s*(call|spam)?" +
            "|harassment(\\s*call)?" +
            "|unwanted(\\s*call)?" +
            "|promotional\\s*call" +
            "|marketing\\s*call" +
            ")\\b",
        option = RegexOption.IGNORE_CASE
    )

    /**
     * Explicitly rejects negative/benign carrier labels such as "Not Spam", "Non-Spam",
     * "No Spam", or "Verified Caller" that contain the word "spam" in a negated form.
     */
    private val NEGATIVE_SPAM_LABEL_REGEX = Regex(
        pattern = "\\b(" +
            "not\\s+(a\\s+)?(spam|scam|fraud|nuisance|telemarketer)" +
            "|non[\\s-]*(spam|scam|fraud|nuisance)" +
            "|no\\s+(spam|scam|fraud|nuisance)" +
            "|verified\\s+(caller|business|number)" +
            ")\\b",
        option = RegexOption.IGNORE_CASE
    )

    /**
     * Keys representing benign feature toggles, capability bits, check-completion flags,
     * or STIR/SHAKEN verification metadata (which Android 11+ already exposes directly via
     * [Call.Details.getCallerNumberVerificationStatus]). Never treat these as spam alerts.
     */
    private val BENIGN_OR_META_EXTRA_KEY_REGEX = Regex(
        pattern = "(not_?spam|non_?spam|enabled|supported|capable|available|checked|check|" +
            "passed|verified|valid|filter|protection|verstat|setting|config|feature|mode|" +
            "opt_?in|consent|license|version)",
        option = RegexOption.IGNORE_CASE
    )

    /**
     * Strictly matches explicit positive boolean spam flag keys (exact key or final dot-separated
     * segment) emitted by carrier/IMS Telecom stacks.
     */
    private val EXPLICIT_POSITIVE_SPAM_BOOL_KEY_REGEX = Regex(
        pattern = "^(.*\\.)?(" +
            "is_spam|is_scam|is_fraud|is_nuisance|" +
            "is_spam_call|is_scam_call|is_fraud_call|" +
            "is_suspected_spam|is_potential_spam|" +
            "spam_detected|scam_detected|fraud_detected|" +
            "carrier_spam|extra_is_spam|spam_flag|scam_flag|fraud_flag" +
            ")$",
        option = RegexOption.IGNORE_CASE
    )

    /**
     * Matches extra keys that may carry a human-readable carrier spam label string
     * (e.g., `"Spam Likely"`, `"Fraud Risk"`).
     */
    private val CARRIER_STRING_EXTRA_KEY_REGEX = Regex(
        pattern = "(spam|scam|fraud|nuisance|caller_id_category|call_category|cnap|risk|spam_reason)",
        option = RegexOption.IGNORE_CASE
    )

    /**
     * Returns `true` when [text] is an explicit carrier spam/scam warning label and NOT a
     * negated/benign label such as `"Not Spam"`.
     */
    fun isExplicitSpamLabel(text: String?): Boolean {
        val cleaned = text?.trim().orEmpty()
        if (cleaned.isEmpty()) return false
        if (NEGATIVE_SPAM_LABEL_REGEX.containsMatchIn(cleaned)) return false
        return CARRIER_SPAM_LABEL_REGEX.containsMatchIn(cleaned)
    }

    /**
     * Evaluates carrier-supplied caller display name and pre-filtered positive carrier extra signals.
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
        if (isExplicitSpamLabel(trimmedName)) {
            return CarrierSpamReport(
                isCarrierSpam = true,
                reportedLabel = trimmedName
            )
        }

        for (signal in carrierExtraSignals) {
            val cleaned = signal.trim()
            if (isExplicitSpamLabel(cleaned)) {
                return CarrierSpamReport(
                    isCarrierSpam = true,
                    reportedLabel = cleaned
                )
            }
        }

        return CarrierSpamReport.NONE
    }

    /**
     * Pure JVM-testable evaluator that inspects a CNAP display name and a raw map of Telecom
     * extras using strict positive-signal rules.
     */
    fun detectFromExtrasMap(
        callerDisplayName: String?,
        extras: Map<String, Any?>,
        isCallerInContacts: Boolean = false
    ): CarrierSpamReport {
        if (isCallerInContacts) return CarrierSpamReport.NONE

        val trimmedName = callerDisplayName?.trim().orEmpty()
        if (isExplicitSpamLabel(trimmedName)) {
            return CarrierSpamReport(
                isCarrierSpam = true,
                reportedLabel = trimmedName
            )
        }

        for ((key, value) in extras) {
            if (value == null) continue
            if (BENIGN_OR_META_EXTRA_KEY_REGEX.containsMatchIn(key)) continue

            when (value) {
                is Boolean -> {
                    if (value && EXPLICIT_POSITIVE_SPAM_BOOL_KEY_REGEX.matches(key)) {
                        return CarrierSpamReport(
                            isCarrierSpam = true,
                            reportedLabel = "Carrier Reported Spam"
                        )
                    }
                }
                is String -> {
                    val trimmedVal = value.trim()
                    if (trimmedVal.isEmpty()) continue
                    if (CARRIER_STRING_EXTRA_KEY_REGEX.containsMatchIn(key) &&
                        isExplicitSpamLabel(trimmedVal)
                    ) {
                        return CarrierSpamReport(
                            isCarrierSpam = true,
                            reportedLabel = trimmedVal
                        )
                    }
                    if (trimmedVal.equals("true", ignoreCase = true) &&
                        EXPLICIT_POSITIVE_SPAM_BOOL_KEY_REGEX.matches(key)
                    ) {
                        return CarrierSpamReport(
                            isCarrierSpam = true,
                            reportedLabel = "Carrier Reported Spam"
                        )
                    }
                }
                // Deliberately ignore Int/Long extras: OEM IMS stacks assign vendor-specific
                // numeric codes (e.g., spam_status=1 meaning NOT_SPAM/CLEAN) that cause false
                // positives on legitimate calls.
            }
        }

        return CarrierSpamReport.NONE
    }

    /**
     * Extracts carrier CNAP display name and any explicit carrier spam extras from Android
     * Telecom's [Call.Details] and evaluates them safely.
     */
    fun extractFromCallDetails(
        callDetails: Call.Details?,
        isCallerInContacts: Boolean = false
    ): CarrierSpamReport {
        if (callDetails == null || isCallerInContacts) return CarrierSpamReport.NONE

        val cnapName = callDetails.callerDisplayName?.trim()
        val combinedExtras = LinkedHashMap<String, Any?>()
        combinedExtras.putAll(extractExtrasToMap(callDetails.extras))
        extractExtrasToMap(callDetails.intentExtras).forEach { (key, value) ->
            combinedExtras.putIfAbsent(key, value)
        }
        val report = detectFromExtrasMap(
            callerDisplayName = cnapName,
            extras = combinedExtras,
            isCallerInContacts = false
        )
        if (report.isCarrierSpam) {
            Log.i(TAG, "Carrier spam signal matched: label='${report.reportedLabel}'")
        }
        return report
    }

    @Suppress("DEPRECATION")
    private fun extractExtrasToMap(extras: Bundle?): Map<String, Any?> {
        if (extras == null || extras.isEmpty) return emptyMap()
        val map = LinkedHashMap<String, Any?>()
        try {
            for (key in extras.keySet()) {
                val value = extras.get(key)
                if (value is Boolean || value is String) {
                    map[key] = value
                }
            }
        } catch (_: Exception) {
            // Ignore malformed or unparcelable OEM carrier extras
        }
        return map
    }
}
