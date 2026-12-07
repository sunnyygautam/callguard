package com.callguard.app.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.Call
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/**
 * Resolved SIM slot metadata for an incoming, active, or historical call.
 *
 * @property slotNumber 1-based physical/eSIM slot number (`1` for SIM 1, `2` for SIM 2).
 * @property carrierName Optional user-configured or carrier display name (e.g., "Airtel", "Jio").
 */
data class SimSlotInfo(
    val slotNumber: Int,
    val carrierName: String? = null
) {
    val shortLabel: String
        get() = "SIM $slotNumber"

    val fullLabel: String
        get() {
            val cleanCarrier = carrierName?.trim().orEmpty()
            return if (cleanCarrier.isNotEmpty() &&
                !cleanCarrier.equals(shortLabel, ignoreCase = true) &&
                !cleanCarrier.equals("SIM$slotNumber", ignoreCase = true)
            ) {
                "$shortLabel • $cleanCarrier"
            } else {
                shortLabel
            }
        }
}

/**
 * Lightweight, JVM-testable representation of an Android [android.telephony.SubscriptionInfo].
 */
data class SimSubscriptionRecord(
    val slotIndex: Int,
    val subscriptionId: Int,
    val iccId: String?,
    val displayName: String?
)

/**
 * Cached snapshot of active SIM subscriptions and Telecom phone accounts,
 * loaded once per call-log batch to avoid repeated IPC calls per row.
 */
data class SimSlotSnapshot(
    val subscriptions: List<SimSubscriptionRecord> = emptyList(),
    val orderedAccountIds: List<String> = emptyList(),
    val accountLabelsById: Map<String, String> = emptyMap()
)

/**
 * Resolves whether an incoming, active, or historical call belongs to **SIM 1** or **SIM 2**
 * across Android versions and OEM encodings (`subscriptionId`, `iccId`, `PhoneAccountHandle`,
 * and `TelecomManager` labels).
 */
object SimSlotResolver {

    private val EXPLICIT_SIM_SLOT_REGEX = Regex(
        pattern = """\b(?:sim|slot)\s*[-_#:]?\s*([1-9])\b""",
        option = RegexOption.IGNORE_CASE
    )

