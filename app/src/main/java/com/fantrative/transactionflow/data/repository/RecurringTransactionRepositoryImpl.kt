package com.fantrative.transactionflow.data.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestoreFlow.observe
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.recurringToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toRecurring
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.transactionToMap
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.domain.model.RecurringTransaction
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.repository.RecurringTransactionRepository
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementasi transaksi berulang. Realisasi SELALU hasil konfirmasi pengguna;
 * sebelum dikonfirmasi, transaksi terjadwal tidak memengaruhi saldo.
 */
@Singleton
class RecurringTransactionRepositoryImpl @Inject constructor(
    private val firebase: FirebaseProvider,
) : RecurringTransactionRepository {

    private val db get() = firebase.requireDb()

    override fun observeRecurring(uid: String): Flow<List<RecurringTransaction>> =
        db.collection(FirestorePaths.recurringTransactions(uid)).observe { it.toRecurring() }

    override suspend fun getRecurring(uid: String): AppResult<List<RecurringTransaction>> =
        appResult("Gagal memuat transaksi berulang.") {
            db.collection(FirestorePaths.recurringTransactions(uid)).get().await()
                .documents.map { it.toRecurring() }
        }

    override suspend fun addRecurring(
        uid: String,
        recurring: RecurringTransaction,
    ): AppResult<RecurringTransaction> = appResult("Gagal menambah transaksi berulang.") {
        val ref = db.collection(FirestorePaths.recurringTransactions(uid)).document()
        val newRecurring = recurring.copy(id = ref.id, ownerId = uid)
        ref.set(recurringToMap(newRecurring, isNew = true)).await()
        newRecurring
    }

    override suspend fun updateRecurring(
        uid: String,
        recurring: RecurringTransaction,
    ): AppResult<Unit> = appResult("Gagal memperbarui transaksi berulang.") {
        db.document(FirestorePaths.recurringTransaction(uid, recurring.id))
            .set(recurringToMap(recurring, isNew = false)).await()
        Unit
    }

    override suspend fun deleteRecurring(uid: String, recurringId: String): AppResult<Unit> =
        appResult("Gagal menghapus transaksi berulang.") {
            db.document(FirestorePaths.recurringTransaction(uid, recurringId)).delete().await()
            Unit
        }

    override suspend fun realizeRecurring(
        uid: String,
        recurringId: String,
    ): AppResult<Transaction> = appResult("Gagal merealisasikan transaksi berulang.") {
        val recurringRef = db.document(FirestorePaths.recurringTransaction(uid, recurringId))
        val recurring = recurringRef.get().await().toRecurring()
        require(recurring.id.isNotEmpty() && recurring.isActive) {
            "Transaksi berulang tidak ditemukan atau tidak aktif."
        }
        require(
            recurring.type != com.fantrative.transactionflow.domain.model.TransactionType.TRANSFER
        ) { "Transaksi berulang hanya untuk pemasukan/pengeluaran." }

        val txRef = db.collection(FirestorePaths.transactions(uid)).document()
        val now = java.time.LocalDateTime.now(ZoneId.systemDefault())
        val tx = Transaction(
            id = txRef.id,
            ownerId = uid,
            type = recurring.type,
            amount = recurring.amount,
            categoryId = recurring.categoryId,
            categoryName = recurring.categoryName,
            name = recurring.name,
            accountId = recurring.accountId,
            accountName = recurring.accountName,
            note = recurring.note,
            source = com.fantrative.transactionflow.domain.model.EntrySource.RECURRING,
            date = LocalDate.now(ZoneId.systemDefault()),
            time = LocalTime.now(ZoneId.systemDefault()),
        )
        val delta = when (tx.type) {
            com.fantrative.transactionflow.domain.model.TransactionType.INCOME -> tx.amount
            com.fantrative.transactionflow.domain.model.TransactionType.EXPENSE -> -tx.amount
            com.fantrative.transactionflow.domain.model.TransactionType.TRANSFER -> 0L
        }
        val nextRun = recurring.nextDateAfter(LocalDate.now(ZoneId.systemDefault()))
        val batch = db.batch()
        batch.set(txRef, transactionToMap(tx, isNew = true))
        batch.update(
            db.document(FirestorePaths.account(uid, tx.accountId)),
            mapOf(
                "balanceCurrent" to FieldValue.increment(delta),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        batch.update(
            recurringRef,
            mapOf(
                "nextRunDateIso" to nextRun.toString(),
                "lastRunDateIso" to LocalDate.now(ZoneId.systemDefault()).toString(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        batch.commit().await()
        tx
    }

    override suspend fun skipOnce(uid: String, recurringId: String): AppResult<Unit> = appResult(
        "Gagal melewati siklus transaksi berulang."
    ) {
        val recurringRef = db.document(FirestorePaths.recurringTransaction(uid, recurringId))
        val recurring = recurringRef.get().await().toRecurring()
        require(recurring.id.isNotEmpty()) { "Transaksi berulang tidak ditemukan." }
        recurringRef.update(
            mapOf(
                "nextRunDateIso" to recurring.nextDateAfter(LocalDate.now(ZoneId.systemDefault())).toString(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Unit
    }
}
