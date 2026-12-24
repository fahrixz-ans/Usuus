package com.fantrative.transactionflow.data.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestoreFlow.observe
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.debtPaymentToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.debtToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toDebt
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toDebtPayment
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.transactionToMap
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.domain.engine.BalanceEngine
import com.fantrative.transactionflow.domain.model.Debt
import com.fantrative.transactionflow.domain.model.DebtPayment
import com.fantrative.transactionflow.domain.model.DebtStatus
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.repository.DebtRepository
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DebtRepositoryImpl @Inject constructor(
    private val firebase: FirebaseProvider,
) : DebtRepository {

    private val db get() = firebase.requireDb()

    override fun observeDebts(uid: String): Flow<List<Debt>> =
        db.collection(FirestorePaths.debts(uid)).observe { it.toDebt() }

    override suspend fun getDebts(uid: String): AppResult<List<Debt>> = appResult(
        "Gagal memuat utang."
    ) {
        db.collection(FirestorePaths.debts(uid)).get().await().documents.map { it.toDebt() }
    }

    override suspend fun addDebt(uid: String, debt: Debt): AppResult<Debt> = appResult(
        "Gagal menambah utang."
    ) {
        val ref = db.collection(FirestorePaths.debts(uid)).document()
        val newDebt = debt.copy(
            id = ref.id,
            ownerId = uid,
            amountRemaining = debt.amountOriginal,
            status = if (debt.amountOriginal <= 0) DebtStatus.PAID else DebtStatus.ACTIVE,
        )
        ref.set(debtToMap(newDebt, isNew = true)).await()
        newDebt
    }

    override suspend fun updateDebt(uid: String, debt: Debt): AppResult<Unit> = appResult(
        "Gagal memperbarui utang."
    ) {
        db.document(FirestorePaths.debt(uid, debt.id)).set(debtToMap(debt, isNew = false)).await()
        Unit
    }

    override suspend fun deleteDebt(uid: String, debtId: String): AppResult<Unit> = appResult(
        "Gagal menghapus utang."
    ) {
        db.document(FirestorePaths.debt(uid, debtId)).delete().await()
        Unit
    }

    override fun observePayments(uid: String, debtId: String): Flow<List<DebtPayment>> =
        db.collection(FirestorePaths.debtPayments(uid, debtId))
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .observe { it.toDebtPayment() }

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
        val debtRef = db.document(FirestorePaths.debt(uid, debtId))
        val debtSnapshot = debtRef.get().await()
        val debt = debtSnapshot.toDebt()
        require(debt.id.isNotEmpty() && debt.status == DebtStatus.ACTIVE) {
            "Utang tidak ditemukan atau sudah lunas."
        }

        // 1) Bila diminta, catat pengeluaran NYATA (pengurangan saldo) lebih dulu.
        var linkedTxId = ""
        if (alsoRecordExpense && !expenseAccountId.isNullOrBlank()) {
            val accountSnapshot = db.document(FirestorePaths.account(uid, expenseAccountId))
                .get().await()
            val txRef = db.collection(FirestorePaths.transactions(uid)).document()
            val tx = Transaction(
                id = txRef.id,
                ownerId = uid,
                type = TransactionType.EXPENSE,
                amount = amount,
                categoryId = expenseCategoryId ?: "",
                categoryName = "Pembayaran Utang",
                name = "Bayar utang: ${debt.personName}",
                accountId = expenseAccountId,
                accountName = accountSnapshot.getString("name") ?: "",
                note = note,
            )
            val txBatch = db.batch()
            txBatch.set(txRef, transactionToMap(tx, isNew = true))
            txBatch.update(
                db.document(FirestorePaths.account(uid, expenseAccountId)),
                mapOf(
                    "balanceCurrent" to FieldValue.increment(-amount),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            txBatch.commit().await()
            linkedTxId = txRef.id
        }

        // 2) Batch: riwayat pembayaran + pembaruan sisa utang (satu atom).
        val paymentRef = db.collection(FirestorePaths.debtPayments(uid, debtId)).document()
        val batch = db.batch()
        batch.set(
            paymentRef,
            debtPaymentToMap(
                DebtPayment(
                    id = paymentRef.id,
                    debtId = debtId,
                    amount = amount,
                    note = note,
                    linkedTransactionId = linkedTxId,
                ),
                isNew = true,
            )
        )
        val newRemaining = (debt.amountRemaining - amount).coerceAtLeast(0L)
        batch.update(
            debtRef,
            mapOf(
                "amountRemaining" to newRemaining,
                "status" to if (newRemaining == 0L) DebtStatus.PAID.name else DebtStatus.ACTIVE.name,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        batch.commit().await()
        Unit
    }
}
