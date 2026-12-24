package com.fantrative.transactionflow.data.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestoreFlow.observe
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.contributionToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.goalToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toContribution
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toSavingsGoal
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.domain.model.SavingsContribution
import com.fantrative.transactionflow.domain.model.SavingsGoal
import com.fantrative.transactionflow.domain.repository.SavingsGoalRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SavingsGoalRepositoryImpl @Inject constructor(
    private val firebase: FirebaseProvider,
    private val transactionRepository: TransactionRepository,
) : SavingsGoalRepository {

    private val db get() = firebase.requireDb()

    override fun observeGoals(uid: String): Flow<List<SavingsGoal>> =
        db.collection(FirestorePaths.savingsGoals(uid)).observe { it.toSavingsGoal() }

    override suspend fun getGoals(uid: String): AppResult<List<SavingsGoal>> = appResult(
        "Gagal memuat target tabungan."
    ) {
        db.collection(FirestorePaths.savingsGoals(uid)).get().await()
            .documents.map { it.toSavingsGoal() }
    }

    override suspend fun addGoal(uid: String, goal: SavingsGoal): AppResult<SavingsGoal> =
        appResult("Gagal menambah target tabungan.") {
            val ref = db.collection(FirestorePaths.savingsGoals(uid)).document()
            val newGoal = goal.copy(id = ref.id, ownerId = uid)
            ref.set(goalToMap(newGoal, isNew = true)).await()
            newGoal
        }

    override suspend fun updateGoal(uid: String, goal: SavingsGoal): AppResult<Unit> = appResult(
        "Gagal memperbarui target tabungan."
    ) {
        db.document(FirestorePaths.savingsGoal(uid, goal.id))
            .set(goalToMap(goal, isNew = false))
            .await()
        Unit
    }

    override suspend fun deleteGoal(uid: String, goalId: String): AppResult<Unit> = appResult(
        "Gagal menghapus target tabungan."
    ) {
        db.document(FirestorePaths.savingsGoal(uid, goalId)).delete().await()
        Unit
    }

    override fun observeContributions(uid: String, goalId: String): Flow<List<SavingsContribution>> =
        db.collection(FirestorePaths.savingsContributions(uid, goalId))
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .observe { it.toContribution() }

    override suspend fun addContribution(
        uid: String,
        goalId: String,
        amount: Long,
        note: String,
        alsoRecordTransfer: Boolean,
        transferToAccountId: String?,
    ): AppResult<Unit> = appResult("Gagal menambah kontribusi tabungan.") {
        val goalRef = db.document(FirestorePaths.savingsGoal(uid, goalId))
        val contributionRef =
            db.collection(FirestorePaths.savingsContributions(uid, goalId)).document()

        var linkedTxId = ""
        if (alsoRecordTransfer && transferToAccountId != null) {
            // Pengguna memilih untuk benar-benar memindahkan uang: catat transfer
            // nyata (dari akun Saldo default ke akun tabungan yang dipilih).
            val accounts = db.collection(FirestorePaths.accounts(uid)).get().await().documents
            val fromAccount = accounts.firstOrNull {
                it.getString("name") == com.fantrative.transactionflow.domain.model.Account.DEFAULT_BALANCE_NAME
            } ?: accounts.firstOrNull()
            if (fromAccount != null && fromAccount.id != transferToAccountId) {
                val result = transactionRepository.addTransfer(
                    uid = uid,
                    fromAccountId = fromAccount.id,
                    toAccountId = transferToAccountId,
                    amount = amount,
                    date = java.time.LocalDate.now(),
                    time = java.time.LocalTime.now(),
                    note = "Kontribusi target tabungan",
                )
                linkedTxId = result.dataOrNull()?.first?.id ?: ""
            }
        }

        val writeBatch = db.batch()
        val contribution = SavingsContribution(
            id = contributionRef.id,
            goalId = goalId,
            amount = amount,
            note = note,
            linkedTransactionId = linkedTxId,
        )
        writeBatch.set(contributionRef, contributionToMap(contribution, isNew = true))
        writeBatch.update(
            goalRef,
            mapOf(
                "savedAmount" to FieldValue.increment(amount),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        writeBatch.commit().await()
        Unit
    }
}
