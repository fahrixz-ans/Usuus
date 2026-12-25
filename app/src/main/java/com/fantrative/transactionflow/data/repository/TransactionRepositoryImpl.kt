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
import com.fantrative.transactionflow.data.local.TransferEntity
import com.fantrative.transactionflow.data.sync.SyncScheduler
import com.fantrative.transactionflow.domain.engine.BalanceEngine
import com.fantrative.transactionflow.domain.engine.DuplicateDetector
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionFilter
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.model.TransferDirection
import com.fantrative.transactionflow.domain.repository.PageCursor
import com.fantrative.transactionflow.domain.repository.TransactionPage
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repositori transaksi BERBASIS ROOM (offline-first). Setiap penulisan:
 * 1. simpan ke Room + perbarui saldo akun cache + daftarkan outbox —
 *    SEMUANYA dalam satu transaksi database atomik;
 * 2. jadwalkan sinkronisasi WorkManager (tidak memblokir UI).
 * Tidak ada operasi tulis yang bergantung pada koneksi internet.
 */
@Singleton
class TransactionRepositoryImpl @Inject constructor(
    private val db: TransactionFlowDatabase,
    private val syncScheduler: SyncScheduler,
) : TransactionRepository {

    private val dao = db.transactionDao()
    private val accountDao = db.accountDao()
    private val transferDao = db.transferDao()
    private val outboxDao = db.outboxDao()

    private fun now(): Long = System.currentTimeMillis()

    private fun queueUpsert(entityType: String, entityId: String) =
        OutboxEntity(entityType = entityType, entityId = entityId, op = SyncOps.UPSERT, enqueuedAt = now())

    private fun queueDelete(entityType: String, entityId: String) =
        OutboxEntity(entityType = entityType, entityId = entityId, op = SyncOps.DELETE, enqueuedAt = now())

    // ------------------------------------------------------------------ baca

    override fun observeRecentTransactions(uid: String, limit: Long): Flow<List<Transaction>> =
        dao.observeRecent(limit.toInt()).map { rows -> rows.map { it.toDomain() } }

    override fun observeTransactionsOnDate(uid: String, date: LocalDate): Flow<List<Transaction>> =
        dao.observeOnDate(date.toString()).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getTransactionsBetween(
        uid: String,
        from: LocalDate,
        to: LocalDate,
    ): AppResult<List<Transaction>> = appResult("Gagal memuat transaksi.") {
        dao.getBetween(from.toString(), to.toString()).map { it.toDomain() }
    }

    override suspend fun getTransaction(uid: String, transactionId: String): AppResult<Transaction?> =
        appResult("Gagal memuat transaksi.") { dao.getById(transactionId)?.toDomain() }

    override suspend fun findTransferCounterpart(uid: String, tx: Transaction): AppResult<Transaction?> =
        appResult("Gagal memuat pasangan transfer.") {
            dao.findCounterpart(tx.transferId, tx.id)?.toDomain()
        }

    override suspend fun loadPage(
        uid: String,
        filter: TransactionFilter,
        cursor: PageCursor?,
        limit: Int,
    ): AppResult<TransactionPage> = appResult("Gagal memuat riwayat transaksi.") {
        val needsLocalFilter =
            filter.query.isNotBlank() || filter.minAmount != null || filter.maxAmount != null

        if (!needsLocalFilter) {
            val rows = if (filter.sortNewestFirst) {
                dao.pageFilteredNewest(
                    cursorDate = cursor?.dateIso,
                    cursorCreatedAt = cursor?.createdAt ?: 0L,
                    accountId = filter.accountId,
                    categoryId = filter.categoryId,
                    type = filter.type?.name,
                    dateFrom = filter.dateFrom?.toString(),
                    dateTo = filter.dateTo?.toString(),
                    limit = limit + 1,
                )
            } else {
                dao.pageFilteredOldest(
                    cursorDate = cursor?.dateIso,
                    cursorCreatedAt = cursor?.createdAt ?: 0L,
                    accountId = filter.accountId,
                    categoryId = filter.categoryId,
                    type = filter.type?.name,
                    dateFrom = filter.dateFrom?.toString(),
                    dateTo = filter.dateTo?.toString(),
                    limit = limit + 1,
                )
            }
            val items = rows.take(limit).map { it.toDomain() }
            val nextCursor = if (rows.size > limit) {
                val last = rows[limit - 1]
                PageCursor(last.dateIso, last.createdAt)
            } else null
            TransactionPage(items, nextCursor)
        } else {
            // Pencarian teks & nominal disaring lokal — ambil bertahap dari Room.
            val collected = mutableListOf<Transaction>()
            var pages = 0
            var exhausted = false
            var cursorDate: String? = cursor?.dateIso
            var cursorCreatedAt: Long = cursor?.createdAt ?: 0L
            var lastRaw: com.fantrative.transactionflow.data.local.TransactionEntity? = null
            while (collected.size <= limit && pages < 40 && !exhausted) {
                val rows = if (filter.sortNewestFirst) {
                    dao.pageFilteredNewest(
                        cursorDate = cursorDate,
                        cursorCreatedAt = cursorCreatedAt,
                        accountId = filter.accountId,
                        categoryId = filter.categoryId,
                        type = filter.type?.name,
                        dateFrom = filter.dateFrom?.toString(),
                        dateTo = filter.dateTo?.toString(),
                        limit = 100,
                    )
                } else {
                    dao.pageFilteredOldest(
                        cursorDate = cursorDate,
                        cursorCreatedAt = cursorCreatedAt,
                        accountId = filter.accountId,
                        categoryId = filter.categoryId,
                        type = filter.type?.name,
                        dateFrom = filter.dateFrom?.toString(),
                        dateTo = filter.dateTo?.toString(),
                        limit = 100,
                    )
                }
                if (rows.isEmpty()) break
                collected += rows.map { it.toDomain() }.filter { filter.matches(it) }
                lastRaw = rows.last()
                cursorDate = lastRaw.dateIso
                cursorCreatedAt = lastRaw.createdAt
                if (rows.size < 100) exhausted = true
                pages++
            }
            val nextCursor = if (!exhausted && lastRaw != null) {
                PageCursor(lastRaw.dateIso, lastRaw.createdAt)
            } else null
            TransactionPage(collected.take(limit), nextCursor)
        }
    }

    // ------------------------------------------------------------------ tulis

    override suspend fun addTransaction(uid: String, tx: Transaction): AppResult<Transaction> =
        appResult("Gagal menyimpan transaksi.") {
            require(tx.type != TransactionType.TRANSFER) {
                "Transfer harus dicatat melalui addTransfer."
            }
            val timestamp = now()
            val id = tx.id.ifBlank { UUID.randomUUID().toString() }
            val ready = tx.copy(
                id = id,
                ownerId = uid,
                createdAt = if (tx.createdAt == 0L) timestamp else tx.createdAt,
                updatedAt = timestamp,
            )
            db.withTransaction {
                dao.upsert(ready.toEntity(SyncStatus.PENDING))
                accountDao.adjustBalance(
                    ready.accountId,
                    BalanceEngine.deltaForAccount(ready, ready.accountId),
                )
                outboxDao.enqueue(queueUpsert(SyncEntityTypes.TRANSACTION, id))
            }
            syncScheduler.requestSync()
            ready
        }

    override suspend fun updateTransaction(
        uid: String,
        old: Transaction,
        new: Transaction,
    ): AppResult<Unit> = appResult("Gagal memperbarui transaksi.") {
        require(new.type != TransactionType.TRANSFER) {
            "Transaksi transfer tidak dapat diubah menjadi jenis lain."
        }
        val timestamp = now()
        val existing = dao.getByIdRaw(old.id)
        val updated = new.copy(
            id = old.id,
            ownerId = uid,
            createdAt = existing?.createdAt ?: old.createdAt,
            updatedAt = timestamp,
        )
        db.withTransaction {
            dao.upsert(updated.toEntity(SyncStatus.PENDING))
            val affected = buildSet {
                add(old.accountId); add(new.accountId)
                if (old.counterAccountId.isNotBlank()) add(old.counterAccountId)
                if (new.counterAccountId.isNotBlank()) add(new.counterAccountId)
            }
            for (accountId in affected) {
                val oldDelta = BalanceEngine.deltaForAccount(old, accountId)
                val newDelta = BalanceEngine.deltaForAccount(updated, accountId)
                if (oldDelta != newDelta) {
                    accountDao.adjustBalance(accountId, newDelta - oldDelta)
                    outboxDao.enqueue(queueUpsert(SyncEntityTypes.ACCOUNT, accountId))
                }
            }
            outboxDao.enqueue(queueUpsert(SyncEntityTypes.TRANSACTION, old.id))
        }
        syncScheduler.requestSync()
        Unit
    }

    override suspend fun deleteTransaction(uid: String, tx: Transaction): AppResult<Unit> =
        appResult("Gagal menghapus transaksi.") {
            require(tx.type != TransactionType.TRANSFER) {
                "Transfer harus dihapus melalui deleteTransfer."
            }
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(tx.id) ?: return@withTransaction
                dao.upsert(
                    existing.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp),
                )
                accountDao.adjustBalance(
                    tx.accountId,
                    -BalanceEngine.deltaForAccount(tx, tx.accountId),
                )
                outboxDao.enqueue(queueUpsert(SyncEntityTypes.ACCOUNT, tx.accountId))
                outboxDao.enqueue(queueDelete(SyncEntityTypes.TRANSACTION, tx.id))
            }
            syncScheduler.requestSync()
            Unit
        }

    override suspend fun addTransfer(
        uid: String,
        fromAccountId: String,
        toAccountId: String,
        amount: Long,
        date: LocalDate,
        time: LocalTime,
        note: String,
    ): AppResult<Pair<Transaction, Transaction>> = appResult("Gagal menyimpan transfer.") {
        require(amount > 0) { "Nominal transfer harus lebih dari 0." }
        require(fromAccountId != toAccountId) { "Akun asal dan tujuan tidak boleh sama." }
        val fromAccount = accountDao.getById(fromAccountId)
            ?: error("Akun asal tidak ditemukan.")
        val toAccount = accountDao.getById(toAccountId)
            ?: error("Akun tujuan tidak ditemukan.")

        val timestamp = now()
        val transferId = UUID.randomUUID().toString()
        val outId = UUID.randomUUID().toString()
        val inId = UUID.randomUUID().toString()
        val outTx = Transaction(
            id = outId, ownerId = uid, type = TransactionType.TRANSFER,
            direction = TransferDirection.OUT, amount = amount,
            accountId = fromAccountId, accountName = fromAccount.name,
            counterAccountId = toAccountId, counterAccountName = toAccount.name,
            transferId = transferId, date = date, time = time, note = note,
            createdAt = timestamp, updatedAt = timestamp,
        )
        val inTx = Transaction(
            id = inId, ownerId = uid, type = TransactionType.TRANSFER,
            direction = TransferDirection.IN, amount = amount,
            accountId = toAccountId, accountName = toAccount.name,
            counterAccountId = fromAccountId, counterAccountName = fromAccount.name,
            transferId = transferId, date = date, time = time, note = note,
            createdAt = timestamp, updatedAt = timestamp,
        )
        db.withTransaction {
            dao.upsert(outTx.toEntity(SyncStatus.PENDING))
            dao.upsert(inTx.toEntity(SyncStatus.PENDING))
            transferDao.upsert(
                TransferEntity(
                    transferId = transferId,
                    fromAccountId = fromAccountId,
                    fromAccountName = fromAccount.name,
                    toAccountId = toAccountId,
                    toAccountName = toAccount.name,
                    amount = amount,
                    dateIso = date.toString(),
                    outTransactionId = outId,
                    inTransactionId = inId,
                    note = note,
                    createdAt = timestamp,
                    updatedAt = timestamp,
                    syncStatus = SyncStatus.PENDING,
                ),
            )
            accountDao.adjustBalance(fromAccountId, -amount)
            accountDao.adjustBalance(toAccountId, amount)
            outboxDao.enqueue(queueUpsert(SyncEntityTypes.TRANSACTION, outId))
            outboxDao.enqueue(queueUpsert(SyncEntityTypes.TRANSACTION, inId))
            outboxDao.enqueue(queueUpsert(SyncEntityTypes.TRANSFER, transferId))
            outboxDao.enqueue(queueUpsert(SyncEntityTypes.ACCOUNT, fromAccountId))
            outboxDao.enqueue(queueUpsert(SyncEntityTypes.ACCOUNT, toAccountId))
        }
        syncScheduler.requestSync()
        outTx to inTx
    }

    override suspend fun deleteTransfer(
        uid: String,
        outTx: Transaction,
        inTx: Transaction,
    ): AppResult<Unit> = appResult("Gagal menghapus transfer.") {
        val timestamp = now()
        db.withTransaction {
            val outRow = dao.getByIdRaw(outTx.id)
            val inRow = dao.getByIdRaw(inTx.id)
            if (outRow != null) {
                dao.upsert(outRow.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
            }
            if (inRow != null) {
                dao.upsert(inRow.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
            }
            transferDao.getByIdRaw(outTx.transferId)?.let { transfer ->
                transferDao.upsert(transfer.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
            }
            if (outTx.amount > 0 && outTx.accountId.isNotBlank()) {
                accountDao.adjustBalance(outTx.accountId, outTx.amount)
                outboxDao.enqueue(queueUpsert(SyncEntityTypes.ACCOUNT, outTx.accountId))
            }
            if (inTx.amount > 0 && inTx.accountId.isNotBlank()) {
                accountDao.adjustBalance(inTx.accountId, -inTx.amount)
                outboxDao.enqueue(queueUpsert(SyncEntityTypes.ACCOUNT, inTx.accountId))
            }
            outboxDao.enqueue(queueDelete(SyncEntityTypes.TRANSACTION, outTx.id))
            outboxDao.enqueue(queueDelete(SyncEntityTypes.TRANSACTION, inTx.id))
            if (outTx.transferId.isNotBlank()) {
                outboxDao.enqueue(queueDelete(SyncEntityTypes.TRANSFER, outTx.transferId))
            }
        }
        syncScheduler.requestSync()
        Unit
    }

    override suspend fun recordAdjustment(
        uid: String,
        accountId: String,
        newBalance: Long,
        note: String,
    ): AppResult<Transaction> = appResult("Gagal mencatat penyesuaian saldo.") {
        val account = accountDao.getById(accountId)
            ?: error("Akun tidak ditemukan.")
        val diff = newBalance - account.balanceCurrent
        require(diff != 0L) { "Saldo sudah sesuai; tidak ada yang perlu disesuaikan." }
        val timestamp = now()
        val id = UUID.randomUUID().toString()
        val adjustment = Transaction(
            id = id,
            ownerId = uid,
            type = if (diff > 0) TransactionType.INCOME else TransactionType.EXPENSE,
            amount = kotlin.math.abs(diff),
            categoryId = "adjustment",
            categoryName = "Penyesuaian",
            name = "Penyesuaian Saldo",
            accountId = accountId,
            accountName = account.name,
            date = LocalDate.now(),
            time = LocalTime.now(),
            note = note,
            source = com.fantrative.transactionflow.domain.model.EntrySource.ADJUSTMENT,
            createdAt = timestamp,
            updatedAt = timestamp,
        )
        db.withTransaction {
            dao.upsert(adjustment.toEntity(SyncStatus.PENDING))
            accountDao.adjustBalance(accountId, diff)
            outboxDao.enqueue(queueUpsert(SyncEntityTypes.TRANSACTION, id))
            outboxDao.enqueue(queueUpsert(SyncEntityTypes.ACCOUNT, accountId))
        }
        syncScheduler.requestSync()
        adjustment
    }

    override suspend fun findPossibleDuplicate(
        uid: String,
        candidate: Transaction,
        windowHours: Int,
    ): Transaction? = runCatching {
        val recent = dao.getRecent(50).map { it.toDomain() }
        DuplicateDetector.findPossibleDuplicate(candidate, recent, windowHours)
    }.getOrNull()
}
