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
import com.fantrative.transactionflow.domain.model.Receivable
import com.fantrative.transactionflow.domain.model.ReceivablePayment
import com.fantrative.transactionflow.domain.model.ReceivableStatus
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.repository.ReceivableRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Repositori piutang berbasis Room (offline-first). */
@Singleton
class ReceivableRepositoryImpl @Inject constructor(
    private val db: TransactionFlowDatabase,
    private val syncScheduler: SyncScheduler,
) : ReceivableRepository {

    private val dao = db.receivableDao()
    private val paymentDao = db.receivablePaymentDao()
    private val accountDao = db.accountDao()
    private val transactionDao = db.transactionDao()
    private val outboxDao = db.outboxDao()

    private fun now(): Long = System.currentTimeMillis()

    private fun queueReceivable(id: String, op: String = SyncOps.UPSERT) =
        OutboxEntity(entityType = SyncEntityTypes.RECEIVABLE, entityId = id, op = op, enqueuedAt = now())

    private fun queuePayment(id: String, op: String = SyncOps.UPSERT) =
        OutboxEntity(entityType = SyncEntityTypes.RECEIVABLE_PAYMENT, entityId = id, op = op, enqueuedAt = now())

    override fun observeReceivables(uid: String): Flow<List<Receivable>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getReceivables(uid: String): AppResult<List<Receivable>> =
        appResult("Gagal memuat piutang.") { dao.getAll().map { it.toDomain() } }

    override suspend fun addReceivable(uid: String, receivable: Receivable): AppResult<Receivable> =
        appResult("Gagal menambah piutang.") {
            val timestamp = now()
            val ready = receivable.copy(
                id = receivable.id.ifBlank { UUID.randomUUID().toString() },
                ownerId = uid,
                amountRemaining = receivable.amountOriginal.coerceAtLeast(0L),
                status = if (receivable.amountOriginal <= 0) ReceivableStatus.PAID else ReceivableStatus.ACTIVE,
                createdAt = if (receivable.createdAt == 0L) timestamp else receivable.createdAt,
                updatedAt = timestamp,
            )
            db.withTransaction {
                dao.upsert(ready.toEntity(SyncStatus.PENDING))
                outboxDao.enqueue(queueReceivable(ready.id))
            }
            syncScheduler.requestSync()
            ready
        }

    override suspend fun updateReceivable(uid: String, receivable: Receivable): AppResult<Unit> =
        appResult("Gagal memperbarui piutang.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(receivable.id) ?: error("Piutang tidak ditemukan.")
                dao.upsert(
                    receivable.copy(
                        ownerId = uid,
                        createdAt = existing.createdAt,
                        updatedAt = timestamp,
                    ).toEntity(SyncStatus.PENDING),
                )
                outboxDao.enqueue(queueReceivable(receivable.id))
            }
            syncScheduler.requestSync()
            Unit
        }

    override suspend fun deleteReceivable(uid: String, receivableId: String): AppResult<Unit> =
        appResult("Gagal menghapus piutang.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(receivableId) ?: return@withTransaction
                dao.upsert(existing.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                outboxDao.enqueue(queueReceivable(receivableId, SyncOps.DELETE))
            }
            syncScheduler.requestSync()
            Unit
        }

    override fun observePayments(uid: String, receivableId: String): Flow<List<ReceivablePayment>> =
        paymentDao.observeByReceivable(receivableId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun addPayment(
        uid: String,
        receivableId: String,
        amount: Long,
        note: String,
        alsoRecordIncome: Boolean,
        incomeAccountId: String?,
        incomeCategoryId: String?,
    ): AppResult<Unit> = appResult("Gagal mencatat penerimaan piutang.") {
        require(amount > 0) { "Nominal pembayaran harus lebih dari 0." }
        val timestamp = now()
        val paymentId = UUID.randomUUID().toString()

        db.withTransaction {
            val receivable = dao.getByIdRaw(receivableId) ?: error("Piutang tidak ditemukan.")

            // Opsional: transaksi pemasukan nyata + saldo akun dalam batch atomik
            // yang sama dengan pembayaran.
            var linkedTransactionId = ""
            if (alsoRecordIncome) {
                val accountId = incomeAccountId
                    ?: accountDao.getAll().firstOrNull()?.id
                    ?: error("Tidak ada akun untuk mencatat pemasukan.")
                val account = accountDao.getById(accountId)
                    ?: error("Akun tidak ditemukan.")
                val txId = UUID.randomUUID().toString()
                val income = Transaction(
                    id = txId,
                    ownerId = uid,
                    type = TransactionType.INCOME,
                    amount = amount,
                    categoryId = incomeCategoryId.orEmpty(),
                    categoryName = "Penerimaan Piutang",
                    name = "Penerimaan Piutang",
                    accountId = accountId,
                    accountName = account.name,
                    date = LocalDate.now(),
                    time = LocalTime.now(),
                    note = note,
                    source = EntrySource.MANUAL,
                    createdAt = timestamp,
                    updatedAt = timestamp,
                )
                transactionDao.upsert(income.toEntity(SyncStatus.PENDING))
                accountDao.adjustBalance(accountId, BalanceEngine.deltaForAccount(income, accountId))
                outboxDao.enqueue(
                    OutboxEntity(entityType = SyncEntityTypes.TRANSACTION, entityId = txId, op = SyncOps.UPSERT, enqueuedAt = now()),
                )
                outboxDao.enqueue(
                    OutboxEntity(entityType = SyncEntityTypes.ACCOUNT, entityId = accountId, op = SyncOps.UPSERT, enqueuedAt = now()),
                )
                linkedTransactionId = txId
            }

            paymentDao.upsert(
                ReceivablePayment(
                    id = paymentId,
                    receivableId = receivableId,
                    amount = amount,
                    date = LocalDate.now(),
                    note = note,
                    linkedTransactionId = linkedTransactionId,
                    createdAt = timestamp,
                ).toEntity(SyncStatus.PENDING),
            )
            val remaining = (receivable.amountRemaining - amount).coerceAtLeast(0L)
            dao.upsert(
                receivable.copy(
                    amountRemaining = remaining,
                    status = if (remaining == 0L) ReceivableStatus.PAID.name else receivable.status,
                    syncStatus = SyncStatus.PENDING,
                    updatedAt = timestamp,
                ),
            )
            outboxDao.enqueue(queuePayment(paymentId))
            outboxDao.enqueue(queueReceivable(receivableId))
        }
        syncScheduler.requestSync()
        Unit
    }
}
