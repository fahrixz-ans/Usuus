package com.fantrative.transactionflow.domain.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.domain.model.Debt
import com.fantrative.transactionflow.domain.model.DebtPayment
import kotlinx.coroutines.flow.Flow

interface DebtRepository {

    fun observeDebts(uid: String): Flow<List<Debt>>

    suspend fun getDebts(uid: String): AppResult<List<Debt>>

    suspend fun addDebt(uid: String, debt: Debt): AppResult<Debt>

    suspend fun updateDebt(uid: String, debt: Debt): AppResult<Unit>

    suspend fun deleteDebt(uid: String, debtId: String): AppResult<Unit>

    fun observePayments(uid: String, debtId: String): Flow<List<DebtPayment>>

    /**
     * Catat pembayaran utang. Bila [alsoRecordExpense] dipilih, transaksi
     * pengeluaran nyata dibuat dalam batch yang sama (tidak ada penghitungan ganda).
     */
    suspend fun addPayment(
        uid: String,
        debtId: String,
        amount: Long,
        note: String,
        alsoRecordExpense: Boolean,
        expenseAccountId: String?,
        expenseCategoryId: String?,
    ): AppResult<Unit>
}
