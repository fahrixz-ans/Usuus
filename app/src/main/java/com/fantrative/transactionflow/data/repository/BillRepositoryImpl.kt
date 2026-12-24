package com.fantrative.transactionflow.data.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestoreFlow.observe
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.billToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toBill
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.transactionToMap
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.domain.model.Bill
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.repository.BillRepository
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BillRepositoryImpl @Inject constructor(
    private val firebase: FirebaseProvider,
) : BillRepository {

    private val db get() = firebase.requireDb()

    override fun observeBills(uid: String): Flow<List<Bill>> =
        db.collection(FirestorePaths.bills(uid)).observe { it.toBill() }

    override suspend fun getBills(uid: String): AppResult<List<Bill>> = appResult(
        "Gagal memuat tagihan."
    ) {
        db.collection(FirestorePaths.bills(uid)).get().await().documents.map { it.toBill() }
    }

    override suspend fun addBill(uid: String, bill: Bill): AppResult<Bill> = appResult(
        "Gagal menambah tagihan."
    ) {
        val ref = db.collection(FirestorePaths.bills(uid)).document()
        val newBill = bill.copy(id = ref.id, ownerId = uid)
        ref.set(billToMap(newBill, isNew = true)).await()
        newBill
    }

    override suspend fun updateBill(uid: String, bill: Bill): AppResult<Unit> = appResult(
        "Gagal memperbarui tagihan."
    ) {
        db.document(FirestorePaths.bill(uid, bill.id)).set(billToMap(bill, isNew = false)).await()
        Unit
    }

    override suspend fun deleteBill(uid: String, billId: String): AppResult<Unit> = appResult(
        "Gagal menghapus tagihan."
    ) {
        db.document(FirestorePaths.bill(uid, billId)).delete().await()
        Unit
    }

    override suspend fun markPaid(
        uid: String,
        billId: String,
        alsoRecordExpense: Boolean,
        accountId: String?,
        categoryId: String?,
    ): AppResult<Unit> = appResult("Gagal menandai tagihan lunas.") {
        val billRef = db.document(FirestorePaths.bill(uid, billId))
        val bill = billRef.get().await().toBill()
        require(bill.id.isNotEmpty()) { "Tagihan tidak ditemukan." }

        var linkedTxId = ""
        if (alsoRecordExpense && !accountId.isNullOrBlank()) {
            val accountSnapshot = db.document(FirestorePaths.account(uid, accountId)).get().await()
            val txRef = db.collection(FirestorePaths.transactions(uid)).document()
            val tx = Transaction(
                id = txRef.id,
                ownerId = uid,
                type = TransactionType.EXPENSE,
                amount = bill.amount,
                categoryId = categoryId ?: bill.autoCategoryId,
                categoryName = "Tagihan",
                name = bill.name,
                accountId = accountId,
                accountName = accountSnapshot.getString("name") ?: "",
                note = "Pembayaran tagihan ${bill.name}",
            )
            val txBatch = db.batch()
            txBatch.set(txRef, transactionToMap(tx, isNew = true))
            txBatch.update(
                db.document(FirestorePaths.account(uid, accountId)),
                mapOf(
                    "balanceCurrent" to FieldValue.increment(-bill.amount),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            txBatch.commit().await()
            linkedTxId = txRef.id
        }

        val today = LocalDate.now()
        val periodKey = "%04d-%02d".format(today.year, today.monthValue)
        val batch = db.batch()
        batch.update(
            billRef,
            mapOf(
                "lastPaidPeriod" to periodKey,
                "lastPaidTransactionId" to linkedTxId,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        batch.commit().await()
        Unit
    }
}
