package com.fantrative.transactionflow.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {

    @Query("SELECT * FROM accounts WHERE deleted = 0 ORDER BY createdAt ASC, name ASC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE deleted = 0 ORDER BY createdAt ASC, name ASC")
    suspend fun getAll(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE deleted = 0")
    suspend fun getAllActive(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id AND deleted = 0")
    suspend fun getById(id: String): AccountEntity?

    /** Termasuk baris yang dihapus lunak (dipakai sync engine). */
    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getByIdRaw(id: String): AccountEntity?

    @Upsert
    suspend fun upsert(entity: AccountEntity)

    @Upsert
    suspend fun upsertAll(entities: List<AccountEntity>)

    @Query("UPDATE accounts SET balanceCurrent = balanceCurrent + :delta WHERE id = :accountId")
    suspend fun adjustBalance(accountId: String, delta: Long)

    @Query("UPDATE accounts SET balanceCurrent = :value WHERE id = :accountId")
    suspend fun setBalance(accountId: String, value: Long)

    @Query("SELECT COUNT(*) FROM accounts WHERE deleted = 0")
    suspend fun count(): Int

    @Query("UPDATE accounts SET syncStatus = :status WHERE id = :id")
    suspend fun markStatus(id: String, status: String)

    @Query("UPDATE accounts SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE accounts SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()

    @Query("SELECT id FROM accounts WHERE syncStatus = 'SYNCED' AND deleted = 0")
    suspend fun getSyncedIds(): List<String>

    @Query("SELECT COUNT(*) FROM accounts WHERE syncStatus = 'CONFLICT' AND deleted = 0")
    fun observeConflictCount(): Flow<Int>

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun hardDelete(id: String)

    @Query("DELETE FROM accounts WHERE id IN (:ids)")
    suspend fun hardDeleteAll(ids: List<String>)
}

@Dao
interface CategoryDao {

    @Query("SELECT * FROM categories WHERE deleted = 0 ORDER BY createdAt ASC, name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE deleted = 0 ORDER BY createdAt ASC, name ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id AND deleted = 0")
    suspend fun getById(id: String): CategoryEntity?

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getByIdRaw(id: String): CategoryEntity?

    @Query("SELECT COUNT(*) FROM categories WHERE deleted = 0")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(entity: CategoryEntity)

    @Upsert
    suspend fun upsertAll(entities: List<CategoryEntity>)

    @Query("UPDATE categories SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE categories SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()

    @Query("SELECT id FROM categories WHERE syncStatus = 'SYNCED' AND deleted = 0")
    suspend fun getSyncedIds(): List<String>

    @Query("SELECT COUNT(*) FROM categories WHERE syncStatus = 'CONFLICT' AND deleted = 0")
    fun observeConflictCount(): Flow<Int>

    @Query("DELETE FROM categories WHERE id IN (:ids)")
    suspend fun hardDeleteAll(ids: List<String>)
}

@Dao
interface TransactionDao {

    @Query(
        "SELECT * FROM transactions WHERE deleted = 0 " +
            "ORDER BY dateIso DESC, createdAt DESC, id DESC LIMIT :limit"
    )
    fun observeRecent(limit: Int): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions WHERE deleted = 0 AND dateIso = :dateIso " +
            "ORDER BY createdAt DESC"
    )
    fun observeOnDate(dateIso: String): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions WHERE deleted = 0 AND dateIso >= :fromIso AND dateIso <= :toIso " +
            "ORDER BY dateIso ASC, createdAt ASC"
    )
    suspend fun getBetween(fromIso: String, toIso: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id AND deleted = 0")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getByIdRaw(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE deleted = 0 ORDER BY dateIso DESC, createdAt DESC LIMIT :limit")
    suspend fun getRecent(limit: Int): List<TransactionEntity>

    /** Halaman berikutnya (terbaru dulu); cursor null = dari awal. */
    @Query(
        "SELECT * FROM transactions WHERE deleted = 0 AND " +
            "(:cursorDate IS NULL OR dateIso < :cursorDate OR (dateIso = :cursorDate AND createdAt <= :cursorCreatedAt)) " +
            "AND (:accountId IS NULL OR accountId = :accountId) " +
            "AND (:categoryId IS NULL OR categoryId = :categoryId) " +
            "AND (:type IS NULL OR type = :type) " +
            "AND (:dateFrom IS NULL OR dateIso >= :dateFrom) " +
            "AND (:dateTo IS NULL OR dateIso <= :dateTo) " +
            "ORDER BY dateIso DESC, createdAt DESC, id DESC LIMIT :limit"
    )
    suspend fun pageFilteredNewest(
        cursorDate: String?,
        cursorCreatedAt: Long,
        accountId: String?,
        categoryId: String?,
        type: String?,
        dateFrom: String?,
        dateTo: String?,
        limit: Int,
    ): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE deleted = 0 AND " +
            "(:cursorDate IS NULL OR dateIso > :cursorDate OR (dateIso = :cursorDate AND createdAt >= :cursorCreatedAt)) " +
            "AND (:accountId IS NULL OR accountId = :accountId) " +
            "AND (:categoryId IS NULL OR categoryId = :categoryId) " +
            "AND (:type IS NULL OR type = :type) " +
            "AND (:dateFrom IS NULL OR dateIso >= :dateFrom) " +
            "AND (:dateTo IS NULL OR dateIso <= :dateTo) " +
            "ORDER BY dateIso ASC, createdAt ASC, id ASC LIMIT :limit"
    )
    suspend fun pageFilteredOldest(
        cursorDate: String?,
        cursorCreatedAt: Long,
        accountId: String?,
        categoryId: String?,
        type: String?,
        dateFrom: String?,
        dateTo: String?,
        limit: Int,
    ): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE deleted = 0 AND transferId = :transferId " +
            "AND id != :excludeId LIMIT 1"
    )
    suspend fun findCounterpart(transferId: String, excludeId: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE deleted = 0")
    suspend fun getAllActive(): List<TransactionEntity>

    @Upsert
    suspend fun upsert(entity: TransactionEntity)

    @Upsert
    suspend fun upsertAll(entities: List<TransactionEntity>)

    @Query("UPDATE transactions SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE transactions SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()

    @Query("SELECT id FROM transactions WHERE syncStatus = 'SYNCED' AND deleted = 0")
    suspend fun getSyncedIds(): List<String>

    @Query("SELECT COUNT(*) FROM transactions WHERE syncStatus = 'CONFLICT' AND deleted = 0")
    fun observeConflictCount(): Flow<Int>

    @Query("DELETE FROM transactions WHERE id IN (:ids)")
    suspend fun hardDeleteAll(ids: List<String>)
}

@Dao
interface TransferDao {

    @Query("SELECT * FROM transfers WHERE transferId = :id")
    suspend fun getByIdRaw(id: String): TransferEntity?

    @Upsert
    suspend fun upsert(entity: TransferEntity)

    @Upsert
    suspend fun upsertAll(entities: List<TransferEntity>)

    @Query("UPDATE transfers SET syncStatus = :status WHERE transferId IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE transfers SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()

    @Query("SELECT transferId FROM transfers WHERE syncStatus = 'SYNCED' AND deleted = 0")
    suspend fun getSyncedIds(): List<String>

    @Query("DELETE FROM transfers WHERE transferId IN (:ids)")
    suspend fun hardDeleteAll(ids: List<String>)
}
