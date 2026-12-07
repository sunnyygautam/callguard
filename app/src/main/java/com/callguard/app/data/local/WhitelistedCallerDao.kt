package com.callguard.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for managing user-whitelisted transactional callers.
 */
@Dao
interface WhitelistedCallerDao {

    @Query("SELECT * FROM whitelisted_callers ORDER BY created_at DESC")
    fun observeAll(): Flow<List<WhitelistedCallerEntity>>

    @Query("SELECT * FROM whitelisted_callers WHERE is_active = 1")
    suspend fun getActiveEntries(): List<WhitelistedCallerEntity>

    @Query("SELECT * FROM whitelisted_callers WHERE normalized_key = :normalizedKey LIMIT 1")
    suspend fun findByNormalizedKey(normalizedKey: String): WhitelistedCallerEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: WhitelistedCallerEntity): Long

    @Update
    suspend fun update(entity: WhitelistedCallerEntity)

    @Delete
    suspend fun delete(entity: WhitelistedCallerEntity)
}
