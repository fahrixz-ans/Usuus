package com.fantrative.transactionflow.domain.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.domain.model.RecurringTransaction
import com.fantrative.transactionflow.domain.model.Transaction
import kotlinx.coroutines.flow.Flow

interface RecurringTransactionRepository {

    fun observeRecurring(uid: String): Flow<List<RecurringTransaction>>

    suspend fun getRecurring(uid: String): AppResult<List<RecurringTransaction>>

    suspend fun addRecurring(
        uid: String,
        recurring: RecurringTransaction,
    ): AppResult<RecurringTransaction>

    suspend fun updateRecurring(
        uid: String,
        recurring: RecurringTransaction,
    ): AppResult<Unit>

    suspend fun deleteRecurring(uid: String, recurringId: String): AppResult<Unit>

    /**
     * Realisasi transaksi berulang SETELAH konfirmasi pengguna.
     * Membuat transaksi nyata + memajukan nextRunDate (satu batch).
     */
    suspend fun realizeRecurring(
        uid: String,
        recurringId: String,
    ): AppResult<Transaction>

    /** Lewati satu siklus: nextRunDate maju tanpa membuat transaksi. */
    suspend fun skipOnce(uid: String, recurringId: String): AppResult<Unit>
}
