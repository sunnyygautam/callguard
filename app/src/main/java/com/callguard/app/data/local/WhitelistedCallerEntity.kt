package com.callguard.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Identity verification categories supported by the transactional caller whitelist.
 */
object WhitelistEntryType {
    /**
     * Trusted transactional caller matched via a verified phone number or saved contact identity
     * (e.g., bank fraud desk, hospital, or delivery hotline saved in Contacts after a CLI change).
     */
    const val VERIFIED_CONTACT = "VERIFIED_CONTACT"

    /**
     * Trusted transactional caller matched by network-attested business identity when the carrier
     * provides STIR/SHAKEN attestation (`VERIFICATION_STATUS_PASSED`) along with a matching business
     * display name — allowing legitimate calls to ring even after a CLI or campaign number rotation.
     */
    const val ATTESTED_BUSINESS = "ATTESTED_BUSINESS"
}

/**
 * Room entity representing a user-whitelisted legitimate transactional caller.
 */
@Entity(
    tableName = "whitelisted_callers",
    indices = [Index(value = ["normalized_key"], unique = true)]
)
data class WhitelistedCallerEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,

    @ColumnInfo(name = "entry_type", defaultValue = "'VERIFIED_CONTACT'")
    val entryType: String = WhitelistEntryType.VERIFIED_CONTACT,

    @ColumnInfo(name = "display_name")
    val displayName: String,

    /**
     * For [WhitelistEntryType.VERIFIED_CONTACT], stores the formatted phone number (optional when
     * matching strictly by saved contact display name). For [WhitelistEntryType.ATTESTED_BUSINESS],
     * stores the carrier-attested business identity label (e.g., "HDFC Bank", "City Hospital").
     */
    @ColumnInfo(name = "match_value")
    val matchValue: String,

    /**
     * Canonical unique deduplication key (e.g., `contact:+911408881234` or `business:hdfc bank`).
     */
    @ColumnInfo(name = "normalized_key")
    val normalizedKey: String,

    @ColumnInfo(name = "notes", defaultValue = "''")
    val notes: String = "",

    @ColumnInfo(name = "is_active")
    val isActive: Boolean = true,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
) {
    val isVerifiedContact: Boolean
        get() = entryType != WhitelistEntryType.ATTESTED_BUSINESS

    val isAttestedBusiness: Boolean
        get() = entryType == WhitelistEntryType.ATTESTED_BUSINESS
}
