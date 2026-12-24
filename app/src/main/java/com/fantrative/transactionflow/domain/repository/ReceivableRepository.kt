package com.fantrative.transactionflow.domain.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.domain.model.Receivable
import com.fantrative.transactionflow.domain.model.ReceivablePayment
import kotlinx.coroutines.flow.Flow

interface ReceivableRepository {

    fun observeReceivables(uid: String): Flow<List<Receivable>>

    suspend fun getReceivables(uid: String): AppResult<List<Receivable>>

    suspend fun addReceivable(uid: String, receivable: Receivable): AppResult<Receivable>

    suspend fun updateReceivable(uid: String, receivable: Receivable): AppResult<Unit>

    suspend fun deleteReceivable(uid: String, receivableId: String): AppResult<Unit>

    fun observePayments(uid: String, receivableId: String): Flow<List<ReceivablePayment>>

    /** Pembayaran sebagian piutang; opsional diikuti transaksi pemasukan nyata. */
    suspend fun addPayment(
        uid: String,
        receivableId: String,
        amount: Long,
        note: String,
        alsoRecordIncome: Boolean,
        incomeAccountId: String?,
        incomeCategoryId: String?,
    ): AppResult<Unit>
}
