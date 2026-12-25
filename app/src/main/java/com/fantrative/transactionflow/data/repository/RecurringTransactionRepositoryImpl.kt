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
import com.fantrative.transactionflow.domain.engine.BalanceEngine
import com.fantrative.transactionflow.domain.model.EntrySource
import com.fantrative.transactionflow.domain.model.RecurringTransaction
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.repository.RecurringTransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Repositori transaksi berulang berbasis Room (offline-first). */
@Singleton
class RecurringTransactionRepositoryImpl @Inject constructor(
    private val db: TransactionFlowDatabase,
    private val syncScheduler: SyncScheduler,
) : RecurringTransactionRepository {

    private val dao = db.recurringDao()
    private val accountDao = db.accountDao()
    private val transactionDao = db.transactionDao()
    private val outboxDao = db.outboxDao()

    private fun now(): Long = System.currentTimeMillis()

    private fun queue(id: String, op: String = SyncOps.UPSERT) =
        OutboxEntity(entityType = SyncEntityTypes.RECURRING, entityId = id, op = op, enqueuedAt = now())

    override fun observeRecurring(uid: String): Flow<List<RecurringTransaction>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getRecurring(uid: String): AppResult<List<RecurringTransaction>> =
        appResult("Gagal memuat transaksi berulang.") { dao.getAll().map { it.toDomain() } }

    override suspend fun addRecurring(
        uid: String,
        recurring: RecurringTransaction,
    ): AppResult<RecurringTransaction> = appResult("Gagal menambah transaksi berulang.") {
        require(recurring.type != TransactionType.TRANSFER) {
            "Transaksi berulang harus INCOME atau EXPENSE."
        }
        val timestamp = now()
        val ready = recurring.copy(
            id = recurring.id.ifBlank { UUID.randomUUID().toString() },
            ownerId = uid,
            createdAt = if (recurring.createdAt == 0L) timestamp else recurring.createdAt,
            updatedAt = timestamp,
        )
        db.withTransaction {
            dao.upsert(ready.toEntity(SyncStatus.PENDING))
            outboxDao.enqueue(queue(ready.id))
        }
        syncScheduler.requestSync()
        ready
    }

    override suspend fun updateRecurring(
        uid: String,
        recurring: RecurringTransaction,
    ): AppResult<Unit> = appResult("Gagal memperbarui transaksi berulang.") {
        val timestamp = now()
        db.withTransaction {
            val existing = dao.getByIdRaw(recurring.id)
                ?: error("Transaksi berulang tidak ditemukan.")
            dao.upsert(
                recurring.copy(
                    ownerId = uid,
                    createdAt = existing.createdAt,
                    updatedAt = timestamp,
                ).toEntity(SyncStatus.PENDING),
            )
            outboxDao.enqueue(queue(recurring.id))
        }
        syncScheduler.requestSync()
        Unit
    }

    override suspend fun deleteRecurring(uid: String, recurringId: String): AppResult<Unit> =
        appResult("Gagal menghapus transaksi berulang.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(recurringId) ?: return@withTransaction
                dao.upsert(existing.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                outboxDao.enqueue(queue(recurringId, SyncOps.DELETE))
            }
            syncScheduler.requestSync()
            Unit
        }

    override suspend fun realizeRecurring(
        uid: String,
        recurringId: String,
    ): AppResult<Transaction> = appResult("Gagal merealisasikan transaksi berulang.") {
        val timestamp = now()
        var realized: Transaction? = null
        db.withTransaction {
            val existing = dao.getByIdRaw(recurringId)
                ?: error("Transaksi berulang tidak ditemukan.")
            val template = existing.toDomain()
            require(template.type != TransactionType.TRANSFER) {
                "Transaksi berulang bertipe transfer tidak dapat direalisasikan."
            }
            val account = accountDao.getById(template.accountId)
            val txId = UUID.randomUUID().toString()
            val transaction = Transaction(
                id = txId,
                ownerId = uid,
                type = template.type,
                amount = template.amount,
                categoryId = template.categoryId,
                categoryName = template.categoryName,
                name = template.name,
                accountId = template.accountId,
                accountName = account?.name ?: template.accountName,
                date = template.nextRunDate,
                time = LocalTime.now(),
                note = template.note,
                source = EntrySource.RECURRING,
                createdAt = timestamp,
                updatedAt = timestamp,
            )
            transactionDao.upsert(transaction.toEntity(SyncStatus.PENDING))
            if (account != null) {
                accountDao.adjustBalance(
                    transaction.accountId,
                    BalanceEngine.deltaForAccount(transaction, transaction.accountId),
                )
                outboxDao.enqueue(
                    OutboxEntity(entityType = SyncEntityTypes.ACCOUNT, entityId = transaction.accountId, op = SyncOps.UPSERT, enqueuedAt = now()),
                )
            }
            dao.upsert(
                existing.copy(
                    nextRunDateIso = template.nextDateAfter(template.nextRunDate).toString(),
                    lastRunDateIso = template.nextRunDate.toString(),
                    syncStatus = SyncStatus.PENDING,
                    updatedAt = timestamp,
                ),
            )
            outboxDao.enqueue(OutboxEntity(entityType = SyncEntityTypes.TRANSACTION, entityId = txId, op = SyncOps.UPSERT, enqueuedAt = now()))
            outboxDao.enqueue(queue(recurringId))
            realized = transaction
        }
        syncScheduler.requestSync()
        realized ?: error("Transaksi gagal dibuat.")
    }

    override suspend fun skipOnce(uid: String, recurringId: String): AppResult<Unit> =
        appResult("Gagal melewati siklus transaksi berulang.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(recurringId)
                    ?: error("Transaksi berulang tidak ditemukan.")
                val template = existing.toDomain()
                dao.upsert(
                    existing.copy(
                        nextRunDateIso = template.nextDateAfter(template.nextRunDate).toString(),
                        syncStatus = SyncStatus.PENDING,
                        updatedAt = timestamp,
                    ),
                )
                outboxDao.enqueue(queue(recurringId))
            }
            syncScheduler.requestSync()
            Unit
        }
}
