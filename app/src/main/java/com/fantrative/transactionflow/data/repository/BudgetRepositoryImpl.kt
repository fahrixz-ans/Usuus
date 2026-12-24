package com.fantrative.transactionflow.data.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestoreFlow.observe
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.budgetToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toBudget
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.domain.model.Budget
import com.fantrative.transactionflow.domain.model.BudgetAlertLevel
import com.fantrative.transactionflow.domain.model.BudgetPeriod
import com.fantrative.transactionflow.domain.repository.BudgetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BudgetRepositoryImpl @Inject constructor(
    private val firebase: FirebaseProvider,
) : BudgetRepository {

    private val db get() = firebase.requireDb()

    override fun observeBudgets(uid: String): Flow<List<Budget>> =
        db.collection(FirestorePaths.budgets(uid)).observe { it.toBudget() }

    override suspend fun getBudgets(uid: String): AppResult<List<Budget>> = appResult(
        "Gagal memuat anggaran."
    ) {
        db.collection(FirestorePaths.budgets(uid)).get().await().documents.map { it.toBudget() }
    }

    override suspend fun addBudget(
        uid: String,
        name: String,
        period: BudgetPeriod,
        amountLimit: Long,
        categoryId: String?,
        categoryName: String,
    ): AppResult<Budget> = appResult("Gagal menambah anggaran.") {
        val ref = db.collection(FirestorePaths.budgets(uid)).document()
        val budget = Budget(
            id = ref.id,
            ownerId = uid,
            name = name.trim(),
            period = period,
            amountLimit = amountLimit,
            categoryId = categoryId,
            categoryName = categoryName,
        )
        ref.set(budgetToMap(budget, isNew = true)).await()
        budget
    }

    override suspend fun updateBudget(uid: String, budget: Budget): AppResult<Unit> = appResult(
        "Gagal memperbarui anggaran."
    ) {
        db.document(FirestorePaths.budget(uid, budget.id))
            .set(budgetToMap(budget, isNew = false))
            .await()
        Unit
    }

    override suspend fun markAlerted(
        uid: String,
        budgetId: String,
        periodKey: String,
        level: BudgetAlertLevel,
    ): AppResult<Unit> = appResult("Gagal menandai peringatan anggaran.") {
        db.document(FirestorePaths.budget(uid, budgetId))
            .update(
                mapOf(
                    "lastAlertPeriodKey" to periodKey,
                    "lastAlertLevel" to level.name,
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                )
            )
            .await()
        Unit
    }

    override suspend fun deleteBudget(uid: String, budgetId: String): AppResult<Unit> = appResult(
        "Gagal menghapus anggaran."
    ) {
        db.document(FirestorePaths.budget(uid, budgetId)).delete().await()
        Unit
    }
}
