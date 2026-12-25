package com.fantrative.transactionflow.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DebtDao {

    @Query("SELECT * FROM debts WHERE deleted = 0 ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts WHERE deleted = 0 ORDER BY createdAt DESC")
    suspend fun getAll(): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE id = :id AND deleted = 0")
    suspend fun getById(id: String): DebtEntity?

    @Query("SELECT * FROM debts WHERE id = :id")
    suspend fun getByIdRaw(id: String): DebtEntity?

    @Upsert
    suspend fun upsert(entity: DebtEntity)

    @Upsert
    suspend fun upsertAll(entities: List<DebtEntity>)

    @Query("UPDATE debts SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE debts SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()

    @Query("SELECT id FROM debts WHERE syncStatus = 'SYNCED' AND deleted = 0")
    suspend fun getSyncedIds(): List<String>

    @Query("SELECT COUNT(*) FROM debts WHERE syncStatus = 'CONFLICT' AND deleted = 0")
    fun observeConflictCount(): Flow<Int>

    @Query("DELETE FROM debts WHERE id IN (:ids)")
    suspend fun hardDeleteAll(ids: List<String>)
}

@Dao
interface DebtPaymentDao {

    @Query(
        "SELECT * FROM debt_payments WHERE deleted = 0 AND debtId = :debtId " +
            "ORDER BY createdAt DESC"
    )
    fun observeByDebt(debtId: String): Flow<List<DebtPaymentEntity>>

    @Query("SELECT * FROM debt_payments WHERE id = :id")
    suspend fun getByIdRaw(id: String): DebtPaymentEntity?

    @Upsert
    suspend fun upsert(entity: DebtPaymentEntity)

    @Upsert
    suspend fun upsertAll(entities: List<DebtPaymentEntity>)

    @Query("UPDATE debt_payments SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE debt_payments SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()

    @Query("SELECT id FROM debt_payments WHERE syncStatus = 'SYNCED' AND deleted = 0")
    suspend fun getSyncedIds(): List<String>

    @Query("SELECT COUNT(*) FROM debt_payments WHERE syncStatus = 'CONFLICT' AND deleted = 0")
    fun observeConflictCount(): Flow<Int>

    @Query("SELECT id FROM debt_payments WHERE syncStatus = 'SYNCED' AND deleted = 0 AND debtId IN (:parentIds)")
    suspend fun getSyncedIdsForParents(parentIds: List<String>): List<String>

    @Query("SELECT id FROM debt_payments WHERE syncStatus = 'SYNCED' AND deleted = 0 AND debtId NOT IN (:parentIds)")
    suspend fun getSyncedIdsOutsideParents(parentIds: List<String>): List<String>

    @Query("DELETE FROM debt_payments WHERE id IN (:ids)")
    suspend fun hardDeleteAll(ids: List<String>)
}

@Dao
interface ReceivableDao {

    @Query("SELECT * FROM receivables WHERE deleted = 0 ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ReceivableEntity>>

    @Query("SELECT * FROM receivables WHERE deleted = 0 ORDER BY createdAt DESC")
    suspend fun getAll(): List<ReceivableEntity>

    @Query("SELECT * FROM receivables WHERE id = :id AND deleted = 0")
    suspend fun getById(id: String): ReceivableEntity?

    @Query("SELECT * FROM receivables WHERE id = :id")
    suspend fun getByIdRaw(id: String): ReceivableEntity?

    @Upsert
    suspend fun upsert(entity: ReceivableEntity)

    @Upsert
    suspend fun upsertAll(entities: List<ReceivableEntity>)

    @Query("UPDATE receivables SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE receivables SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()

    @Query("SELECT id FROM receivables WHERE syncStatus = 'SYNCED' AND deleted = 0")
    suspend fun getSyncedIds(): List<String>

    @Query("SELECT COUNT(*) FROM receivables WHERE syncStatus = 'CONFLICT' AND deleted = 0")
    fun observeConflictCount(): Flow<Int>

    @Query("DELETE FROM receivables WHERE id IN (:ids)")
    suspend fun hardDeleteAll(ids: List<String>)
}

@Dao
interface ReceivablePaymentDao {

    @Query(
        "SELECT * FROM receivable_payments WHERE deleted = 0 AND receivableId = :receivableId " +
            "ORDER BY createdAt DESC"
    )
    fun observeByReceivable(receivableId: String): Flow<List<ReceivablePaymentEntity>>

    @Query("SELECT * FROM receivable_payments WHERE id = :id")
    suspend fun getByIdRaw(id: String): ReceivablePaymentEntity?

    @Upsert
    suspend fun upsert(entity: ReceivablePaymentEntity)

    @Upsert
    suspend fun upsertAll(entities: List<ReceivablePaymentEntity>)

    @Query("UPDATE receivable_payments SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE receivable_payments SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()

    @Query("SELECT id FROM receivable_payments WHERE syncStatus = 'SYNCED' AND deleted = 0")
    suspend fun getSyncedIds(): List<String>

    @Query("SELECT COUNT(*) FROM receivable_payments WHERE syncStatus = 'CONFLICT' AND deleted = 0")
    fun observeConflictCount(): Flow<Int>

    @Query("SELECT id FROM receivable_payments WHERE syncStatus = 'SYNCED' AND deleted = 0 AND receivableId IN (:parentIds)")
    suspend fun getSyncedIdsForParents(parentIds: List<String>): List<String>

    @Query("SELECT id FROM receivable_payments WHERE syncStatus = 'SYNCED' AND deleted = 0 AND receivableId NOT IN (:parentIds)")
    suspend fun getSyncedIdsOutsideParents(parentIds: List<String>): List<String>

    @Query("DELETE FROM receivable_payments WHERE id IN (:ids)")
    suspend fun hardDeleteAll(ids: List<String>)
}
