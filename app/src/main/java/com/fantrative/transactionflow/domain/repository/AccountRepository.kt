package com.fantrative.transactionflow.domain.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.AccountType
import kotlinx.coroutines.flow.Flow

interface AccountRepository {

    fun observeAccounts(uid: String): Flow<List<Account>>

    suspend fun getAccounts(uid: String): AppResult<List<Account>>

    suspend fun getAccount(uid: String, accountId: String): AppResult<Account?>

    suspend fun addAccount(
        uid: String,
        name: String,
        type: AccountType,
        lowBalanceThreshold: Long,
    ): AppResult<Account>

    suspend fun updateAccount(uid: String, account: Account): AppResult<Unit>

    /** Nonaktifkan/aktifkan akun (akun tidak dihapus demi integritas ledger). */
    suspend fun setAccountActive(uid: String, accountId: String, isActive: Boolean): AppResult<Unit>
}
