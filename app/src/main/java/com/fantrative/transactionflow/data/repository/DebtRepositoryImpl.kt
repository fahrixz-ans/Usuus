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
import com.fantrative.transactionflow.domain.model.Debt
import com.fantrative.transactionflow.domain.model.DebtPayment
import com.fantrative.transactionflow.domain.model.DebtStatus
import com.fantrative.transactionflow.domain.model.EntrySource
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.repository.DebtRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Repositori utang berbasis Room (offline-first). */
@Singleton
class DebtRepositoryImpl @Inject constructor(
    private val db: TransactionFlowDatabase,
    private val syncScheduler: SyncScheduler,
) : DebtRepository {

    private val dao = db.debtDao()
    private val paymentDao = db.debtPaymentDao()
    private val accountDao = db.accountDao()
    private val transactionDao = db.transactionDao()
    private val outboxDao = db.outboxDao()

    private fun now(): Long = System.currentTimeMillis()

    private fun queueDebt(id: String, op: String = SyncOps.UPSERT) =
        OutboxEntity(entityType = SyncEntityTypes.DEBT, entityId = id, op = op, enqueuedAt = now())

    private fun queuePayment(id: String, op: String = SyncOps.UPSERT) =
        OutboxEntity(entityType = SyncEntityTypes.DEBT_PAYMENT, entityId = id, op = op, enqueuedAt = now())

    override fun observeDebts(uid: String): Flow<List<Debt>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getDebts(uid: String): AppResult<List<Debt>> =
        appResult("Gagal memuat utang.") { dao.getAll().map { it.toDomain() } }

    override suspend fun addDebt(uid: String, debt: Debt): AppResult<Debt> =
        appResult("Gagal menambah utang.") {
            val timestamp = now()
            val ready = debt.copy(
                id = debt.id.ifBlank { UUID.randomUUID().toString() },
                ownerId = uid,
                amountRemaining = debt.amountOriginal.coerceAtLeast(0L),
                status = if (debt.amountOriginal <= 0) DebtStatus.PAID else DebtStatus.ACTIVE,
                createdAt = if (debt.createdAt == 0L) timestamp else debt.createdAt,
                updatedAt = timestamp,
            )
            db.withTransaction {
                dao.upsert(ready.toEntity(SyncStatus.PENDING))
                outboxDao.enqueue(queueDebt(ready.id))
            }
            syncScheduler.requestSync()
            ready
        }

    override suspend fun updateDebt(uid: String, debt: Debt): AppResult<Unit> =
        appResult("Gagal memperbarui utang.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(debt.id) ?: error("Utang tidak ditemukan.")
                dao.upsert(
                    debt.copy(
                        ownerId = uid,
                        createdAt = existing.createdAt,
                        updatedAt = timestamp,
                    ).toEntity(SyncStatus.PENDING),
                )
                outboxDao.enqueue(queueDebt(debt.id))
            }
            syncScheduler.requestSync()
            Unit
        }

    override suspend fun deleteDebt(uid: String, debtId: String): AppResult<Unit> =
        appResult("Gagal menghapus utang.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(debtId) ?: return@withTransaction
                dao.upsert(existing.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                outboxDao.enqueue(queueDebt(debtId, SyncOps.DELETE))
            }
            syncScheduler.requestSync()
            Unit
        }

    override fun observePayments(uid: String, debtId: String): Flow<List<DebtPayment>> =
        paymentDao.observeByDebt(debtId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun addPayment(
        uid: String,
        debtId: String,
        amount: Long,
        note: String,
        alsoRecordExpense: Boolean,
        expenseAccountId: String?,
        expenseCategoryId: String?,
    ): AppResult<Unit> = appResult("Gagal mencatat pembayaran utang.") {
        require(amount > 0) { "Nominal pembayaran harus lebih dari 0." }
        val timestamp = now()
        val paymentId = UUID.randomUUID().toString()

        db.withTransaction {
            val debt = dao.getByIdRaw(debtId) ?: error("Utang tidak ditemukan.")

            // Opsional: transaksi pengeluaran nyata + saldo akun — satu batch
            // atomik dengan pembayaran (tanpa penghitungan ganda).
            var linkedTransactionId = ""
            if (alsoRecordExpense) {
                val accountId = expenseAccountId
                    ?: accountDao.getAll().firstOrNull()?.id
                    ?: error("Tidak ada akun untuk mencatat pengeluaran.")
                val account = accountDao.getById(accountId)
                    ?: error("Akun tidak ditemukan.")
                val txId = UUID.randomUUID().toString()
                val expense = Transaction(
                    id = txId,
                    ownerId = uid,
                    type = TransactionType.EXPENSE,
                    amount = amount,
                    categoryId = expenseCategoryId.orEmpty(),
                    categoryName = "Pembayaran Utang",
                    name = "Pembayaran Utang",
                    accountId = accountId,
                    accountName = account.name,
                    date = LocalDate.now(),
                    time = LocalTime.now(),
                    note = note,
                    source = EntrySource.MANUAL,
                    createdAt = timestamp,
                    updatedAt = timestamp,
                )
                transactionDao.upsert(expense.toEntity(SyncStatus.PENDING))
                accountDao.adjustBalance(accountId, BalanceEngine.deltaForAccount(expense, accountId))
                outboxDao.enqueue(
                    OutboxEntity(entityType = SyncEntityTypes.TRANSACTION, entityId = txId, op = SyncOps.UPSERT, enqueuedAt = now()),
                )
                outboxDao.enqueue(
                    OutboxEntity(entityType = SyncEntityTypes.ACCOUNT, entityId = accountId, op = SyncOps.UPSERT, enqueuedAt = now()),
                )
                linkedTransactionId = txId
            }

            paymentDao.upsert(
                DebtPayment(
                    id = paymentId,
                    debtId = debtId,
                    amount = amount,
                    date = LocalDate.now(),
                    note = note,
                    linkedTransactionId = linkedTransactionId,
                    createdAt = timestamp,
                ).toEntity(SyncStatus.PENDING),
            )
            val remaining = (debt.amountRemaining - amount).coerceAtLeast(0L)
            dao.upsert(
                debt.copy(
                    amountRemaining = remaining,
                    status = if (remaining == 0L) DebtStatus.PAID.name else debt.status,
                    syncStatus = SyncStatus.PENDING,
                    updatedAt = timestamp,
                ),
            )
            outboxDao.enqueue(queuePayment(paymentId))
            outboxDao.enqueue(queueDebt(debtId))
        }
        syncScheduler.requestSync()
        Unit
    }
}
