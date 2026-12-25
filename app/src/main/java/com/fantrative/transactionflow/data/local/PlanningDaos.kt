package com.fantrative.transactionflow.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetDao {

    @Query("SELECT * FROM budgets WHERE deleted = 0 ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE deleted = 0 ORDER BY createdAt DESC")
    suspend fun getAll(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE id = :id AND deleted = 0")
    suspend fun getById(id: String): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE id = :id")
    suspend fun getByIdRaw(id: String): BudgetEntity?

    @Upsert
    suspend fun upsert(entity: BudgetEntity)

    @Upsert
    suspend fun upsertAll(entities: List<BudgetEntity>)

    @Query("UPDATE budgets SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE budgets SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()

    @Query("SELECT id FROM budgets WHERE syncStatus = 'SYNCED' AND deleted = 0")
    suspend fun getSyncedIds(): List<String>

    @Query("SELECT COUNT(*) FROM budgets WHERE syncStatus = 'CONFLICT' AND deleted = 0")
    fun observeConflictCount(): Flow<Int>

    @Query("DELETE FROM budgets WHERE id IN (:ids)")
    suspend fun hardDeleteAll(ids: List<String>)
}

@Dao
interface SavingsGoalDao {

    @Query("SELECT * FROM savings_goals WHERE deleted = 0 ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals WHERE deleted = 0 ORDER BY createdAt DESC")
    suspend fun getAll(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals WHERE id = :id AND deleted = 0")
    suspend fun getById(id: String): SavingsGoalEntity?

    @Query("SELECT * FROM savings_goals WHERE id = :id")
    suspend fun getByIdRaw(id: String): SavingsGoalEntity?

    @Upsert
    suspend fun upsert(entity: SavingsGoalEntity)

    @Upsert
    suspend fun upsertAll(entities: List<SavingsGoalEntity>)

    @Query("UPDATE savings_goals SET savedAmount = savedAmount + :delta WHERE id = :goalId")
    suspend fun adjustSavedAmount(goalId: String, delta: Long)

    @Query("UPDATE savings_goals SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE savings_goals SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()

    @Query("SELECT id FROM savings_goals WHERE syncStatus = 'SYNCED' AND deleted = 0")
    suspend fun getSyncedIds(): List<String>

    @Query("SELECT COUNT(*) FROM savings_goals WHERE syncStatus = 'CONFLICT' AND deleted = 0")
    fun observeConflictCount(): Flow<Int>

    @Query("DELETE FROM savings_goals WHERE id IN (:ids)")
    suspend fun hardDeleteAll(ids: List<String>)
}

@Dao
interface SavingsContributionDao {

    @Query(
        "SELECT * FROM savings_contributions WHERE deleted = 0 AND goalId = :goalId " +
            "ORDER BY createdAt DESC"
    )
    fun observeByGoal(goalId: String): Flow<List<SavingsContributionEntity>>

    @Query("SELECT * FROM savings_contributions WHERE id = :id")
    suspend fun getByIdRaw(id: String): SavingsContributionEntity?

    @Upsert
    suspend fun upsert(entity: SavingsContributionEntity)

    @Upsert
    suspend fun upsertAll(entities: List<SavingsContributionEntity>)

    @Query("UPDATE savings_contributions SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE savings_contributions SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()

    @Query("SELECT id FROM savings_contributions WHERE syncStatus = 'SYNCED' AND deleted = 0")
    suspend fun getSyncedIds(): List<String>

    @Query("SELECT COUNT(*) FROM savings_contributions WHERE syncStatus = 'CONFLICT' AND deleted = 0")
    fun observeConflictCount(): Flow<Int>

    @Query("SELECT id FROM savings_contributions WHERE syncStatus = 'SYNCED' AND deleted = 0 AND goalId IN (:parentIds)")
    suspend fun getSyncedIdsForParents(parentIds: List<String>): List<String>

    @Query("SELECT id FROM savings_contributions WHERE syncStatus = 'SYNCED' AND deleted = 0 AND goalId NOT IN (:parentIds)")
    suspend fun getSyncedIdsOutsideParents(parentIds: List<String>): List<String>

    @Query("DELETE FROM savings_contributions WHERE id IN (:ids)")
    suspend fun hardDeleteAll(ids: List<String>)
}

@Dao
interface BillDao {

    @Query("SELECT * FROM bills WHERE deleted = 0 ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills WHERE deleted = 0 ORDER BY createdAt DESC")
    suspend fun getAll(): List<BillEntity>

    @Query("SELECT * FROM bills WHERE id = :id AND deleted = 0")
    suspend fun getById(id: String): BillEntity?

    @Query("SELECT * FROM bills WHERE id = :id")
    suspend fun getByIdRaw(id: String): BillEntity?

    @Upsert
    suspend fun upsert(entity: BillEntity)

    @Upsert
    suspend fun upsertAll(entities: List<BillEntity>)

    @Query("UPDATE bills SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE bills SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()

    @Query("SELECT id FROM bills WHERE syncStatus = 'SYNCED' AND deleted = 0")
    suspend fun getSyncedIds(): List<String>

    @Query("SELECT COUNT(*) FROM bills WHERE syncStatus = 'CONFLICT' AND deleted = 0")
    fun observeConflictCount(): Flow<Int>

    @Query("DELETE FROM bills WHERE id IN (:ids)")
    suspend fun hardDeleteAll(ids: List<String>)
}

@Dao
interface SubscriptionDao {

    @Query("SELECT * FROM subscriptions WHERE deleted = 0 ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions WHERE deleted = 0 ORDER BY createdAt DESC")
    suspend fun getAll(): List<SubscriptionEntity>

    @Query("SELECT * FROM subscriptions WHERE id = :id AND deleted = 0")
    suspend fun getById(id: String): SubscriptionEntity?

    @Query("SELECT * FROM subscriptions WHERE id = :id")
    suspend fun getByIdRaw(id: String): SubscriptionEntity?

    @Upsert
    suspend fun upsert(entity: SubscriptionEntity)

    @Upsert
    suspend fun upsertAll(entities: List<SubscriptionEntity>)

    @Query("UPDATE subscriptions SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE subscriptions SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()

    @Query("SELECT id FROM subscriptions WHERE syncStatus = 'SYNCED' AND deleted = 0")
    suspend fun getSyncedIds(): List<String>

    @Query("SELECT COUNT(*) FROM subscriptions WHERE syncStatus = 'CONFLICT' AND deleted = 0")
    fun observeConflictCount(): Flow<Int>

    @Query("DELETE FROM subscriptions WHERE id IN (:ids)")
    suspend fun hardDeleteAll(ids: List<String>)
}

@Dao
interface RecurringDao {

    @Query("SELECT * FROM recurring_transactions WHERE deleted = 0 ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<RecurringTransactionEntity>>

    @Query("SELECT * FROM recurring_transactions WHERE deleted = 0 ORDER BY createdAt DESC")
    suspend fun getAll(): List<RecurringTransactionEntity>

    @Query("SELECT * FROM recurring_transactions WHERE id = :id AND deleted = 0")
    suspend fun getById(id: String): RecurringTransactionEntity?

    @Query("SELECT * FROM recurring_transactions WHERE id = :id")
    suspend fun getByIdRaw(id: String): RecurringTransactionEntity?

    @Upsert
    suspend fun upsert(entity: RecurringTransactionEntity)

    @Upsert
    suspend fun upsertAll(entities: List<RecurringTransactionEntity>)

    @Query("UPDATE recurring_transactions SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markStatusByIds(ids: List<String>, status: String)

    @Query("UPDATE recurring_transactions SET syncStatus = 'PENDING' WHERE syncStatus = 'SYNCING'")
    suspend fun resetSyncing()

    @Query("SELECT id FROM recurring_transactions WHERE syncStatus = 'SYNCED' AND deleted = 0")
    suspend fun getSyncedIds(): List<String>

    @Query("SELECT COUNT(*) FROM recurring_transactions WHERE syncStatus = 'CONFLICT' AND deleted = 0")
    fun observeConflictCount(): Flow<Int>

    @Query("DELETE FROM recurring_transactions WHERE id IN (:ids)")
    suspend fun hardDeleteAll(ids: List<String>)
}
