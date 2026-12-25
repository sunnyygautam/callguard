package com.callguard.app.data.repository

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.callguard.app.telecom.PhoneNumberMatcher
import com.callguard.app.telecom.SimSlotResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Normalized call direction / outcome types mapped from Android's [CallLog.Calls.TYPE].
 */
enum class DeviceCallType {
    INCOMING,
    OUTGOING,
    MISSED,
    REJECTED
}

/**
 * Represents a single call entry retrieved from Android's system [CallLog.Calls] provider.
 */
data class DeviceCallLogEntry(
    val id: Long,
    val number: String,
    val cachedName: String?,
    val type: DeviceCallType,
    val dateMillis: Long,
    val durationSeconds: Long,
    val simSlot: Int? = null,
    val simCarrierName: String? = null,
    val cachedPhotoUri: String? = null,
    val cachedNumberLabel: String? = null,
    val isSystemBlocked: Boolean = false
)

/**
 * Repository reading the device's system call history via [CallLog.Calls.CONTENT_URI].
 */
class DeviceCallLogRepository(
    private val context: Context
) {

    fun hasCallLogPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasWriteCallLogPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Deletes a single call entry from Android's system [CallLog.Calls] provider on [Dispatchers.IO].
     * Returns true if at least one row was deleted, or false if permission is missing / delete failed.
     */
    suspend fun deleteCallLogEntry(callLogId: Long): Boolean =
        withContext(Dispatchers.IO) {
            if (!hasWriteCallLogPermission()) return@withContext false
            try {
                val deletedRows = context.contentResolver.delete(
                    CallLog.Calls.CONTENT_URI,
                    "${CallLog.Calls._ID} = ?",
                    arrayOf(callLogId.toString())
                )
                deletedRows > 0
            } catch (_: SecurityException) {
                false
            }
        }

    /**
     * Restores backed-up call log entries into Android's system [CallLog.Calls] provider on
     * [Dispatchers.IO], skipping entries that already exist (matched by normalized number,
     * timestamp, and call type) to avoid duplicates.
     *
     * Returns the number of newly inserted call log rows, or `0` if [Manifest.permission.WRITE_CALL_LOG]
     * is not granted.
     */
    suspend fun restoreCallLogEntries(entries: List<DeviceCallLogEntry>): Int =
        withContext(Dispatchers.IO) {
            if (entries.isEmpty() || !hasWriteCallLogPermission()) return@withContext 0

            val existingKeys = HashSet<String>()
            if (hasCallLogPermission()) {
                val existing = fetchRecentCalls(limit = 5_000)
                for (item in existing) {
                    existingKeys.add(callHistoryDedupeKey(item.number, item.dateMillis, item.type))
                }
            }

            var insertedCount = 0
            for (entry in entries) {
                val cleanedNumber = entry.number.trim()
                if (cleanedNumber.isBlank() || entry.dateMillis <= 0L) continue

                val key = callHistoryDedupeKey(cleanedNumber, entry.dateMillis, entry.type)
                if (!existingKeys.add(key)) continue

                val systemType = when (entry.type) {
                    DeviceCallType.INCOMING -> CallLog.Calls.INCOMING_TYPE
                    DeviceCallType.OUTGOING -> CallLog.Calls.OUTGOING_TYPE
                    DeviceCallType.MISSED -> CallLog.Calls.MISSED_TYPE
                    DeviceCallType.REJECTED -> CallLog.Calls.REJECTED_TYPE
                }

                val values = ContentValues().apply {
                    put(CallLog.Calls.NUMBER, cleanedNumber)
                    if (!entry.cachedName.isNullOrBlank()) {
                        put(CallLog.Calls.CACHED_NAME, entry.cachedName.trim())
                    }
                    put(CallLog.Calls.TYPE, systemType)
                    put(CallLog.Calls.DATE, entry.dateMillis)
                    put(CallLog.Calls.DURATION, entry.durationSeconds.coerceAtLeast(0L))
                    put(CallLog.Calls.NEW, 0)
                }

                try {
                    val insertedUri = context.contentResolver.insert(CallLog.Calls.CONTENT_URI, values)
                    if (insertedUri != null) {
                        insertedCount++
                    }
                } catch (_: SecurityException) {
                    break
                } catch (_: Exception) {
                    // Skip malformed row without failing the rest of the restore batch.
                }
            }
            insertedCount
        }

    private fun callHistoryDedupeKey(
        rawNumber: String,
        dateMillis: Long,
        type: DeviceCallType
    ): String {
        val normalized = PhoneNumberMatcher.normalize(rawNumber).ifBlank { rawNumber.trim() }
        return "$normalized|$dateMillis|${type.name}"
    }

    /**
     * Queries up to [limit] most recent calls from Android's [CallLog.Calls] provider on [Dispatchers.IO].
     * Returns an empty list safely if permission has not been granted.
     */
    suspend fun fetchRecentCalls(limit: Int = 50): List<DeviceCallLogEntry> =
        withContext(Dispatchers.IO) {
            if (!hasCallLogPermission()) return@withContext emptyList()

            val projection = arrayOf(
                CallLog.Calls._ID,
                CallLog.Calls.NUMBER,
                CallLog.Calls.CACHED_NAME,
                CallLog.Calls.TYPE,
                CallLog.Calls.DATE,
                CallLog.Calls.DURATION,
                CallLog.Calls.PHONE_ACCOUNT_ID,
                CallLog.Calls.CACHED_PHOTO_URI,
                CallLog.Calls.CACHED_NUMBER_TYPE,
                CallLog.Calls.CACHED_NUMBER_LABEL,
                CallLog.Calls.BLOCK_REASON
            )

            val simSnapshot = SimSlotResolver.loadSnapshot(context)
            val entries = mutableListOf<DeviceCallLogEntry>()
            try {
                context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${CallLog.Calls.DATE} DESC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
                    val numberIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                    val nameIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                    val typeIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                    val dateIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                    val durationIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
                    val phoneAccountIdIdx = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_ID)
                    val photoUriIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_PHOTO_URI)
                    val numTypeIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NUMBER_TYPE)
                    val numLabelIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NUMBER_LABEL)
                    val blockReasonIdx = cursor.getColumnIndex(CallLog.Calls.BLOCK_REASON)

                    while (cursor.moveToNext() && entries.size < limit) {
                        val rawType = cursor.getInt(typeIdx)
                        val mappedType = when (rawType) {
                            CallLog.Calls.INCOMING_TYPE -> DeviceCallType.INCOMING
                            CallLog.Calls.OUTGOING_TYPE -> DeviceCallType.OUTGOING
                            CallLog.Calls.MISSED_TYPE -> DeviceCallType.MISSED
                            CallLog.Calls.REJECTED_TYPE,
                            CallLog.Calls.BLOCKED_TYPE -> DeviceCallType.REJECTED
                            else -> DeviceCallType.INCOMING
                        }
                        val rawAccountId = if (phoneAccountIdIdx >= 0) {
                            cursor.getString(phoneAccountIdIdx)
                        } else {
                            null
                        }
                        val simInfo = SimSlotResolver.resolveFromAccountId(
                            accountId = rawAccountId,
                            snapshot = simSnapshot
                        )
                        val photoUri = if (photoUriIdx >= 0) {
                            cursor.getString(photoUriIdx)?.takeIf { it.isNotBlank() }
                        } else {
                            null
                        }
                        val resolvedNumLabel = if (numTypeIdx >= 0) {
                            val nType = cursor.getInt(numTypeIdx)
                            val nCustom = if (numLabelIdx >= 0) cursor.getString(numLabelIdx) else null
                            if (nType != 0) {
                                ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                                    context.resources,
                                    nType,
                                    nCustom
                                )?.toString()?.takeIf { it.isNotBlank() }
                            } else {
                                null
                            }
                        } else {
                            null
                        }

                        val isSystemBlocked = if (blockReasonIdx >= 0) {
                            cursor.getInt(blockReasonIdx) != CallLog.Calls.BLOCK_REASON_NOT_BLOCKED
                        } else {
                            rawType == CallLog.Calls.BLOCKED_TYPE
                        }

                        entries.add(
                            DeviceCallLogEntry(
                                id = cursor.getLong(idIdx),
                                number = cursor.getString(numberIdx).orEmpty().trim(),
                                cachedName = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() },
                                type = mappedType,
                                dateMillis = cursor.getLong(dateIdx),
                                durationSeconds = cursor.getLong(durationIdx).coerceAtLeast(0L),
                                simSlot = simInfo?.slotNumber,
                                simCarrierName = simInfo?.carrierName,
                                cachedPhotoUri = photoUri,
                                cachedNumberLabel = resolvedNumLabel,
                                isSystemBlocked = isSystemBlocked
                            )
                        )
                    }
                }
            } catch (_: SecurityException) {
                return@withContext emptyList()
            }

            entries
        }

    /**
     * Queries up to [limit] matching calls from Android's [CallLog.Calls] provider for any
     * phone number in [targetNumbers], matching normalized and last-10-digit equivalents.
     */
    suspend fun fetchCallHistoryForNumbers(
        targetNumbers: Collection<String>,
        limit: Int = 100
    ): List<DeviceCallLogEntry> = withContext(Dispatchers.IO) {
        if (!hasCallLogPermission() || targetNumbers.isEmpty()) return@withContext emptyList()

        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.PHONE_ACCOUNT_ID
        )

        val simSnapshot = SimSlotResolver.loadSnapshot(context)
        val matched = mutableListOf<DeviceCallLogEntry>()
        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
                val numberIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val nameIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val typeIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durationIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
                val phoneAccountIdIdx = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_ID)

                var scanned = 0
                val maxScan = 1_500
                while (cursor.moveToNext() && matched.size < limit && scanned < maxScan) {
                    scanned++
                    val rawNumber = cursor.getString(numberIdx).orEmpty().trim()
                    if (rawNumber.isBlank()) continue
                    if (targetNumbers.none { target ->
                            com.callguard.app.ui.ContactHistoryMatcher.numbersMatch(rawNumber, target)
                        }
                    ) {
                        continue
                    }

                    val rawType = cursor.getInt(typeIdx)
                    val mappedType = when (rawType) {
                        CallLog.Calls.INCOMING_TYPE -> DeviceCallType.INCOMING
                        CallLog.Calls.OUTGOING_TYPE -> DeviceCallType.OUTGOING
                        CallLog.Calls.MISSED_TYPE -> DeviceCallType.MISSED
                        CallLog.Calls.REJECTED_TYPE,
                        CallLog.Calls.BLOCKED_TYPE -> DeviceCallType.REJECTED
                        else -> DeviceCallType.INCOMING
                    }
                    val rawAccountId = if (phoneAccountIdIdx >= 0) {
                        cursor.getString(phoneAccountIdIdx)
                    } else {
                        null
                    }
                    val simInfo = SimSlotResolver.resolveFromAccountId(
                        accountId = rawAccountId,
                        snapshot = simSnapshot
                    )

                    matched.add(
                        DeviceCallLogEntry(
                            id = cursor.getLong(idIdx),
                            number = rawNumber,
                            cachedName = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() },
                            type = mappedType,
                            dateMillis = cursor.getLong(dateIdx),
                            durationSeconds = cursor.getLong(durationIdx).coerceAtLeast(0L),
                            simSlot = simInfo?.slotNumber,
                            simCarrierName = simInfo?.carrierName
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }

        matched
    }
}
