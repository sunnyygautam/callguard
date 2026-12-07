package com.callguard.app.data.repository

import com.callguard.app.data.local.WhitelistEntryType
import com.callguard.app.data.local.WhitelistedCallerDao
import com.callguard.app.data.local.WhitelistedCallerEntity
import com.callguard.app.telecom.PhoneNumberMatcher
import com.callguard.app.telecom.WhitelistMatcher
import kotlinx.coroutines.flow.Flow

/**
 * Result returned when attempting to add a new whitelisted transactional caller.
 */
sealed interface AddWhitelistResult {
    data class Added(val entity: WhitelistedCallerEntity) : AddWhitelistResult
    data class Duplicate(val existing: WhitelistedCallerEntity) : AddWhitelistResult
    data class Invalid(val reason: String) : AddWhitelistResult
}

/**
 * Single source of truth for managing user-whitelisted transactional callers
 * (both verified contacts and carrier-attested business identities).
 */
class WhitelistRepository(
    private val dao: WhitelistedCallerDao
) {
    fun observeAll(): Flow<List<WhitelistedCallerEntity>> = dao.observeAll()

    suspend fun getActiveEntries(): List<WhitelistedCallerEntity> = dao.getActiveEntries()

    suspend fun addVerifiedContact(
        displayName: String,
        phoneNumber: String,
        notes: String = ""
    ): AddWhitelistResult {
        val cleanedName = displayName.trim()
        val cleanedNumber = phoneNumber.trim()
        val normalizedPhone = PhoneNumberMatcher.normalize(cleanedNumber)
        val phoneDigits = normalizedPhone.removePrefix("+")

        if (phoneDigits.length < 3 && cleanedName.length < 2) {
            return AddWhitelistResult.Invalid(
                "Enter a valid phone number or saved contact name."
            )
        }
        if (cleanedNumber.isNotEmpty() && phoneDigits.length < 3) {
            return AddWhitelistResult.Invalid(
                "Phone number must include at least 3 digits."
            )
        }

        val resolvedDisplayName = cleanedName.ifBlank { cleanedNumber }
        val resolvedMatchValue = cleanedNumber.ifBlank { resolvedDisplayName }
        val normalizedKey = if (phoneDigits.length >= 3) {
            "contact:$normalizedPhone"
        } else {
            "contact_name:${WhitelistMatcher.normalizeBusinessName(resolvedDisplayName)}"
        }

        val existing = dao.findByNormalizedKey(normalizedKey)
        if (existing != null) {
            return AddWhitelistResult.Duplicate(existing)
        }

        val entity = WhitelistedCallerEntity(
            entryType = WhitelistEntryType.VERIFIED_CONTACT,
            displayName = resolvedDisplayName,
            matchValue = resolvedMatchValue,
            normalizedKey = normalizedKey,
            notes = notes.trim(),
            isActive = true
        )
        val insertedId = dao.insert(entity)
        return if (insertedId == -1L) {
            val fallback = dao.findByNormalizedKey(normalizedKey) ?: entity
            AddWhitelistResult.Duplicate(fallback)
        } else {
            AddWhitelistResult.Added(entity.copy(id = insertedId))
        }
    }

    suspend fun addAttestedBusiness(
        businessName: String,
        notes: String = ""
    ): AddWhitelistResult {
        val cleanedName = businessName.trim()
        val normalizedBusiness = WhitelistMatcher.normalizeBusinessName(cleanedName)
        if (normalizedBusiness.length < 2) {
            return AddWhitelistResult.Invalid(
                "Enter a business identity name with at least 2 characters."
            )
        }

        val normalizedKey = "business:$normalizedBusiness"
        val existing = dao.findByNormalizedKey(normalizedKey)
        if (existing != null) {
            return AddWhitelistResult.Duplicate(existing)
        }

        val entity = WhitelistedCallerEntity(
            entryType = WhitelistEntryType.ATTESTED_BUSINESS,
            displayName = cleanedName,
            matchValue = cleanedName,
            normalizedKey = normalizedKey,
            notes = notes.trim(),
            isActive = true
        )
        val insertedId = dao.insert(entity)
        return if (insertedId == -1L) {
            val fallback = dao.findByNormalizedKey(normalizedKey) ?: entity
            AddWhitelistResult.Duplicate(fallback)
        } else {
            AddWhitelistResult.Added(entity.copy(id = insertedId))
        }
    }

    suspend fun setActive(entity: WhitelistedCallerEntity, isActive: Boolean) {
        dao.update(entity.copy(isActive = isActive))
    }

    suspend fun delete(entity: WhitelistedCallerEntity) {
        dao.delete(entity)
    }

    suspend fun reinsert(entity: WhitelistedCallerEntity) {
        dao.insert(entity.copy(id = 0L))
    }
}
