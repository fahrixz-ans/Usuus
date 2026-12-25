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
import com.fantrative.transactionflow.domain.engine.BalanceEngine
import com.fantrative.transactionflow.domain.model.EntrySource
import com.fantrative.transactionflow.domain.model.Subscription
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.repository.SubscriptionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Repositori langganan berbasis Room (offline-first). */
@Singleton
class SubscriptionRepositoryImpl @Inject constructor(
    private val db: TransactionFlowDatabase,
    private val syncScheduler: SyncScheduler,
) : SubscriptionRepository {

    private val dao = db.subscriptionDao()
    private val accountDao = db.accountDao()
    private val transactionDao = db.transactionDao()
    private val outboxDao = db.outboxDao()

    private fun now(): Long = System.currentTimeMillis()

    private fun queue(id: String, op: String = SyncOps.UPSERT) =
        OutboxEntity(entityType = SyncEntityTypes.SUBSCRIPTION, entityId = id, op = op, enqueuedAt = now())

    override fun observeSubscriptions(uid: String): Flow<List<Subscription>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getSubscriptions(uid: String): AppResult<List<Subscription>> =
        appResult("Gagal memuat langganan.") { dao.getAll().map { it.toDomain() } }

    override suspend fun addSubscription(uid: String, subscription: Subscription): AppResult<Subscription> =
        appResult("Gagal menambah langganan.") {
            val timestamp = now()
            val ready = subscription.copy(
                id = subscription.id.ifBlank { UUID.randomUUID().toString() },
                ownerId = uid,
                createdAt = if (subscription.createdAt == 0L) timestamp else subscription.createdAt,
                updatedAt = timestamp,
            )
            db.withTransaction {
                dao.upsert(ready.toEntity(SyncStatus.PENDING))
                outboxDao.enqueue(queue(ready.id))
            }
            syncScheduler.requestSync()
            ready
        }

    override suspend fun updateSubscription(uid: String, subscription: Subscription): AppResult<Unit> =
        appResult("Gagal memperbarui langganan.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(subscription.id)
                    ?: error("Langganan tidak ditemukan.")
                dao.upsert(
                    subscription.copy(
                        ownerId = uid,
                        createdAt = existing.createdAt,
                        updatedAt = timestamp,
                    ).toEntity(SyncStatus.PENDING),
                )
                outboxDao.enqueue(queue(subscription.id))
            }
            syncScheduler.requestSync()
            Unit
        }

    override suspend fun deleteSubscription(uid: String, subscriptionId: String): AppResult<Unit> =
        appResult("Gagal menghapus langganan.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(subscriptionId) ?: return@withTransaction
                dao.upsert(existing.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                outboxDao.enqueue(queue(subscriptionId, SyncOps.DELETE))
            }
            syncScheduler.requestSync()
            Unit
        }

    override suspend fun advanceBilling(uid: String, subscriptionId: String): AppResult<Unit> =
        appResult("Gagal memajukan tanggal tagihan.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(subscriptionId)
                    ?: error("Langganan tidak ditemukan.")
                dao.upsert(
                    existing.copy(
                        nextBillingDateIso = existing.toDomain().nextDateAfter(existing.toDomain().nextBillingDate).toString(),
                        syncStatus = SyncStatus.PENDING,
                        updatedAt = timestamp,
                    ),
                )
                outboxDao.enqueue(queue(subscriptionId))
            }
            syncScheduler.requestSync()
            Unit
        }

    override suspend fun recordPayment(
        uid: String,
        subscription: Subscription,
        accountId: String,
    ): AppResult<Unit> = appResult("Gagal mencatat pembayaran langganan.") {
        val timestamp = now()
        db.withTransaction {
            val account = accountDao.getById(accountId)
                ?: error("Akun tidak ditemukan.")
            val txId = UUID.randomUUID().toString()
            val expense = Transaction(
                id = txId,
                ownerId = uid,
                type = TransactionType.EXPENSE,
                amount = subscription.amount,
                categoryId = subscription.categoryId,
                categoryName = "Langganan",
                name = subscription.name,
                accountId = accountId,
                accountName = account.name,
                date = LocalDate.now(),
                time = LocalTime.now(),
                note = "Pembayaran langganan ${subscription.name}",
                source = EntrySource.MANUAL,
                createdAt = timestamp,
                updatedAt = timestamp,
            )
            transactionDao.upsert(expense.toEntity(SyncStatus.PENDING))
            accountDao.adjustBalance(accountId, BalanceEngine.deltaForAccount(expense, accountId))

            val existing = dao.getByIdRaw(subscription.id)
            if (existing != null) {
                dao.upsert(
                    existing.copy(
                        nextBillingDateIso = subscription.nextDateAfter(subscription.nextBillingDate).toString(),
                        syncStatus = SyncStatus.PENDING,
                        updatedAt = timestamp,
                    ),
                )
                outboxDao.enqueue(queue(subscription.id))
            }
            outboxDao.enqueue(OutboxEntity(entityType = SyncEntityTypes.TRANSACTION, entityId = txId, op = SyncOps.UPSERT, enqueuedAt = now()))
            outboxDao.enqueue(OutboxEntity(entityType = SyncEntityTypes.ACCOUNT, entityId = accountId, op = SyncOps.UPSERT, enqueuedAt = now()))
        }
        syncScheduler.requestSync()
        Unit
    }
}
