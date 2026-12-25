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
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.SavingsContribution
import com.fantrative.transactionflow.domain.model.SavingsGoal
import com.fantrative.transactionflow.domain.repository.SavingsGoalRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Repositori target tabungan berbasis Room (offline-first). */
@Singleton
class SavingsGoalRepositoryImpl @Inject constructor(
    private val db: TransactionFlowDatabase,
    private val transactionRepository: TransactionRepository,
    private val syncScheduler: SyncScheduler,
) : SavingsGoalRepository {

    private val dao = db.savingsGoalDao()
    private val contributionDao = db.savingsContributionDao()
    private val accountDao = db.accountDao()
    private val outboxDao = db.outboxDao()

    private fun now(): Long = System.currentTimeMillis()

    private fun queueGoal(id: String, op: String = SyncOps.UPSERT) = OutboxEntity(
        entityType = SyncEntityTypes.SAVINGS_GOAL, entityId = id, op = op, enqueuedAt = now(),
    )

    private fun queueContribution(id: String, op: String = SyncOps.UPSERT) = OutboxEntity(
        entityType = SyncEntityTypes.SAVINGS_CONTRIBUTION, entityId = id, op = op, enqueuedAt = now(),
    )

    override fun observeGoals(uid: String): Flow<List<SavingsGoal>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getGoals(uid: String): AppResult<List<SavingsGoal>> =
        appResult("Gagal memuat target tabungan.") { dao.getAll().map { it.toDomain() } }

    override suspend fun addGoal(uid: String, goal: SavingsGoal): AppResult<SavingsGoal> =
        appResult("Gagal menambah target tabungan.") {
            val timestamp = now()
            val ready = goal.copy(
                id = goal.id.ifBlank { UUID.randomUUID().toString() },
                ownerId = uid,
                createdAt = if (goal.createdAt == 0L) timestamp else goal.createdAt,
                updatedAt = timestamp,
            )
            db.withTransaction {
                dao.upsert(ready.toEntity(SyncStatus.PENDING))
                outboxDao.enqueue(queueGoal(ready.id))
            }
            syncScheduler.requestSync()
            ready
        }

    override suspend fun updateGoal(uid: String, goal: SavingsGoal): AppResult<Unit> =
        appResult("Gagal memperbarui target tabungan.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(goal.id)
                    ?: error("Target tabungan tidak ditemukan.")
                dao.upsert(
                    goal.copy(
                        ownerId = uid,
                        createdAt = existing.createdAt,
                        updatedAt = timestamp,
                    ).toEntity(SyncStatus.PENDING),
                )
                outboxDao.enqueue(queueGoal(goal.id))
            }
            syncScheduler.requestSync()
            Unit
        }

    override suspend fun deleteGoal(uid: String, goalId: String): AppResult<Unit> =
        appResult("Gagal menghapus target tabungan.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(goalId)
                    ?: return@withTransaction
                dao.upsert(existing.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                outboxDao.enqueue(queueGoal(goalId, SyncOps.DELETE))
            }
            syncScheduler.requestSync()
            Unit
        }

    override fun observeContributions(uid: String, goalId: String): Flow<List<SavingsContribution>> =
        contributionDao.observeByGoal(goalId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun addContribution(
        uid: String,
        goalId: String,
        amount: Long,
        note: String,
        alsoRecordTransfer: Boolean,
        transferToAccountId: String?,
    ): AppResult<Unit> = appResult("Gagal mencatat kontribusi tabungan.") {
        require(amount > 0) { "Nominal kontribusi harus lebih dari 0." }

        // Transfer nyata dicatat lebih dulu (transaksi ROOM atomik sendiri),
        // sama seperti perilaku sebelumnya.
        if (alsoRecordTransfer && transferToAccountId != null) {
            val accounts = accountDao.getAll()
            val sourceAccount = accounts.firstOrNull { it.name == Account.DEFAULT_BALANCE_NAME }
                ?: accounts.firstOrNull()
                ?: error("Tidak ada akun untuk mencatat transfer.")
            transactionRepository.addTransfer(
                uid = uid,
                fromAccountId = sourceAccount.id,
                toAccountId = transferToAccountId,
                amount = amount,
                date = LocalDate.now(),
                time = java.time.LocalTime.now(),
                note = note.ifBlank { "Kontribusi tabungan" },
            ).let { result ->
                if (result is AppResult.Failure) error(result.message)
            }
        }

        val timestamp = now()
        val contributionId = UUID.randomUUID().toString()
        db.withTransaction {
            contributionDao.upsert(
                SavingsContribution(
                    id = contributionId,
                    goalId = goalId,
                    amount = amount,
                    date = LocalDate.now(),
                    note = note,
                    createdAt = timestamp,
                ).toEntity(SyncStatus.PENDING),
            )
            val goal = dao.getByIdRaw(goalId)
            if (goal != null) {
                dao.upsert(
                    goal.copy(
                        savedAmount = goal.savedAmount + amount,
                        syncStatus = SyncStatus.PENDING,
                        updatedAt = timestamp,
                    ),
                )
            }
            outboxDao.enqueue(queueContribution(contributionId))
            outboxDao.enqueue(queueGoal(goalId))
        }
        syncScheduler.requestSync()
        Unit
    }
}
