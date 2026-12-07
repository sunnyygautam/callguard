package com.callguard.app.telecom

import android.os.Build
import android.os.Bundle
import android.telecom.Call
import android.telecom.Connection
import android.telecom.TelecomManager
import com.callguard.app.data.local.WhitelistedCallerEntity
import com.callguard.app.data.repository.WhitelistTrustMode
import java.util.Locale

/**
 * Network-provided business identity extracted from Android Telecom's [Call.Details].
 *
 * [isNetworkAttested] is strictly `true` only when the carrier passed STIR/SHAKEN caller
 * verification (`Connection.VERIFICATION_STATUS_PASSED`, Android 11+) AND provided a valid,
 * non-spam business display name.
 */
data class AttestedBusinessIdentity(
    val businessName: String? = null,
    val isNetworkAttested: Boolean = false
) {
    companion object {
        val NONE = AttestedBusinessIdentity()
    }
}

/**
 * Pure, deterministic matcher for user-whitelisted legitimate transactional callers.
 *
 * Supports two trust policies configured via [WhitelistTrustMode]:
 * 1. [WhitelistTrustMode.VERIFIED_CONTACT_ONLY]: Allows only callers matching an active
 *    `VERIFIED_CONTACT` whitelist entry (by exact whitelisted phone number or by saved contact
 *    display name after the user saves a rotated CLI under that contact).
 * 2. [WhitelistTrustMode.VERIFIED_CONTACT_AND_ATTESTED_BUSINESS]: Also allows callers matching
 *    an active `ATTESTED_BUSINESS` whitelist entry when the mobile network cryptographically
 *    attests the caller (`STIR/SHAKEN` passed) and provides a matching business identity name.
 *
 * Security invariants:
 * - Hidden/private callers or calls that fail STIR/SHAKEN verification NEVER match the whitelist.
 * - Unverified CNAP display names (`isBusinessIdentityNetworkAttested == false`) NEVER match
 *   `ATTESTED_BUSINESS` entries.
 */
object WhitelistMatcher {

    private val NON_ALPHANUMERIC_REGEX = Regex("[^\\p{L}\\p{N}]+")
    private val BUSINESS_EXTRA_KEYS = listOf(
        "android.telecom.extra.VERIFIED_BUSINESS_NAME",
        "android.telecom.extra.BUSINESS_NAME",
        "com.google.android.dialer.VERIFIED_BUSINESS_NAME",
        "com.google.android.dialer.BUSINESS_NAME",
        "verified_business_name",
        "business_name",
        "cnap_name"
    )

    /**
     * Normalizes a business or contact identity string to lowercase single-spaced alphanumeric
     * tokens for case- and punctuation-insensitive matching.
     */
    fun normalizeBusinessName(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return NON_ALPHANUMERIC_REGEX
            .replace(raw.trim().lowercase(Locale.ROOT), " ")
            .trim()
    }

    /**
     * Returns `true` when [attestedName] matches [whitelistedBusiness] by exact normalized identity
     * or by contiguous whole-word token containment (e.g., `"HDFC Bank"` matches `"HDFC Bank Ltd"`
     * and `"HDFC Bank Alerts"`, but does NOT match `"FakeHDFC Bank"`).
     */
    fun businessNamesMatch(
        attestedName: String?,
        whitelistedBusiness: String?
    ): Boolean {
        val normAttested = normalizeBusinessName(attestedName)
        val normRule = normalizeBusinessName(whitelistedBusiness)
        if (normAttested.length < 2 || normRule.length < 2) return false
        if (normAttested == normRule) return true

        val attestedTokens = normAttested.split(' ').filter { it.isNotEmpty() }
        val ruleTokens = normRule.split(' ').filter { it.isNotEmpty() }
        if (attestedTokens.isEmpty() || ruleTokens.isEmpty() || ruleTokens.size > attestedTokens.size) {
            return false
        }

        val maxStart = attestedTokens.size - ruleTokens.size
        for (start in 0..maxStart) {
            var allMatch = true
            for (offset in ruleTokens.indices) {
                if (attestedTokens[start + offset] != ruleTokens[offset]) {
                    allMatch = false
                    break
                }
            }
            if (allMatch) return true
        }
        return false
    }

