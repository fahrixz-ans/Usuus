package com.fantrative.transactionflow.domain.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.domain.model.SavingsContribution
import com.fantrative.transactionflow.domain.model.SavingsGoal
import kotlinx.coroutines.flow.Flow

interface SavingsGoalRepository {

    fun observeGoals(uid: String): Flow<List<SavingsGoal>>

    suspend fun getGoals(uid: String): AppResult<List<SavingsGoal>>

    suspend fun addGoal(uid: String, goal: SavingsGoal): AppResult<SavingsGoal>

    suspend fun updateGoal(uid: String, goal: SavingsGoal): AppResult<Unit>

    suspend fun deleteGoal(uid: String, goalId: String): AppResult<Unit>

    fun observeContributions(uid: String, goalId: String): Flow<List<SavingsContribution>>

    /**
     * Tambah kontribusi. Bila [alsoRecordTransfer] dipilih, transfer nyata
     * ke akun tabungan juga dicatat — jika tidak, ini murni data perencanaan.
     */
    suspend fun addContribution(
        uid: String,
        goalId: String,
        amount: Long,
        note: String,
        alsoRecordTransfer: Boolean,
        transferToAccountId: String?,
    ): AppResult<Unit>
}
