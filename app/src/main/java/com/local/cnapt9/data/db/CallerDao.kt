package com.local.cnapt9.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CallerDao {

    @Query("SELECT * FROM captured_callers ORDER BY lastCallTimestamp DESC, updatedAt DESC")
    fun observeAllCallers(): Flow<List<CapturedCallerEntity>>

    @Query("SELECT * FROM captured_callers")
    suspend fun getAllCallers(): List<CapturedCallerEntity>

    @Query("SELECT * FROM captured_callers WHERE normalizedNumber = :normalizedNumber LIMIT 1")
    suspend fun getByNormalizedNumber(normalizedNumber: String): CapturedCallerEntity?

    @Upsert
    suspend fun upsert(entity: CapturedCallerEntity)

    @Upsert
    suspend fun upsertAll(entities: List<CapturedCallerEntity>)

    @Transaction
    suspend fun replaceBatch(entities: List<CapturedCallerEntity>) {
        upsertAll(entities)
    }
}
