package com.fantrative.transactionflow.domain.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.domain.model.Bill
import kotlinx.coroutines.flow.Flow

interface BillRepository {

    fun observeBills(uid: String): Flow<List<Bill>>

    suspend fun getBills(uid: String): AppResult<List<Bill>>

    suspend fun addBill(uid: String, bill: Bill): AppResult<Bill>

    suspend fun updateBill(uid: String, bill: Bill): AppResult<Unit>

    suspend fun deleteBill(uid: String, billId: String): AppResult<Unit>

    /**
     * Tandai tagihan lunas untuk periode ini; opsional membuat transaksi
     * pengeluaran nyata (batch atomik dengan pembaruan tagihan).
     */
    suspend fun markPaid(
        uid: String,
        billId: String,
        alsoRecordExpense: Boolean,
        accountId: String?,
        categoryId: String?,
    ): AppResult<Unit>
}
