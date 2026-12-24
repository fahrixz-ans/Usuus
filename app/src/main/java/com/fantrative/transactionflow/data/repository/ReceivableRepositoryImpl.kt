package com.fantrative.transactionflow.data.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestoreFlow.observe
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.receivablePaymentToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.receivableToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toReceivable
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toReceivablePayment
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.transactionToMap
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.domain.model.Receivable
import com.fantrative.transactionflow.domain.model.ReceivablePayment
import com.fantrative.transactionflow.domain.model.ReceivableStatus
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.repository.ReceivableRepository
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReceivableRepositoryImpl @Inject constructor(
    private val firebase: FirebaseProvider,
) : ReceivableRepository {

    private val db get() = firebase.requireDb()

    override fun observeReceivables(uid: String): Flow<List<Receivable>> =
        db.collection(FirestorePaths.receivables(uid)).observe { it.toReceivable() }

    override suspend fun getReceivables(uid: String): AppResult<List<Receivable>> = appResult(
        "Gagal memuat piutang."
    ) {
        db.collection(FirestorePaths.receivables(uid)).get().await()
            .documents.map { it.toReceivable() }
    }

    override suspend fun addReceivable(uid: String, receivable: Receivable): AppResult<Receivable> =
        appResult("Gagal menambah piutang.") {
            val ref = db.collection(FirestorePaths.receivables(uid)).document()
            val newReceivable = receivable.copy(
                id = ref.id,
                ownerId = uid,
                amountRemaining = receivable.amountOriginal,
                status = if (receivable.amountOriginal <= 0) ReceivableStatus.PAID
                else ReceivableStatus.ACTIVE,
            )
            ref.set(receivableToMap(newReceivable, isNew = true)).await()
            newReceivable
        }

    override suspend fun updateReceivable(
        uid: String,
        receivable: Receivable,
    ): AppResult<Unit> = appResult("Gagal memperbarui piutang.") {
        db.document(FirestorePaths.receivable(uid, receivable.id))
            .set(receivableToMap(receivable, isNew = false)).await()
        Unit
    }

    override suspend fun deleteReceivable(uid: String, receivableId: String): AppResult<Unit> =
        appResult("Gagal menghapus piutang.") {
            db.document(FirestorePaths.receivable(uid, receivableId)).delete().await()
            Unit
        }

    override fun observePayments(
        uid: String,
        receivableId: String,
    ): Flow<List<ReceivablePayment>> =
        db.collection(FirestorePaths.receivablePayments(uid, receivableId))
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .observe { it.toReceivablePayment() }

    override suspend fun addPayment(
        uid: String,
        receivableId: String,
        amount: Long,
        note: String,
        alsoRecordIncome: Boolean,
        incomeAccountId: String?,
        incomeCategoryId: String?,
    ): AppResult<Unit> = appResult("Gagal mencatat penerimaan piutang.") {
        require(amount > 0) { "Nominal harus lebih dari 0." }
        val receivableRef = db.document(FirestorePaths.receivable(uid, receivableId))
        val receivable = receivableRef.get().await().toReceivable()
        require(receivable.id.isNotEmpty() && receivable.status == ReceivableStatus.ACTIVE) {
            "Piutang tidak ditemukan atau sudah lunas."
        }

        // 1) Opsional: catat pemasukan NYATA (penambahan saldo).
        var linkedTxId = ""
        if (alsoRecordIncome && !incomeAccountId.isNullOrBlank()) {
            val accountSnapshot = db.document(FirestorePaths.account(uid, incomeAccountId))
                .get().await()
            val txRef = db.collection(FirestorePaths.transactions(uid)).document()
            val tx = Transaction(
                id = txRef.id,
                ownerId = uid,
                type = TransactionType.INCOME,
                amount = amount,
                categoryId = incomeCategoryId ?: "",
                categoryName = "Penerimaan Piutang",
                name = "Terima piutang: ${receivable.personName}",
                accountId = incomeAccountId,
                accountName = accountSnapshot.getString("name") ?: "",
                note = note,
            )
            val txBatch = db.batch()
            txBatch.set(txRef, transactionToMap(tx, isNew = true))
            txBatch.update(
                db.document(FirestorePaths.account(uid, incomeAccountId)),
                mapOf(
                    "balanceCurrent" to FieldValue.increment(amount),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            txBatch.commit().await()
            linkedTxId = txRef.id
        }

        // 2) Batch: riwayat pembayaran + sisa piutang (satu atom).
        val paymentRef =
            db.collection(FirestorePaths.receivablePayments(uid, receivableId)).document()
        val batch = db.batch()
        batch.set(
            paymentRef,
            receivablePaymentToMap(
                ReceivablePayment(
                    id = paymentRef.id,
                    receivableId = receivableId,
                    amount = amount,
                    note = note,
                    linkedTransactionId = linkedTxId,
                ),
                isNew = true,
            )
        )
        val newRemaining = (receivable.amountRemaining - amount).coerceAtLeast(0L)
        batch.update(
            receivableRef,
            mapOf(
                "amountRemaining" to newRemaining,
                "status" to if (newRemaining == 0L) ReceivableStatus.PAID.name
                else ReceivableStatus.ACTIVE.name,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        batch.commit().await()
        Unit
    }
}
