package com.callguard.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Matching strategy for entries in the Room Blocked List table.
 */
object BlockedMatchType {
    const val PREFIX = "PREFIX"
    const val EXACT_NUMBER = "EXACT_NUMBER"
}

/**
 * Room entity representing a single user-defined blocked phone number or number series/prefix rule.
 *
 * A unique index on [normalizedPrefix] prevents duplicate entries such as
 * "+91 140" and "+91140" from being inserted twice.
 */
@Entity(
    tableName = "blocked_prefixes",
    indices = [Index(value = ["normalized_prefix"], unique = true)]
)
data class BlockedPrefixEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,

    /** Display-friendly phone number or prefix entered by the user (e.g., "+14155550192" or "+91140"). */
    @ColumnInfo(name = "prefix_string")
    val prefixString: String,

    /** Normalized form stripped of spaces/dashes/parentheses for fast telecom matching. */
    @ColumnInfo(name = "normalized_prefix")
    val normalizedPrefix: String,

    /** Optional label or reason for blocking (e.g., "Telemarketer", "Spam Caller"). */
    @ColumnInfo(name = "label")
    val label: String = "",

    /** Whether this rule is currently enabled for incoming call screening. */
    @ColumnInfo(name = "is_active")
    val isActive: Boolean = true,

    /** Epoch timestamp (ms) when this rule was created. */
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    /** Whether this entry matches an exact phone number ([BlockedMatchType.EXACT_NUMBER]) or prefix ([BlockedMatchType.PREFIX]). */
    @ColumnInfo(name = "match_type", defaultValue = "'PREFIX'")
    val matchType: String = BlockedMatchType.PREFIX
) {
    val isExactNumber: Boolean
        get() = matchType == BlockedMatchType.EXACT_NUMBER
}
