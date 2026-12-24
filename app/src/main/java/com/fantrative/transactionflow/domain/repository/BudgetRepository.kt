package com.fantrative.transactionflow.domain.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.domain.model.Budget
import com.fantrative.transactionflow.domain.model.BudgetPeriod
import kotlinx.coroutines.flow.Flow

interface BudgetRepository {

    fun observeBudgets(uid: String): Flow<List<Budget>>

    suspend fun getBudgets(uid: String): AppResult<List<Budget>>

    suspend fun addBudget(
        uid: String,
        name: String,
        period: BudgetPeriod,
        amountLimit: Long,
        categoryId: String?,
        categoryName: String,
    ): AppResult<Budget>

    suspend fun updateBudget(uid: String, budget: Budget): AppResult<Unit>

    /** Menandai level peringatan terkirim (anti notifikasi ganda). */
    suspend fun markAlerted(
        uid: String,
        budgetId: String,
        periodKey: String,
        level: com.fantrative.transactionflow.domain.model.BudgetAlertLevel,
    ): AppResult<Unit>

    suspend fun deleteBudget(uid: String, budgetId: String): AppResult<Unit>
}
