package com.fantrative.transactionflow.data.repository

import androidx.room.withTransaction
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.local.EntityMappers.toDomain
import com.fantrative.transactionflow.data.local.EntityMappers.toEntity
import com.fantrative.transactionflow.data.local.OutboxEntity
import com.fantrative.transactionflow.data.local.SyncEntityTypes
import com.fantrative.transactionflow.data.local.SyncOps
import com.fantrative.transactionflow.data.local.SyncStatus
import com.fantrative.transactionflow.data.local.TransactionFlowDatabase
import com.fantrative.transactionflow.data.sync.SyncScheduler
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.AccountType
import com.fantrative.transactionflow.domain.repository.AccountRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Repositori akun berbasis Room (offline-first). */
@Singleton
class AccountRepositoryImpl @Inject constructor(
    private val db: TransactionFlowDatabase,
    private val syncScheduler: SyncScheduler,
) : AccountRepository {

    private val dao = db.accountDao()
    private val outboxDao = db.outboxDao()

    private fun now(): Long = System.currentTimeMillis()

    override fun observeAccounts(uid: String): Flow<List<Account>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getAccounts(uid: String): AppResult<List<Account>> =
        appResult("Gagal memuat akun.") { dao.getAll().map { it.toDomain() } }

    override suspend fun getAccount(uid: String, accountId: String): AppResult<Account?> =
        appResult("Gagal memuat akun.") { dao.getById(accountId)?.toDomain() }

    override suspend fun addAccount(
        uid: String,
        name: String,
        type: AccountType,
        lowBalanceThreshold: Long,
    ): AppResult<Account> = appResult("Gagal menambah akun.") {
        val timestamp = now()
        val account = Account(
            id = UUID.randomUUID().toString(),
            ownerId = uid,
            name = name,
            type = type,
            balanceStart = 0L,
            balanceCurrent = 0L,
            lowBalanceThreshold = lowBalanceThreshold,
            createdAt = timestamp,
            updatedAt = timestamp,
        )
        db.withTransaction {
            dao.upsert(account.toEntity(SyncStatus.PENDING))
            outboxDao.enqueue(
                OutboxEntity(
                    entityType = SyncEntityTypes.ACCOUNT,
                    entityId = account.id,
                    op = SyncOps.UPSERT,
                    enqueuedAt = timestamp,
                ),
            )
        }
        syncScheduler.requestSync()
        account
    }

    override suspend fun updateAccount(uid: String, account: Account): AppResult<Unit> =
        appResult("Gagal memperbarui akun.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(account.id)
                val updated = account.copy(
                    ownerId = uid,
                    createdAt = existing?.createdAt ?: account.createdAt,
                    updatedAt = timestamp,
                )
                dao.upsert(updated.toEntity(SyncStatus.PENDING))
                outboxDao.enqueue(
                    OutboxEntity(
                        entityType = SyncEntityTypes.ACCOUNT,
                        entityId = account.id,
                        op = SyncOps.UPSERT,
                        enqueuedAt = timestamp,
                    ),
                )
            }
            syncScheduler.requestSync()
            Unit
        }

    override suspend fun setAccountActive(
        uid: String,
        accountId: String,
        isActive: Boolean,
    ): AppResult<Unit> = appResult("Gagal mengubah status akun.") {
        val timestamp = now()
        db.withTransaction {
            val existing = dao.getByIdRaw(accountId) ?: error("Akun tidak ditemukan.")
            dao.upsert(
                existing.copy(
                    isActive = isActive,
                    syncStatus = SyncStatus.PENDING,
                    updatedAt = timestamp,
                ),
            )
            outboxDao.enqueue(
                OutboxEntity(
                    entityType = SyncEntityTypes.ACCOUNT,
                    entityId = accountId,
                    op = SyncOps.UPSERT,
                    enqueuedAt = timestamp,
                ),
            )
        }
        syncScheduler.requestSync()
        Unit
    }
}
