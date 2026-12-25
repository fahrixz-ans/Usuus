package com.fantrative.transactionflow.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {

    @Query("SELECT * FROM user_profile WHERE deleted = 0 LIMIT 1")
    fun observeFirst(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE deleted = 0 LIMIT 1")
    suspend fun getFirst(): UserProfileEntity?

    @Query("SELECT COUNT(*) FROM user_profile")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(entity: UserProfileEntity)

    @Query("UPDATE user_profile SET syncStatus = :status")
    suspend fun markAllStatus(status: String)

    @Query("UPDATE user_profile SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()
}

@Dao
interface AuditLogDao {

    @Query(
        "SELECT * FROM audit_logs WHERE deleted = 0 ORDER BY createdAt DESC LIMIT :limit"
    )
    fun observeRecent(limit: Int): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: AuditLogEntity)

    @Query("SELECT * FROM audit_logs WHERE id = :id")
    suspend fun getByIdRaw(id: String): AuditLogEntity?

    @Query("UPDATE audit_logs SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE audit_logs SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()
}

@Dao
interface OutboxDao {

    /**
     * Satu baris per (entityType, entityId): operasi baru MENGGANTIKAN operasi
     * lama yang belum terkirim (indeks unik + REPLACE) — idempoten.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: OutboxEntity)

    /** Tandai baris outbox sebagai konflik (menunggu keputusan pengguna). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun markConflict(item: OutboxEntity)

    @Query("SELECT * FROM sync_outbox WHERE attempts < :maxAttempts AND lastError != 'CONFLICT' ORDER BY id ASC LIMIT :limit")
    suspend fun nextBatch(maxAttempts: Int, limit: Int): List<OutboxEntity>

    @Query("DELETE FROM sync_outbox WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE sync_outbox SET attempts = attempts + 1, lastError = :error, lastAttemptAt = :time WHERE id = :id")
    suspend fun bumpAttempt(id: Long, error: String, time: Long)

    @Query("SELECT COUNT(*) FROM sync_outbox")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE attempts > 0")
    fun observeFailedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE lastError = :conflictMark")
    fun observeConflictQueueCount(conflictMark: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_outbox")
    suspend fun pendingCountSnapshot(): Int

    /** Baris "mati" (melewati batas percobaan) — menunggu aksi pengguna. */
    @Query("SELECT COUNT(*) FROM sync_outbox WHERE attempts >= :maxAttempts AND lastError != 'CONFLICT'")
    suspend fun deadCount(maxAttempts: Int): Int

    /** Reset percobaan untuk tombol \"Coba lagi\". */
    @Query("UPDATE sync_outbox SET attempts = 0, lastError = '', lastAttemptAt = 0 WHERE lastError != 'CONFLICT'")
    suspend fun resetFailures()

    /** Selesaikan konflik dengan memakai data perangkat ini. */
    @Query("UPDATE sync_outbox SET attempts = 0, lastError = '' WHERE lastError = 'CONFLICT'")
    suspend fun resolveConflictsUseLocal()
}