    /**
     * Loads active SIM subscription and Telecom phone account metadata safely.
     * Gracefully returns partial or empty data if `READ_PHONE_STATE` is not yet granted.
     */
    @SuppressLint("MissingPermission")
    fun loadSnapshot(context: Context): SimSlotSnapshot {
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        val subscriptions = if (hasPhoneState) {
            runCatching {
                val subManager = context.getSystemService(SubscriptionManager::class.java)
                subManager?.activeSubscriptionInfoList.orEmpty()
                    .filter { it.simSlotIndex >= 0 }
                    .sortedBy { it.simSlotIndex }
                    .map { info ->
                        SimSubscriptionRecord(
                            slotIndex = info.simSlotIndex,
                            subscriptionId = info.subscriptionId,
                            iccId = info.iccId?.takeIf { it.isNotBlank() },
                            displayName = info.displayName?.toString()?.takeIf { it.isNotBlank() }
                                ?: info.carrierName?.toString()?.takeIf { it.isNotBlank() }
                        )
                    }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val orderedIds = mutableListOf<String>()
        val labelsById = mutableMapOf<String, String>()
        if (hasPhoneState) {
            runCatching {
                val telecomManager = context.getSystemService(TelecomManager::class.java)
                val accounts = telecomManager?.callCapablePhoneAccounts.orEmpty()
                for (handle in accounts) {
                    val id = handle.id?.trim().orEmpty()
                    if (id.isEmpty()) continue
                    orderedIds.add(id)
                    val label = telecomManager?.getPhoneAccount(handle)
                        ?.label
                        ?.toString()
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                    if (label != null) {
                        labelsById[id] = label
                    }
                }
            }
        }

        return SimSlotSnapshot(
            subscriptions = subscriptions,
            orderedAccountIds = orderedIds,
            accountLabelsById = labelsById
        )
    }

    /**
     * Resolves SIM 1 / SIM 2 information for a live Telecom [Call.Details] instance.
     */
    @SuppressLint("MissingPermission")
    fun resolveForCall(context: Context, callDetails: Call.Details?): SimSlotInfo? {
        val handle: PhoneAccountHandle = callDetails?.accountHandle ?: return null
        val snapshot = loadSnapshot(context)

        // 1. On Android 11+ (API 30+), ask TelephonyManager directly for the subscriptionId of this PhoneAccountHandle.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_PHONE_STATE
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            val directSubId = runCatching {
                context.getSystemService(TelephonyManager::class.java)
                    ?.getSubscriptionId(handle)
            }.getOrNull()
            if (directSubId != null && directSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                val matched = snapshot.subscriptions.firstOrNull { it.subscriptionId == directSubId }
                if (matched != null) {
                    return SimSlotInfo(
                        slotNumber = matched.slotIndex + 1,
                        carrierName = matched.displayName
                    )
                }
            }
        }

        // 2. Fetch PhoneAccount label directly if available.
        val directLabel = runCatching {
            context.getSystemService(TelecomManager::class.java)
                ?.getPhoneAccount(handle)
                ?.label
                ?.toString()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        }.getOrNull()

        return resolveFromAccountId(
            accountId = handle.id,
            accountLabel = directLabel,
            snapshot = snapshot
        )
    }

    /**
     * Pure-Kotlin resolver matching a CallLog `PHONE_ACCOUNT_ID` or Telecom `PhoneAccountHandle.id`
     * against a pre-loaded [SimSlotSnapshot].
     */
    fun resolveFromAccountId(
        accountId: String?,
        accountLabel: String? = null,
        snapshot: SimSlotSnapshot
    ): SimSlotInfo? {
        val rawId = accountId?.trim().orEmpty()
        val label = accountLabel?.trim()?.takeIf { it.isNotEmpty() }
            ?: snapshot.accountLabelsById[rawId]

        if (rawId.isEmpty() && label.isNullOrEmpty()) return null

        val subs = snapshot.subscriptions

        // 1. Exact numeric subscriptionId match (standard Android 11+ AOSP/Pixel behavior)
        if (rawId.isNotEmpty()) {
            val numericId = rawId.toIntOrNull()
            if (numericId != null) {
                subs.firstOrNull { it.subscriptionId == numericId }?.let { sub ->
                    return SimSlotInfo(
                        slotNumber = sub.slotIndex + 1,
                        carrierName = sub.displayName ?: label
                    )
                }
            }

            // 2. ICCID match (common on Samsung, Xiaomi, OnePlus, Android 8–10, and dual-SIM OEMs)
            val cleanedAccountIcc = normalizeIccId(rawId)
            if (cleanedAccountIcc.length >= 10) {
                subs.firstOrNull { sub ->
                    val subIcc = normalizeIccId(sub.iccId.orEmpty())
                    subIcc.length >= 10 && (
                        subIcc == cleanedAccountIcc ||
                            subIcc.startsWith(cleanedAccountIcc) ||
                            cleanedAccountIcc.startsWith(subIcc)
                        )
                }?.let { sub ->
                    return SimSlotInfo(
                        slotNumber = sub.slotIndex + 1,
                        carrierName = sub.displayName ?: label
                    )
                }
            }
        }

        // 3. Unique carrier/displayName match against PhoneAccount label
        if (!label.isNullOrBlank() && subs.isNotEmpty()) {
            val labelMatches = subs.filter { sub ->
                !sub.displayName.isNullOrBlank() &&
                    sub.displayName.equals(label, ignoreCase = true)
            }
            if (labelMatches.size == 1) {
                val sub = labelMatches.first()
                return SimSlotInfo(
                    slotNumber = sub.slotIndex + 1,
                    carrierName = sub.displayName
                )
            }
        }

        // 4. Explicit "SIM 1" / "SIM 2" / "Slot 1" / "Slot 2" pattern in label or account ID
        extractExplicitSlotNumber(label)?.let { slotNum ->
            val sub = subs.firstOrNull { it.slotIndex + 1 == slotNum }
            return SimSlotInfo(
                slotNumber = slotNum,
                carrierName = sub?.displayName ?: label?.takeUnless { isGenericSimLabel(it) }
            )
        }
        extractExplicitSlotNumber(rawId)?.let { slotNum ->
            val sub = subs.firstOrNull { it.slotIndex + 1 == slotNum }
            return SimSlotInfo(
                slotNumber = slotNum,
                carrierName = sub?.displayName ?: label?.takeUnless { isGenericSimLabel(it) }
            )
        }

        // 5. Ordered Telecom callCapablePhoneAccounts index match
        if (rawId.isNotEmpty() && snapshot.orderedAccountIds.isNotEmpty()) {
            val accountIndex = snapshot.orderedAccountIds.indexOf(rawId)
            if (accountIndex >= 0) {
                val matchedSub = subs.getOrNull(accountIndex)
                val resolvedSlot = (matchedSub?.slotIndex ?: accountIndex) + 1
                return SimSlotInfo(
                    slotNumber = resolvedSlot,
                    carrierName = matchedSub?.displayName ?: label?.takeUnless { isGenericSimLabel(it) }
                )
            }
        }

        return null
    }

    private fun extractExplicitSlotNumber(text: String?): Int? {
        if (text.isNullOrBlank()) return null
        val match = EXPLICIT_SIM_SLOT_REGEX.find(text) ?: return null
        return match.groupValues.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..4 }
    }

    private fun isGenericSimLabel(text: String): Boolean {
        val normalized = text.trim()
        return EXPLICIT_SIM_SLOT_REGEX.matches(normalized)
    }

    private fun normalizeIccId(raw: String): String {
        return raw.trim()
            .uppercase()
            .filter { it.isLetterOrDigit() }
            .trimEnd('F')
    }
}
