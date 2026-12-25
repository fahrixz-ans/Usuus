package com.fantrative.transactionflow.data.repository

import androidx.room.withTransaction
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.local.EntityMappers.toDomain
import com.fantrative.transactionflow.data.local.EntityMappers.toEntity
import com.fantrative.transactionflow.data.local.OutboxEntity
import com.fantrative.transactionflow.data.local.SyncEntityTypes
import com.fantrative.transactionflow.data.local.SyncOps
import com.fantrative.transactionflow.data.local.SyncStatus
import com.fantrative.transactionflow.data.local.TransactionFlowDatabase
import com.fantrative.transactionflow.data.sync.SyncScheduler
import com.fantrative.transactionflow.domain.model.Budget
import com.fantrative.transactionflow.domain.model.BudgetAlertLevel
import com.fantrative.transactionflow.domain.model.BudgetPeriod
import com.fantrative.transactionflow.domain.repository.BudgetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Repositori anggaran berbasis Room (offline-first). */
@Singleton
class BudgetRepositoryImpl @Inject constructor(
    private val db: TransactionFlowDatabase,
    private val syncScheduler: SyncScheduler,
) : BudgetRepository {

    private val dao = db.budgetDao()
    private val outboxDao = db.outboxDao()

    private fun now(): Long = System.currentTimeMillis()

    private fun queue(entityId: String) = OutboxEntity(
        entityType = SyncEntityTypes.BUDGET,
        entityId = entityId,
        op = SyncOps.UPSERT,
        enqueuedAt = now(),
    )

    private fun queueDelete(entityId: String) = OutboxEntity(
        entityType = SyncEntityTypes.BUDGET,
        entityId = entityId,
        op = SyncOps.DELETE,
        enqueuedAt = now(),
    )

    override fun observeBudgets(uid: String): Flow<List<Budget>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getBudgets(uid: String): AppResult<List<Budget>> =
        appResult("Gagal memuat anggaran.") { dao.getAll().map { it.toDomain() } }

    override suspend fun addBudget(
        uid: String,
        name: String,
        period: BudgetPeriod,
        amountLimit: Long,
        categoryId: String?,
        categoryName: String,
    ): AppResult<Budget> = appResult("Gagal menambah anggaran.") {
        val timestamp = now()
        val budget = Budget(
            id = UUID.randomUUID().toString(),
            ownerId = uid,
            name = name,
            period = period,
            amountLimit = amountLimit,
            categoryId = categoryId,
            categoryName = categoryName,
            isActive = true,
            createdAt = timestamp,
            updatedAt = timestamp,
        )
        db.withTransaction {
            dao.upsert(budget.toEntity(SyncStatus.PENDING))
            outboxDao.enqueue(queue(budget.id))
        }
        syncScheduler.requestSync()
        budget
    }

    override suspend fun updateBudget(uid: String, budget: Budget): AppResult<Unit> =
        appResult("Gagal memperbarui anggaran.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(budget.id)
                    ?: error("Anggaran tidak ditemukan.")
                dao.upsert(
                    budget.copy(
                        ownerId = uid,
                        createdAt = existing.createdAt,
                        updatedAt = timestamp,
                    ).toEntity(SyncStatus.PENDING),
                )
                outboxDao.enqueue(queue(budget.id))
            }
            syncScheduler.requestSync()
            Unit
        }

    override suspend fun markAlerted(
        uid: String,
        budgetId: String,
        periodKey: String,
        level: BudgetAlertLevel,
    ): AppResult<Unit> = appResult("Gagal menandai peringatan anggaran.") {
        val timestamp = now()
        db.withTransaction {
            val existing = dao.getByIdRaw(budgetId)
                ?: error("Anggaran tidak ditemukan.")
            dao.upsert(
                existing.copy(
                    lastAlertPeriodKey = periodKey,
                    lastAlertLevel = level.name,
                    syncStatus = SyncStatus.PENDING,
                    updatedAt = timestamp,
                ),
            )
            outboxDao.enqueue(queue(budgetId))
        }
        syncScheduler.requestSync()
        Unit
    }

    override suspend fun deleteBudget(uid: String, budgetId: String): AppResult<Unit> =
        appResult("Gagal menghapus anggaran.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(budgetId)
                    ?: return@withTransaction
                dao.upsert(existing.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                outboxDao.enqueue(queueDelete(budgetId))
            }
            syncScheduler.requestSync()
            Unit
        }
}
