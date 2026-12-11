package com.callguard.app.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.callguard.app.telecom.PhoneNumberMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Represents a single contact phone entry loaded from Android's [ContactsContract].
 */
data class DeviceContactEntry(
    val id: Long,
    val displayName: String,
    val phoneNumber: String,
    val normalizedNumber: String,
    val isStarred: Boolean = false,
    val photoThumbnailUri: String? = null,
    val phoneTypeLabel: String = "Mobile"
)

/**
 * A single phone number entry belonging to a contact (with its type label such as Mobile/Work).
 */
data class ContactPhoneDetail(
    val number: String,
    val normalizedNumber: String,
    val label: String
)

/**
 * Full contact profile displayed on the Google Phone–style Contact Details screen.
 */
data class ContactDetailProfile(
    val displayName: String,
    val primaryNumber: String,
    val normalizedPrimaryNumber: String,
    val contactId: Long? = null,
    val lookupUriString: String? = null,
    val isSavedContact: Boolean = false,
    val phoneNumbers: List<ContactPhoneDetail> = emptyList(),
    val emails: List<String> = emptyList(),
    val organization: String? = null
)

/**
 * Repository reading device contacts via [ContactsContract.CommonDataKinds.Phone.CONTENT_URI].
 */
class DeviceContactsRepository(
    private val context: Context
) {

    fun hasContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Performs a fast indexed lookup via [ContactsContract.PhoneLookup.CONTENT_FILTER_URI] to check
     * whether [rawNumber] matches any saved contact on the device. Safe for low-latency screening
     * inside [com.callguard.app.telecom.PrefixCallScreeningService].
     */
    suspend fun isNumberInContacts(rawNumber: String?): Boolean = withContext(Dispatchers.IO) {
        val trimmed = rawNumber.orEmpty().trim()
        if (trimmed.isEmpty() || !hasContactsPermission()) return@withContext false

        if (lookupPhoneNumberExists(trimmed)) return@withContext true

        val normalized = PhoneNumberMatcher.normalize(trimmed)
        if (normalized.isNotEmpty() && normalized != trimmed) {
            return@withContext lookupPhoneNumberExists(normalized)
        }
        false
    }

    /**
     * Performs a fast indexed lookup via [ContactsContract.PhoneLookup.CONTENT_FILTER_URI] and
     * returns the saved contact's display name if [rawNumber] belongs to a stored contact, or
     * `null` if not saved (or permission is not granted).
     */
    suspend fun lookupContactDisplayName(rawNumber: String?): String? = withContext(Dispatchers.IO) {
        val trimmed = rawNumber.orEmpty().trim()
        if (trimmed.isEmpty() || !hasContactsPermission()) return@withContext null

        val directMatch = lookupContactIdentity(trimmed)
        if (directMatch != null) {
            return@withContext directMatch.displayName.ifBlank { trimmed }
        }

        val normalized = PhoneNumberMatcher.normalize(trimmed)
        if (normalized.isNotEmpty() && normalized != trimmed) {
            val normalizedMatch = lookupContactIdentity(normalized)
            if (normalizedMatch != null) {
                return@withContext normalizedMatch.displayName.ifBlank { trimmed }
            }
        }
        null
    }

    private fun lookupPhoneNumberExists(phoneNumber: String): Boolean {
        val lookupUri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        return try {
            context.contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup._ID),
                null,
                null,
                null
            )?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Queries phone-bearing contacts sorted alphabetically by display name on [Dispatchers.IO].
     * Deduplicates identical `(displayName, normalizedNumber)` pairs safely.
     */
    suspend fun fetchContacts(limit: Int = 2_000): List<DeviceContactEntry> =
        withContext(Dispatchers.IO) {
            if (!hasContactsPermission()) return@withContext emptyList()

            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone._ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.STARRED,
                ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                ContactsContract.CommonDataKinds.Phone.TYPE,
                ContactsContract.CommonDataKinds.Phone.LABEL
            )

            val results = mutableListOf<DeviceContactEntry>()
            val seenKeys = HashSet<String>()

            try {
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(
                        ContactsContract.CommonDataKinds.Phone._ID
                    )
                    val nameIdx = cursor.getColumnIndexOrThrow(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY
                    )
                    val numberIdx = cursor.getColumnIndexOrThrow(
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    )
                    val starredIdx = cursor.getColumnIndex(
                        ContactsContract.CommonDataKinds.Phone.STARRED
                    )
                    val photoIdx = cursor.getColumnIndex(
                        ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
                    )
                    val typeIdx = cursor.getColumnIndex(
                        ContactsContract.CommonDataKinds.Phone.TYPE
                    )
                    val labelIdx = cursor.getColumnIndex(
                        ContactsContract.CommonDataKinds.Phone.LABEL
                    )

                    while (cursor.moveToNext() && results.size < limit) {
                        val rawNumber = cursor.getString(numberIdx).orEmpty().trim()
                        if (rawNumber.isBlank()) continue

                        val displayName = cursor.getString(nameIdx)?.trim().orEmpty()
                            .ifBlank { rawNumber }
                        val normalized = PhoneNumberMatcher.normalize(rawNumber)
                        val dedupeKey = "${displayName.lowercase()}|${normalized.ifEmpty { rawNumber }}"
                        if (!seenKeys.add(dedupeKey)) continue

                        val isStarred = starredIdx >= 0 && cursor.getInt(starredIdx) == 1
                        val photoUri = if (photoIdx >= 0) {
                            cursor.getString(photoIdx)?.takeIf { it.isNotBlank() }
                        } else {
                            null
                        }
                        val phoneType = if (typeIdx >= 0) {
                            cursor.getInt(typeIdx)
                        } else {
                            ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                        }
                        val customLabel = if (labelIdx >= 0) cursor.getString(labelIdx) else null

                        results.add(
                            DeviceContactEntry(
                                id = cursor.getLong(idIdx),
                                displayName = displayName,
                                phoneNumber = rawNumber,
                                normalizedNumber = normalized,
                                isStarred = isStarred,
                                photoThumbnailUri = photoUri,
                                phoneTypeLabel = resolvePhoneTypeLabel(phoneType, customLabel)
                            )
                        )
                    }
                }
            } catch (_: SecurityException) {
                return@withContext emptyList()
            }

            results
        }

    /**
     * Fetches matching phone contacts directly from Android's [ContactsContract] using:
     * 1. [ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI] for fast indexed matches,
     * 2. Digit-stripped filter lookup for formatted numbers, and
     * 3. Full anywhere-substring matching via [com.callguard.app.ui.SubstringSearchEngine] (`indexOf`
     *    and `Regex.find`) so mid-word and mid-number substrings (e.g. "rcer" in "Alice Mercer"
     *    or "55501" in "+1 (415) 555-0192") are always returned.
     */
    suspend fun searchContacts(
        query: String,
        limit: Int = 50,
        includeT9: Boolean = false
    ): List<DeviceContactEntry> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty() || !hasContactsPermission()) return@withContext emptyList()

            val results = mutableListOf<DeviceContactEntry>()
            val seenKeys = HashSet<String>()

            queryFilteredContacts(trimmed, limit, results, seenKeys)

            // If user entered formatted phone digits (e.g. "+1 (415) 555"), also query by raw digits
            val normalizedDigits = PhoneNumberMatcher.normalize(trimmed).removePrefix("+")
            if (normalizedDigits.length >= 2 && normalizedDigits != trimmed && results.size < limit) {
                queryFilteredContacts(normalizedDigits, limit, results, seenKeys)
            }
            val withoutTrunkZero = normalizedDigits.trimStart('0')
            if (withoutTrunkZero.length >= 3 && withoutTrunkZero != normalizedDigits && results.size < limit) {
                queryFilteredContacts(withoutTrunkZero, limit, results, seenKeys)
            }

            // Supplement with anywhere-inside-string substring (and optional T9) matching via
            // indexOf & Regex.find (Android's CONTENT_FILTER_URI only matches word prefixes on many OEMs).
            if (trimmed.length >= 2 && results.size < limit) {
                queryAnywhereSubstringContacts(trimmed, limit, includeT9, results, seenKeys)
            }

            results
        }

    private fun queryAnywhereSubstringContacts(
        query: String,
        limit: Int,
        includeT9: Boolean,
        results: MutableList<DeviceContactEntry>,
        seenKeys: MutableSet<String>
    ) {
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.STARRED,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL
        )
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY
                )
                val numberIdx = cursor.getColumnIndexOrThrow(
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                )
                val starredIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)
                val photoIdx = cursor.getColumnIndex(
                    ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
                )
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)

                var scanned = 0
                val maxScan = 3_000
                while (cursor.moveToNext() && results.size < limit && scanned < maxScan) {
                    scanned++
                    val rawNumber = cursor.getString(numberIdx).orEmpty().trim()
                    if (rawNumber.isBlank()) continue

                    val displayName = cursor.getString(nameIdx)?.trim().orEmpty()
                        .ifBlank { rawNumber }

                    val matched = com.callguard.app.ui.SubstringSearchEngine.matchesContact(
                        displayName,
                        rawNumber,
                        query
                    ) || (includeT9 && com.callguard.app.ui.SubstringSearchEngine.findT9NameMatch(
                        displayName,
                        query
                    ).isMatch)
                    if (!matched) {
                        continue
                    }

                    val normalized = PhoneNumberMatcher.normalize(rawNumber)
                    val dedupeKey = "${displayName.lowercase()}|${normalized.ifEmpty { rawNumber }}"
                    if (!seenKeys.add(dedupeKey)) continue

                    val isStarred = starredIdx >= 0 && cursor.getInt(starredIdx) == 1
                    val photoUri = if (photoIdx >= 0) {
                        cursor.getString(photoIdx)?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                    val phoneType = if (typeIdx >= 0) {
                        cursor.getInt(typeIdx)
                    } else {
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    }
                    val customLabel = if (labelIdx >= 0) cursor.getString(labelIdx) else null

                    results.add(
                        DeviceContactEntry(
                            id = cursor.getLong(idIdx),
                            displayName = displayName,
                            phoneNumber = rawNumber,
                            normalizedNumber = normalized,
                            isStarred = isStarred,
                            photoThumbnailUri = photoUri,
                            phoneTypeLabel = resolvePhoneTypeLabel(phoneType, customLabel)
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        } catch (_: Exception) {
            // Ignore provider errors gracefully
        }
    }

    private fun queryFilteredContacts(
        filterText: String,
        limit: Int,
        results: MutableList<DeviceContactEntry>,
        seenKeys: MutableSet<String>
    ) {
        val filterUri = Uri.withAppendedPath(
            ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI,
            Uri.encode(filterText)
        )
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.STARRED,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL
        )
        try {
            context.contentResolver.query(
                filterUri,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY
                )
                val numberIdx = cursor.getColumnIndexOrThrow(
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                )
                val starredIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)
                val photoIdx = cursor.getColumnIndex(
                    ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
                )
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)

                while (cursor.moveToNext() && results.size < limit) {
                    val rawNumber = cursor.getString(numberIdx).orEmpty().trim()
                    if (rawNumber.isBlank()) continue

                    val displayName = cursor.getString(nameIdx)?.trim().orEmpty()
                        .ifBlank { rawNumber }
                    val normalized = PhoneNumberMatcher.normalize(rawNumber)
                    val dedupeKey = "${displayName.lowercase()}|${normalized.ifEmpty { rawNumber }}"
                    if (!seenKeys.add(dedupeKey)) continue

                    val isStarred = starredIdx >= 0 && cursor.getInt(starredIdx) == 1
                    val photoUri = if (photoIdx >= 0) {
                        cursor.getString(photoIdx)?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                    val phoneType = if (typeIdx >= 0) {
                        cursor.getInt(typeIdx)
                    } else {
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    }
                    val customLabel = if (labelIdx >= 0) cursor.getString(labelIdx) else null

                    results.add(
                        DeviceContactEntry(
                            id = cursor.getLong(idIdx),
                            displayName = displayName,
                            phoneNumber = rawNumber,
                            normalizedNumber = normalized,
                            isStarred = isStarred,
                            photoThumbnailUri = photoUri,
                            phoneTypeLabel = resolvePhoneTypeLabel(phoneType, customLabel)
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        } catch (_: Exception) {
            // Ignore malformed URI edge cases
        }
    }

    private fun resolvePhoneTypeLabel(type: Int, customLabel: String?): String {
        return ContactsContract.CommonDataKinds.Phone.getTypeLabel(
            context.resources,
            type,
            customLabel
        )?.toString()?.takeIf { it.isNotBlank() } ?: "Phone"
    }

    /**
     * Loads full contact details (display name, all phone numbers with labels, emails,
     * organization, and system lookup URI) for [phoneNumber] via [ContactsContract].
     * Safely returns an unsaved profile when permission is missing or no saved contact matches.
     */
    suspend fun fetchContactProfileByNumber(
        phoneNumber: String,
        fallbackName: String? = null
    ): ContactDetailProfile = withContext(Dispatchers.IO) {
        val cleanedNumber = phoneNumber.trim()
        val normalized = PhoneNumberMatcher.normalize(cleanedNumber)
        val fallbackPhoneList = if (cleanedNumber.isNotEmpty()) {
            listOf(
                ContactPhoneDetail(
                    number = cleanedNumber,
                    normalizedNumber = normalized,
                    label = "Phone"
                )
            )
        } else {
            emptyList()
        }
        val fallbackProfile = ContactDetailProfile(
            displayName = fallbackName?.takeIf { it.isNotBlank() } ?: cleanedNumber,
            primaryNumber = cleanedNumber,
            normalizedPrimaryNumber = normalized,
            isSavedContact = false,
            phoneNumbers = fallbackPhoneList
        )

        if (cleanedNumber.isEmpty() || !hasContactsPermission()) {
            return@withContext fallbackProfile
        }

        val lookupMatch = lookupContactIdentity(cleanedNumber)
            ?: normalized.takeIf { it.isNotEmpty() && it != cleanedNumber }?.let {
                lookupContactIdentity(it)
            }
            ?: return@withContext fallbackProfile

        val contactId = lookupMatch.contactId
        val lookupUri = ContactsContract.Contacts.getLookupUri(contactId, lookupMatch.lookupKey)
        val phones = queryContactPhones(contactId).ifEmpty { fallbackPhoneList }
        val emails = queryContactEmails(contactId)
        val organization = queryContactOrganization(contactId)

        val resolvedPrimary = phones.firstOrNull {
            val pDigits = it.normalizedNumber.removePrefix("+")
            val qDigits = normalized.removePrefix("+")
            pDigits.isNotEmpty() && qDigits.isNotEmpty() && (
                pDigits == qDigits ||
                    (pDigits.length >= 10 && qDigits.length >= 10 &&
                        pDigits.takeLast(10) == qDigits.takeLast(10))
                )
        }?.number ?: cleanedNumber

        ContactDetailProfile(
            displayName = lookupMatch.displayName.ifBlank { fallbackProfile.displayName },
            primaryNumber = resolvedPrimary,
            normalizedPrimaryNumber = PhoneNumberMatcher.normalize(resolvedPrimary),
            contactId = contactId,
            lookupUriString = lookupUri?.toString(),
            isSavedContact = true,
            phoneNumbers = phones,
            emails = emails,
            organization = organization
        )
    }

    private data class LookupIdentity(
        val contactId: Long,
        val lookupKey: String,
        val displayName: String
    )

    private fun lookupContactIdentity(phoneNumber: String): LookupIdentity? {
        val lookupUri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        val projection = arrayOf(
            ContactsContract.PhoneLookup.CONTACT_ID,
            ContactsContract.PhoneLookup.LOOKUP_KEY,
            ContactsContract.PhoneLookup.DISPLAY_NAME
        )
        return try {
            context.contentResolver.query(lookupUri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.CONTACT_ID)
                    val keyIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.LOOKUP_KEY)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                    val contactId = if (idIdx >= 0) cursor.getLong(idIdx) else return@use null
                    val lookupKey = if (keyIdx >= 0) cursor.getString(keyIdx).orEmpty() else ""
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    LookupIdentity(contactId, lookupKey, name)
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun queryContactPhones(contactId: Long): List<ContactPhoneDetail> {
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL
        )
        val results = mutableListOf<ContactPhoneDetail>()
        val seen = HashSet<String>()
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(contactId.toString()),
                null
            )?.use { cursor ->
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)
                while (cursor.moveToNext()) {
                    val raw = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    if (raw.isBlank()) continue
                    val normalized = PhoneNumberMatcher.normalize(raw)
                    val dedupeKey = normalized.ifEmpty { raw }
                    if (!seen.add(dedupeKey)) continue
                    val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else ContactsContract.CommonDataKinds.Phone.TYPE_OTHER
                    val customLabel = if (labelIdx >= 0) cursor.getString(labelIdx) else null
                    val typeLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                        context.resources,
                        type,
                        customLabel
                    )?.toString()?.takeIf { it.isNotBlank() } ?: "Phone"
                    results.add(
                        ContactPhoneDetail(
                            number = raw,
                            normalizedNumber = normalized,
                            label = typeLabel
                        )
                    )
                }
            }
        } catch (_: Exception) {
            // Return whatever was collected
        }
        return results
    }

    private fun queryContactEmails(contactId: Long): List<String> {
        val projection = arrayOf(ContactsContract.CommonDataKinds.Email.ADDRESS)
        val results = mutableListOf<String>()
        val seen = HashSet<String>()
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                projection,
                "${ContactsContract.CommonDataKinds.Email.CONTACT_ID} = ?",
                arrayOf(contactId.toString()),
                null
            )?.use { cursor ->
                val addrIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
                while (cursor.moveToNext()) {
                    val email = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty().trim() else ""
                    if (email.isNotBlank() && seen.add(email.lowercase())) {
                        results.add(email)
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore provider errors
        }
        return results
    }

    private fun queryContactOrganization(contactId: Long): String? {
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Organization.COMPANY,
            ContactsContract.CommonDataKinds.Organization.TITLE
        )
        return try {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(
                    contactId.toString(),
                    ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE
                ),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val companyIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Organization.COMPANY)
                    val titleIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Organization.TITLE)
                    val company = if (companyIdx >= 0) cursor.getString(companyIdx).orEmpty().trim() else ""
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty().trim() else ""
                    listOf(title, company).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { null }
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
