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
import com.fantrative.transactionflow.domain.model.Bill
import com.fantrative.transactionflow.domain.model.EntrySource
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.repository.BillRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Repositori tagihan berbasis Room (offline-first). */
@Singleton
class BillRepositoryImpl @Inject constructor(
    private val db: TransactionFlowDatabase,
    private val syncScheduler: SyncScheduler,
) : BillRepository {

    private val dao = db.billDao()
    private val accountDao = db.accountDao()
    private val transactionDao = db.transactionDao()
    private val outboxDao = db.outboxDao()

    private fun now(): Long = System.currentTimeMillis()

    private fun queue(id: String, op: String = SyncOps.UPSERT) =
        OutboxEntity(entityType = SyncEntityTypes.BILL, entityId = id, op = op, enqueuedAt = now())

    override fun observeBills(uid: String): Flow<List<Bill>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getBills(uid: String): AppResult<List<Bill>> =
        appResult("Gagal memuat tagihan.") { dao.getAll().map { it.toDomain() } }

    override suspend fun addBill(uid: String, bill: Bill): AppResult<Bill> =
        appResult("Gagal menambah tagihan.") {
            val timestamp = now()
            val ready = bill.copy(
                id = bill.id.ifBlank { UUID.randomUUID().toString() },
                ownerId = uid,
                createdAt = if (bill.createdAt == 0L) timestamp else bill.createdAt,
                updatedAt = timestamp,
            )
            db.withTransaction {
                dao.upsert(ready.toEntity(SyncStatus.PENDING))
                outboxDao.enqueue(queue(ready.id))
            }
            syncScheduler.requestSync()
            ready
        }

    override suspend fun updateBill(uid: String, bill: Bill): AppResult<Unit> =
        appResult("Gagal memperbarui tagihan.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(bill.id) ?: error("Tagihan tidak ditemukan.")
                dao.upsert(
                    bill.copy(
                        ownerId = uid,
                        createdAt = existing.createdAt,
                        updatedAt = timestamp,
                    ).toEntity(SyncStatus.PENDING),
                )
                outboxDao.enqueue(queue(bill.id))
            }
            syncScheduler.requestSync()
            Unit
        }

    override suspend fun deleteBill(uid: String, billId: String): AppResult<Unit> =
        appResult("Gagal menghapus tagihan.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(billId) ?: return@withTransaction
                dao.upsert(existing.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                outboxDao.enqueue(queue(billId, SyncOps.DELETE))
            }
            syncScheduler.requestSync()
            Unit
        }

    override suspend fun markPaid(
        uid: String,
        billId: String,
        alsoRecordExpense: Boolean,
        accountId: String?,
        categoryId: String?,
    ): AppResult<Unit> = appResult("Gagal menandai tagihan lunas.") {
        val timestamp = now()
        val today = LocalDate.now()
        val periodKey = "${today.year}-%02d".format(today.monthValue)

        db.withTransaction {
            val bill = dao.getByIdRaw(billId) ?: error("Tagihan tidak ditemukan.")

            if (alsoRecordExpense) {
                val resolvedAccountId = accountId
                    ?: bill.autoAccountId.takeIf { it.isNotBlank() }
                    ?: accountDao.getAll().firstOrNull()?.id
                    ?: error("Tidak ada akun untuk mencatat pengeluaran.")
                val account = accountDao.getById(resolvedAccountId)
                    ?: error("Akun tidak ditemukan.")
                val txId = UUID.randomUUID().toString()
                val expense = Transaction(
                    id = txId,
                    ownerId = uid,
                    type = TransactionType.EXPENSE,
                    amount = bill.amount,
                    categoryId = categoryId ?: bill.autoCategoryId,
                    categoryName = "Tagihan",
                    name = bill.name,
                    accountId = resolvedAccountId,
                    accountName = account.name,
                    date = today,
                    time = LocalTime.now(),
                    note = "Pembayaran tagihan ${bill.name}",
                    source = EntrySource.MANUAL,
                    createdAt = timestamp,
                    updatedAt = timestamp,
                )
                transactionDao.upsert(expense.toEntity(SyncStatus.PENDING))
                accountDao.adjustBalance(resolvedAccountId, BalanceEngine.deltaForAccount(expense, resolvedAccountId))
                outboxDao.enqueue(OutboxEntity(entityType = SyncEntityTypes.TRANSACTION, entityId = txId, op = SyncOps.UPSERT, enqueuedAt = now()))
                outboxDao.enqueue(OutboxEntity(entityType = SyncEntityTypes.ACCOUNT, entityId = resolvedAccountId, op = SyncOps.UPSERT, enqueuedAt = now()))
            }

            dao.upsert(
                bill.copy(
                    lastPaidPeriod = periodKey,
                    syncStatus = SyncStatus.PENDING,
                    updatedAt = timestamp,
                ),
            )
            outboxDao.enqueue(queue(billId))
        }
        syncScheduler.requestSync()
        Unit
    }
}
