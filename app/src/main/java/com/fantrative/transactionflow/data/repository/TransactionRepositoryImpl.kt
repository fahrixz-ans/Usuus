package com.fantrative.transactionflow.data.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestoreFlow.observe
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.transactionToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toTransaction
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.transferMetaToMap
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.domain.engine.BalanceEngine
import com.fantrative.transactionflow.domain.engine.DuplicateDetector
import com.fantrative.transactionflow.domain.model.EntrySource
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionFilter
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.model.TransferDirection
import com.fantrative.transactionflow.domain.repository.PageCursor
import com.fantrative.transactionflow.domain.repository.TransactionPage
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Query.Direction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementasi repository transaksi berbasis Firestore.
 *
 * Keamanan saldo:
 * - Setiap operasi adalah WriteBatch ATOMIK: transaksi + FieldValue.increment
 *   pada saldo akun terkait, sehingga tidak pernah ada perubahan setengah jadi.
 * - Transfer membuat DUA entri terhubung (OUT + IN) + metadata transfer
 *   dalam SATU batch.
 */
@Singleton
class TransactionRepositoryImpl @Inject constructor(
    private val firebase: FirebaseProvider,
) : TransactionRepository {

    private val db get() = firebase.requireDb()

    // ---------------------------------------------------------------- load

    override suspend fun loadPage(
        uid: String,
        filter: TransactionFilter,
        cursor: PageCursor?,
        limit: Int,
    ): AppResult<TransactionPage> = appResult("Gagal memuat riwayat transaksi.") {
        val needsLocalSearch = filter.query.isNotBlank() ||
            filter.minAmount != null || filter.maxAmount != null
        if (!needsLocalSearch) {
            var query: Query = baseQuery(uid, filter, limit)
            cursor?.let { query = query.startAfter(it.dateIso, it.createdAt) }
            val snapshot = query.get().await()
            val items = snapshot.documents.map { it.toTransaction() }
            val last = snapshot.documents.lastOrNull()
            TransactionPage(
                items = items,
                nextCursor = if (snapshot.size() < limit || last == null) null
                else PageCursor(last.getString("dateIso") ?: "", last.getLong("createdAt") ?: 0L),
            )
        } else {
            // Pencarian teks/nominal tidak didukung query server: halaman
            // dimuat berulang (maksimum 20 halaman) lalu difilter lokal.
            var current: PageCursor? = null
            val collected = mutableListOf<Transaction>()
            var pages = 0
            while (pages < 20 && collected.size < limit) {
                var query: Query = baseQuery(uid, filter, 50)
                current?.let { query = query.startAfter(it.dateIso, it.createdAt) }
                val snapshot = query.get().await()
                if (snapshot.isEmpty) break
                val items = snapshot.documents.map { it.toTransaction() }
                collected += items.filter { filter.matches(it) }
                val last = snapshot.documents.lastOrNull()
                current = if (snapshot.size() < 50 || last == null) null
                else PageCursor(last.getString("dateIso") ?: "", last.getLong("createdAt") ?: 0L)
                pages++
                if (current == null) break
            }
            TransactionPage(collected.take(limit), current?.takeIf { collected.size >= limit })
        }
    }

    private fun baseQuery(uid: String, filter: TransactionFilter, limit: Int): Query {
        var query: Query = db.collection(FirestorePaths.transactions(uid))
            .orderBy("dateIso", Direction.DESCENDING)
            .orderBy("createdAt", Direction.DESCENDING)
        filter.accountId?.let { query = query.whereEqualTo("accountId", it) }
        filter.categoryId?.let { query = query.whereEqualTo("categoryId", it) }
        filter.type?.let { query = query.whereEqualTo("type", it.name) }
        filter.dateFrom?.let { query = query.whereGreaterThanOrEqualTo("dateIso", it.toString()) }
        filter.dateTo?.let { query = query.whereLessThanOrEqualTo("dateIso", it.toString()) }
        return query.limit(limit.toLong())
    }

    override fun observeRecentTransactions(uid: String, limit: Long): Flow<List<Transaction>> =
        db.collection(FirestorePaths.transactions(uid))
            .orderBy("dateIso", Direction.DESCENDING)
            .orderBy("createdAt", Direction.DESCENDING)
            .limit(limit)
            .observe { it.toTransaction() }

    override fun observeTransactionsOnDate(uid: String, date: LocalDate): Flow<List<Transaction>> =
        db.collection(FirestorePaths.transactions(uid))
            .whereEqualTo("dateIso", date.toString())
            .observe { it.toTransaction() }

    override suspend fun getTransactionsBetween(
        uid: String,
        from: LocalDate,
        to: LocalDate,
    ): AppResult<List<Transaction>> = appResult("Gagal memuat transaksi pada rentang tanggal.") {
        db.collection(FirestorePaths.transactions(uid))
            .whereGreaterThanOrEqualTo("dateIso", from.toString())
            .whereLessThanOrEqualTo("dateIso", to.toString())
            .get().await()
            .documents.map { it.toTransaction() }
    }

    override suspend fun getTransaction(uid: String, transactionId: String): AppResult<Transaction?> =
        appResult("Gagal memuat detail transaksi.") {
            db.document(FirestorePaths.transaction(uid, transactionId)).get().await()
                ?.toTransaction()
        }

    override suspend fun findTransferCounterpart(
        uid: String,
        tx: Transaction,
    ): AppResult<Transaction?> = appResult("Gagal memuat pasangan transfer.") {
        if (tx.transferId.isBlank()) null
        else db.collection(FirestorePaths.transactions(uid))
            .whereEqualTo("transferId", tx.transferId)
            .limit(2).get().await().documents.map { it.toTransaction() }
            .firstOrNull { it.direction != tx.direction && it.id != tx.id }
    }

    // ---------------------------------------------------------------- write

    override suspend fun addTransaction(uid: String, tx: Transaction): AppResult<Transaction> =
        appResult("Gagal menyimpan transaksi.") {
            val txRef = db.collection(FirestorePaths.transactions(uid)).document()
            val delta = BalanceEngine.deltaForAccount(tx, tx.accountId)
            val batch = db.batch()
            batch.set(
                txRef,
                transactionToMap(tx.copy(id = txRef.id, ownerId = uid), isNew = true)
            )
            batch.update(
                db.document(FirestorePaths.account(uid, tx.accountId)),
                mapOf(
                    "balanceCurrent" to FieldValue.increment(delta),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            tx.copy(id = txRef.id, ownerId = uid)
        }

    override suspend fun updateTransaction(
        uid: String,
        old: Transaction,
        new: Transaction,
    ): AppResult<Unit> = appResult("Gagal memperbarui transaksi.") {
        require(old.id == new.id) { "ID transaksi tidak boleh berubah." }
        require(old.type != TransactionType.TRANSFER) {
            "Transfer hanya dapat diubah lewat operasi transfer."
        }
        val batch = db.batch()
        batch.set(
            db.document(FirestorePaths.transaction(uid, new.id)),
            transactionToMap(new, isNew = false),
            com.google.firebase.firestore.SetOptions.merge()
        )
        val oldDelta = BalanceEngine.deltaForAccount(old, old.accountId)
        val newDelta = BalanceEngine.deltaForAccount(new, new.accountId)
        if (old.accountId == new.accountId) {
            if (oldDelta != newDelta) {
                batch.update(
                    db.document(FirestorePaths.account(uid, old.accountId)),
                    mapOf(
                        "balanceCurrent" to FieldValue.increment(newDelta - oldDelta),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
        } else {
            batch.update(
                db.document(FirestorePaths.account(uid, old.accountId)),
                mapOf(
                    "balanceCurrent" to FieldValue.increment(-oldDelta),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                db.document(FirestorePaths.account(uid, new.accountId)),
                mapOf(
                    "balanceCurrent" to FieldValue.increment(newDelta),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
        }
        batch.commit().await()
        Unit
    }

    override suspend fun deleteTransaction(uid: String, tx: Transaction): AppResult<Unit> =
        appResult("Gagal menghapus transaksi.") {
            val delta = BalanceEngine.deltaForAccount(tx, tx.accountId)
            val batch = db.batch()
            batch.delete(db.document(FirestorePaths.transaction(uid, tx.id)))
            batch.update(
                db.document(FirestorePaths.account(uid, tx.accountId)),
                mapOf(
                    "balanceCurrent" to FieldValue.increment(-delta),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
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
        require(fromAccountId != toAccountId) { "Akun asal dan tujuan harus berbeda." }

        val txCollection = db.collection(FirestorePaths.transactions(uid))
        val transferId = db.collection(FirestorePaths.transfers(uid)).document().id
        val outRef = txCollection.document()
        val inRef = txCollection.document()

        val fromAccount = db.document(FirestorePaths.account(uid, fromAccountId)).get().await()
        val toAccount = db.document(FirestorePaths.account(uid, toAccountId)).get().await()
        require(fromAccount.exists()) { "Akun asal tidak ditemukan." }
        require(toAccount.exists()) { "Akun tujuan tidak ditemukan." }
        val fromName = fromAccount.getString("name") ?: ""
        val toName = toAccount.getString("name") ?: ""

        val outTx = Transaction(
            ownerId = uid,
            type = TransactionType.TRANSFER,
            direction = TransferDirection.OUT,
            amount = amount,
            name = note.ifBlank { "Transfer ke $toName" },
            accountId = fromAccountId,
            accountName = fromName,
            counterAccountId = toAccountId,
            counterAccountName = toName,
            transferId = transferId,
            date = date,
            time = time,
            note = note,
        )
        val inTx = outTx.copy(
            id = inRef.id,
            direction = TransferDirection.IN,
            name = note.ifBlank { "Transfer dari $fromName" },
            accountId = toAccountId,
            accountName = toName,
            counterAccountId = fromAccountId,
            counterAccountName = fromName,
        )

        val batch = db.batch()
        batch.set(outRef, transactionToMap(outTx.copy(id = outRef.id), isNew = true))
        batch.set(inRef, transactionToMap(inTx, isNew = true))
        batch.update(
            db.document(FirestorePaths.account(uid, fromAccountId)),
            mapOf(
                "balanceCurrent" to FieldValue.increment(-amount),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        batch.update(
            db.document(FirestorePaths.account(uid, toAccountId)),
            mapOf(
                "balanceCurrent" to FieldValue.increment(amount),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        batch.set(
            db.document(FirestorePaths.transfer(uid, transferId)),
            transferMetaToMap(
                fromAccountId = fromAccountId,
                fromAccountName = fromName,
                toAccountId = toAccountId,
                toAccountName = toName,
                amount = amount,
                dateIso = date.toString(),
                outTransactionId = outRef.id,
                inTransactionId = inRef.id,
                note = note,
            )
        )
        batch.commit().await()
        outTx.copy(id = outRef.id) to inTx
    }

    override suspend fun deleteTransfer(
        uid: String,
        outTx: Transaction,
        inTx: Transaction,
    ): AppResult<Unit> = appResult("Gagal menghapus transfer.") {
        BalanceEngine.validateTransferPair(outTx, inTx)?.let { require(false) { it } }
        val batch = db.batch()
        batch.delete(db.document(FirestorePaths.transaction(uid, outTx.id)))
        batch.delete(db.document(FirestorePaths.transaction(uid, inTx.id)))
        batch.delete(db.document(FirestorePaths.transfer(uid, outTx.transferId)))
        batch.update(
            db.document(FirestorePaths.account(uid, outTx.accountId)),
            mapOf(
                "balanceCurrent" to FieldValue.increment(outTx.amount),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        batch.update(
            db.document(FirestorePaths.account(uid, inTx.accountId)),
            mapOf(
                "balanceCurrent" to FieldValue.increment(-inTx.amount),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        batch.commit().await()
        Unit
    }

    override suspend fun recordAdjustment(
        uid: String,
        accountId: String,
        newBalance: Long,
        note: String,
    ): AppResult<Transaction> = appResult("Gagal merekonsiliasi saldo.") {
        val accountSnap = db.document(FirestorePaths.account(uid, accountId)).get().await()
        require(accountSnap.exists()) { "Akun tidak ditemukan." }
        val current = accountSnap.getLong("balanceCurrent") ?: 0L
        val diff = newBalance - current
        if (diff == 0L) {
            return@appResult Transaction(
                id = "", ownerId = uid, source = EntrySource.ADJUSTMENT,
                accountId = accountId,
                accountName = accountSnap.getString("name") ?: "",
                note = note,
            )
        }
        val txRef = db.collection(FirestorePaths.transactions(uid)).document()
        val accountName = accountSnap.getString("name") ?: ""
        val tx = Transaction(
            ownerId = uid,
            type = if (diff > 0) TransactionType.INCOME else TransactionType.EXPENSE,
            amount = kotlin.math.abs(diff),
            categoryId = "adjustment",
            categoryName = "Penyesuaian Saldo",
            name = "Rekonsiliasi Saldo",
            accountId = accountId,
            accountName = accountName,
            date = LocalDate.now(ZoneId.systemDefault()),
            time = LocalTime.now(ZoneId.systemDefault()),
            note = note.ifBlank { "Penyesuaian saldo sesuai uang nyata" },
            source = EntrySource.ADJUSTMENT,
        )
        val batch = db.batch()
        batch.set(txRef, transactionToMap(tx.copy(id = txRef.id), isNew = true))
        batch.update(
            db.document(FirestorePaths.account(uid, accountId)),
            mapOf(
                "balanceCurrent" to FieldValue.increment(diff),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        batch.commit().await()
        tx.copy(id = txRef.id)
    }

    override suspend fun findPossibleDuplicate(
        uid: String,
        candidate: Transaction,
        windowHours: Int,
    ): Transaction? = try {
        val now = LocalDateTime.now(ZoneId.systemDefault())
        val recent = db.collection(FirestorePaths.transactions(uid))
            .orderBy("dateIso", Direction.DESCENDING)
            .limit(50)
            .get().await().documents.map { it.toTransaction() }
        DuplicateDetector.findPossibleDuplicate(candidate, recent, windowHours, now)
    } catch (t: Throwable) {
        if (t is kotlinx.coroutines.CancellationException) throw t
        // Deteksi duplikat tidak boleh menggagalkan penyimpanan.
        null
    }
}
