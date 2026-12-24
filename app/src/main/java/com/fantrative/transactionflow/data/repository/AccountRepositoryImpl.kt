package com.fantrative.transactionflow.data.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestoreFlow.observe
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.accountToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toAccount
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.AccountType
import com.fantrative.transactionflow.domain.repository.AccountRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountRepositoryImpl @Inject constructor(
    private val firebase: FirebaseProvider,
) : AccountRepository {

    private val db get() = firebase.requireDb()

    override fun observeAccounts(uid: String): Flow<List<Account>> =
        db.collection(FirestorePaths.accounts(uid)).observe { it.toAccount() }

    override suspend fun getAccounts(uid: String): AppResult<List<Account>> = appResult(
        "Gagal memuat akun."
    ) {
        db.collection(FirestorePaths.accounts(uid)).get().await().documents.map { it.toAccount() }
    }

    override suspend fun getAccount(uid: String, accountId: String): AppResult<Account?> =
        appResult("Gagal memuat akun.") {
            db.document(FirestorePaths.account(uid, accountId)).get().await().toAccount()
        }

    override suspend fun addAccount(
        uid: String,
        name: String,
        type: AccountType,
        lowBalanceThreshold: Long,
    ): AppResult<Account> = appResult("Gagal menambah akun.") {
        val ref = db.collection(FirestorePaths.accounts(uid)).document()
        val account = Account(
            id = ref.id,
            ownerId = uid,
            name = name.trim(),
            type = type,
            lowBalanceThreshold = lowBalanceThreshold,
        )
        // Akun baru selalu dimulai dari saldo Rp0 sesuai kebijakan aplikasi;
        // saldo berikutnya muncul dari transaksi nyata pengguna.
        ref.set(accountToMap(account, isNew = true)).await()
        account
    }

    override suspend fun updateAccount(uid: String, account: Account): AppResult<Unit> =
        appResult("Gagal memperbarui akun.") {
            db.document(FirestorePaths.account(uid, account.id))
                .set(accountToMap(account, isNew = false))
                .await()
            Unit
        }

    override suspend fun setAccountActive(
        uid: String,
        accountId: String,
        isActive: Boolean,
    ): AppResult<Unit> = appResult("Gagal mengubah status akun.") {
        db.document(FirestorePaths.account(uid, accountId))
            .update("isActive", isActive)
            .await()
        Unit
    }
}