    /**
     * Extracts network-attested business identity signals from Android Telecom's [Call.Details].
     * Spam warning CNAP strings (e.g. `"Spam Likely"`) and numeric-only strings are ignored.
     */
    fun extractAttestedBusinessIdentity(callDetails: Call.Details?): AttestedBusinessIdentity {
        if (callDetails == null) return AttestedBusinessIdentity.NONE

        val isStirShakenPassed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            callDetails.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_PASSED

        val extraBusinessName = extractBusinessNameFromBundle(callDetails.extras)
        val cnapDisplayName = if (
            callDetails.callerDisplayNamePresentation == TelecomManager.PRESENTATION_ALLOWED
        ) {
            callDetails.callerDisplayName?.trim()
        } else {
            null
        }

        val candidate = listOfNotNull(extraBusinessName, cnapDisplayName)
            .firstOrNull { isValidBusinessIdentityLabel(it) }

        return AttestedBusinessIdentity(
            businessName = candidate,
            isNetworkAttested = isStirShakenPassed && !candidate.isNullOrBlank()
        )
    }

    /**
     * Evaluates an incoming call against the user's active transactional whitelist entries
     * under the configured [trustMode].
     *
     * @return The first matching active [WhitelistedCallerEntity], or `null` if no entry applies.
     */
    fun findMatchingWhitelistEntry(
        rawIncomingNumber: String?,
        isHiddenOrPrivateCaller: Boolean,
        isStirShakenVerificationFailed: Boolean,
        activeWhitelistEntries: List<WhitelistedCallerEntity>,
        trustMode: WhitelistTrustMode,
        isCallerInContacts: Boolean,
        matchedContactName: String? = null,
        attestedBusinessName: String? = null,
        isBusinessIdentityNetworkAttested: Boolean = false
    ): WhitelistedCallerEntity? {
        if (activeWhitelistEntries.isEmpty()) return null

        // Security guardrail: never allow hidden/private or STIR/SHAKEN-failed spoofed calls
        // to bypass protection through the transactional whitelist.
        if (isHiddenOrPrivateCaller || isStirShakenVerificationFailed) {
            return null
        }

        // 1. Evaluate Verified Contact whitelist entries (active in BOTH trust modes).
        val verifiedContactMatch = activeWhitelistEntries.firstOrNull { entry ->
            if (!entry.isActive || !entry.isVerifiedContact) return@firstOrNull false

            // 1a. Direct match against whitelisted phone number
            val entryDigits = PhoneNumberMatcher.normalize(entry.matchValue).removePrefix("+")
            val numberMatched = entryDigits.length >= 3 &&
                PhoneNumberMatcher.isExactNumberMatch(rawIncomingNumber, entry.matchValue)
            if (numberMatched) return@firstOrNull true

            // 1b. Verified saved-contact name match (covers CLI changes after the user adds
            //     the new number to their existing saved contact on-device)
            if (isCallerInContacts && !matchedContactName.isNullOrBlank()) {
                val normalizedSavedName = normalizeBusinessName(matchedContactName)
                val normalizedEntryName = normalizeBusinessName(entry.displayName)
                if (normalizedSavedName.length >= 2 && normalizedEntryName.length >= 2 &&
                    normalizedSavedName == normalizedEntryName
                ) {
                    return@firstOrNull true
                }
            }
            false
        }
        if (verifiedContactMatch != null) return verifiedContactMatch

        // 2. Evaluate Network-Attested Business Identity entries ONLY when explicitly enabled
        //    and the carrier cryptographically attested the caller identity.
        if (trustMode != WhitelistTrustMode.VERIFIED_CONTACT_AND_ATTESTED_BUSINESS) {
            return null
        }
        if (!isBusinessIdentityNetworkAttested || attestedBusinessName.isNullOrBlank()) {
            return null
        }
        if (!isValidBusinessIdentityLabel(attestedBusinessName)) {
            return null
        }

        return activeWhitelistEntries.firstOrNull { entry ->
            entry.isActive &&
                entry.isAttestedBusiness &&
                businessNamesMatch(
                    attestedName = attestedBusinessName,
                    whitelistedBusiness = entry.matchValue
                )
        }
    }

    internal fun isValidBusinessIdentityLabel(candidate: String?): Boolean {
        val trimmed = candidate?.trim().orEmpty()
        if (trimmed.length < 2) return false
        val letterCount = trimmed.count { it.isLetter() }
        if (letterCount < 2) return false
        // Never treat carrier spam warnings ("Spam Likely", "Scam Risk") as business identities.
        val spamCheck = CarrierSpamDetector.detectFromSignals(
            callerDisplayName = trimmed,
            isCallerInContacts = false
        )
        return !spamCheck.isCarrierSpam
    }

    @Suppress("DEPRECATION")
    private fun extractBusinessNameFromBundle(extras: Bundle?): String? {
        if (extras == null || extras.isEmpty) return null
        return try {
            for (key in BUSINESS_EXTRA_KEYS) {
                val value = extras.getString(key)?.trim()
                if (!value.isNullOrBlank() && isValidBusinessIdentityLabel(value)) {
                    return value
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }
}
