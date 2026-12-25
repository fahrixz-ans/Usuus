package com.fantrative.transactionflow.data.sync

import androidx.room.withTransaction
import com.fantrative.transactionflow.core.ConnectivityObserver
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestoreMappers
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toAccount
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toBill
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toBudget
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toCategory
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toContribution
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toDebt
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toDebtPayment
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toReceivable
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toReceivablePayment
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toRecurring
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toSavingsGoal
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toSubscription
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toTransaction
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.accountToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.billToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.budgetToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.categoryToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.contributionToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.debtPaymentToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.debtToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.receivablePaymentToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.receivableToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.recurringToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.subscriptionToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.transactionToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.transferMetaToMap
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.data.local.AccountEntity
import com.fantrative.transactionflow.data.local.AuditLogDao
import com.fantrative.transactionflow.data.local.AuditLogEntity
import com.fantrative.transactionflow.data.local.BillDao
import com.fantrative.transactionflow.data.local.BillEntity
import com.fantrative.transactionflow.data.local.BudgetDao
import com.fantrative.transactionflow.data.local.BudgetEntity
import com.fantrative.transactionflow.data.local.CategoryDao
import com.fantrative.transactionflow.data.local.CategoryEntity
import com.fantrative.transactionflow.data.local.DebtDao
import com.fantrative.transactionflow.data.local.DebtEntity
import com.fantrative.transactionflow.data.local.DebtPaymentDao
import com.fantrative.transactionflow.data.local.DebtPaymentEntity
import com.fantrative.transactionflow.data.local.EntityMappers.toDomain
import com.fantrative.transactionflow.data.local.EntityMappers.toEntity
import com.fantrative.transactionflow.data.local.OutboxDao
import com.fantrative.transactionflow.data.local.OutboxEntity
import com.fantrative.transactionflow.data.local.ProfileDao
import com.fantrative.transactionflow.data.local.ReceivableDao
import com.fantrative.transactionflow.data.local.ReceivableEntity
import com.fantrative.transactionflow.data.local.ReceivablePaymentDao
import com.fantrative.transactionflow.data.local.ReceivablePaymentEntity
import com.fantrative.transactionflow.data.local.RecurringDao
import com.fantrative.transactionflow.data.local.RecurringTransactionEntity
import com.fantrative.transactionflow.data.local.SavingsContributionDao
import com.fantrative.transactionflow.data.local.SavingsContributionEntity
import com.fantrative.transactionflow.data.local.SavingsGoalDao
import com.fantrative.transactionflow.data.local.SavingsGoalEntity
import com.fantrative.transactionflow.data.local.SubscriptionDao
import com.fantrative.transactionflow.data.local.SubscriptionEntity
import com.fantrative.transactionflow.data.local.SyncEntityTypes.ACCOUNT
import com.fantrative.transactionflow.data.local.SyncEntityTypes.AUDIT
import com.fantrative.transactionflow.data.local.SyncEntityTypes.BILL
import com.fantrative.transactionflow.data.local.SyncEntityTypes.BUDGET
import com.fantrative.transactionflow.data.local.SyncEntityTypes.CATEGORY
import com.fantrative.transactionflow.data.local.SyncEntityTypes.DEBT
import com.fantrative.transactionflow.data.local.SyncEntityTypes.DEBT_PAYMENT
import com.fantrative.transactionflow.data.local.SyncEntityTypes.PROFILE
import com.fantrative.transactionflow.data.local.SyncEntityTypes.RECEIVABLE
import com.fantrative.transactionflow.data.local.SyncEntityTypes.RECEIVABLE_PAYMENT
import com.fantrative.transactionflow.data.local.SyncEntityTypes.RECURRING
import com.fantrative.transactionflow.data.local.SyncEntityTypes.SAVINGS_CONTRIBUTION
import com.fantrative.transactionflow.data.local.SyncEntityTypes.SAVINGS_GOAL
import com.fantrative.transactionflow.data.local.SyncEntityTypes.SUBSCRIPTION
import com.fantrative.transactionflow.data.local.SyncEntityTypes.TRANSACTION
import com.fantrative.transactionflow.data.local.SyncEntityTypes.TRANSFER
import com.fantrative.transactionflow.data.local.SyncOps
import com.fantrative.transactionflow.data.local.SyncStatus
import com.fantrative.transactionflow.data.local.TransactionDao
import com.fantrative.transactionflow.data.local.TransactionFlowDatabase
import com.fantrative.transactionflow.data.local.TransferDao
import com.fantrative.transactionflow.data.local.TransferEntity
import com.fantrative.transactionflow.domain.engine.BalanceEngine
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

enum class SyncOutcome { SUCCESS, RETRY, SKIPPED_OFFLINE, SKIPPED_NO_CLOUD }

data class SyncResult(
    val outcome: SyncOutcome,
    val uploaded: Int = 0,
    val downloaded: Int = 0,
    val errorMessage: String? = null,
)

/**
 * MESIN SINKRONISASI dua arah Room <-> Firestore.
 *
 * Prinsip:
 * - Room = sumber tampilan; Firestore = penyimpanan cloud.
 * - Status SYNCED HANYA diberikan setelah commit batch cloud dikonfirmasi
 *   (keberhasilan enqueue WorkManager tidak dianggap tersimpan).
 * - Upload idempoten: ID dokumen = ID entitas stabil; set(merge) aman diulang.
 * - Konfirmasi server dicatat pada field `syncedAt` (serverTimestamp);
 *   createdAt/updatedAt transaksi tetap nilai asli perangkat.
 * - Data lokal PENDING tidak pernah ditimpa data cloud (ConflictPolicy).
 * - Gagal apa pun → antrean dipertahankan, kesalahan dicatat, dicoba ulang
 *   dengan backoff eksponensial oleh WorkManager.
 */
@Singleton
class CloudSyncEngine @Inject constructor(
    private val db: TransactionFlowDatabase,
    private val firebaseProvider: FirebaseProvider,
    private val identity: SyncIdentity,
    private val silentAuth: SilentAuthManager,
    private val connectivity: ConnectivityObserver,
    private val syncPrefs: SyncPrefs,
    private val settingsRepository: SettingsRepository,
) {
    companion object {
        const val UPLOAD_BATCH_SIZE = 200
        const val MAX_ITEM_ATTEMPTS = 10
        const val CONFLICT_MARK = "CONFLICT"
    }

    private val outboxDao: OutboxDao = db.outboxDao()
    private val accountDao = db.accountDao()
    private val categoryDao = db.categoryDao()
    private val transactionDao = db.transactionDao()
    private val transferDao = db.transferDao()
    private val budgetDao = db.budgetDao()
    private val savingsGoalDao = db.savingsGoalDao()
    private val contributionDao = db.savingsContributionDao()
    private val debtDao = db.debtDao()
    private val debtPaymentDao = db.debtPaymentDao()
    private val receivableDao = db.receivableDao()
    private val receivablePaymentDao = db.receivablePaymentDao()
    private val billDao = db.billDao()
    private val subscriptionDao = db.subscriptionDao()
    private val recurringDao = db.recurringDao()
    private val profileDao = db.profileDao()
    private val auditDao = db.auditLogDao()

    private val mutex = Mutex()
    private val _syncing = MutableStateFlow(false)

    /** Apakah siklus sinkronisasi sedang berjalan (indikator UI). */
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    /** Operasi cloud yang telah diselesaikan pada baris outbox tertentu. */
    private sealed interface CloudOp {
        data class Upsert(val path: String, val map: Map<String, Any?>) : CloudOp
        data class Remove(val path: String) : CloudOp
        data object Drop : CloudOp
    }

    // ------------------------------------------------------------------ publik

    /**
     * Satu siklus penuh: unggah antrean → unduh perubahan cloud → sinkronkan
     * pengaturan → hitung ulang saldo cache → catat waktu sinkronisasi.
     */
    suspend fun syncNow(): SyncResult = mutex.withLock {
        if (!connectivity.isOnline) return@withLock SyncResult(SyncOutcome.SKIPPED_OFFLINE)

        silentAuth.ensureSignedIn()
        val cloudUid = identity.cloudUid.value
            ?: return@withLock SyncResult(SyncOutcome.SKIPPED_NO_CLOUD)
        val fs = firebaseProvider.db
            ?: return@withLock SyncResult(SyncOutcome.SKIPPED_NO_CLOUD)

        _syncing.value = true
        try {
            recoverStuckSyncing()
            val uploaded = uploadOutbox(fs, cloudUid)
            val downloaded = downloadAll(fs, cloudUid)
            syncSettingsDocs(cloudUid)
            recomputeBalances()
            syncPrefs.setLastSyncNow()
            syncPrefs.setLastError(null)
            SyncResult(SyncOutcome.SUCCESS, uploaded, downloaded)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            val message = friendlyError(t)
            syncPrefs.setLastError(message)
            SyncResult(SyncOutcome.RETRY, errorMessage = message)
        } finally {
            _syncing.value = false
        }
    }

    /** Tombol "Coba lagi": reset seluruh hitungan percobaan yang gagal. */
    suspend fun retryFailed() {
        outboxDao.resetFailures()
    }

    /** Selesaikan konflik: pakai data perangkat ini (unggah menimpa cloud). */
    suspend fun resolveConflictsUseLocal() {
        outboxDao.resolveConflictsUseLocal()
    }

    // ------------------------------------------------------------------ unggah

    private suspend fun uploadOutbox(fs: FirebaseFirestore, cloudUid: String): Int {
        var uploaded = 0
        while (true) {
            val batch = outboxDao.nextBatch(MAX_ITEM_ATTEMPTS, UPLOAD_BATCH_SIZE)
            if (batch.isEmpty()) break

            val ops = mutableListOf<Pair<OutboxEntity, CloudOp>>()
            val dropIds = mutableListOf<Long>()
            for (item in batch) {
                when (val op = resolveOp(item, cloudUid)) {
                    CloudOp.Drop -> dropIds += item.id
                    else -> ops += item to op
                }
            }
            if (dropIds.isNotEmpty()) outboxDao.deleteByIds(dropIds)
            if (ops.isEmpty()) break

            markEntitiesSyncing(ops.map { it.first })

            val fsBatch = fs.batch()
            ops.forEach { (_, op) ->
                when (op) {
                    is CloudOp.Upsert -> fsBatch.set(fs.document(op.path), op.map, SetOptions.merge())
                    is CloudOp.Remove -> fsBatch.delete(fs.document(op.path))
                    CloudOp.Drop -> Unit
                }
            }
            try {
                // Konfirmasi cloud — hanya lewat commit() sukses di sini
                // status baris dianggap SYNCED.
                fsBatch.commit().await()
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                db.withTransaction {
                    ops.forEach { (item, _) ->
                        outboxDao.bumpAttempt(item.id, t.message ?: "gagal", System.currentTimeMillis())
                    }
                }
                throw t
            }

            db.withTransaction {
                ops.forEach { (item, op) ->
                    if (op is CloudOp.Remove) applyDeleteConfirmed(item)
                    else markEntitySynced(item)
                }
                outboxDao.deleteByIds(ops.map { it.first.id })
            }
            uploaded += ops.size
        }
        return uploaded
    }

    /** Menyusun operasi cloud untuk satu baris outbox. */
    private suspend fun resolveOp(item: OutboxEntity, cloudUid: String): CloudOp {
        val id = item.entityId
        return when (item.entityType) {
            ACCOUNT -> {
                val e = accountDao.getByIdRaw(id) ?: return CloudOp.Drop
                upsertOrDelete(
                    deleted = e.deleted,
                    path = FirestorePaths.account(cloudUid, id),
                    map = accountToMap(e.toDomain().copy(ownerId = cloudUid)),
                )
            }
            CATEGORY -> {
                val e = categoryDao.getByIdRaw(id) ?: return CloudOp.Drop
                upsertOrDelete(
                    deleted = e.deleted,
                    path = FirestorePaths.category(cloudUid, id),
                    map = categoryToMap(e.toDomain().copy(ownerId = cloudUid)),
                )
            }
            TRANSACTION -> {
                val e = transactionDao.getByIdRaw(id) ?: return CloudOp.Drop
                upsertOrDelete(
                    deleted = e.deleted,
                    path = FirestorePaths.transaction(cloudUid, id),
                    map = transactionToMap(e.toDomain().copy(ownerId = cloudUid)),
                )
            }
            TRANSFER -> {
                val e = transferDao.getByIdRaw(id)
                    ?: return if (item.op == SyncOps.DELETE) CloudOp.Drop else CloudOp.Drop
                if (e.deleted) return CloudOp.Remove(FirestorePaths.transfer(cloudUid, id))
                CloudOp.Upsert(
                    FirestorePaths.transfer(cloudUid, id),
                    transferMetaToMap(
                        fromAccountId = e.fromAccountId,
                        fromAccountName = e.fromAccountName,
                        toAccountId = e.toAccountId,
                        toAccountName = e.toAccountName,
                        amount = e.amount,
                        dateIso = e.dateIso,
                        outTransactionId = e.outTransactionId,
                        inTransactionId = e.inTransactionId,
                        note = e.note,
                        createdAt = e.createdAt,
                        updatedAt = e.updatedAt,
                    ),
                )
            }
            BUDGET -> {
                val e = budgetDao.getByIdRaw(id) ?: return CloudOp.Drop
                upsertOrDelete(
                    deleted = e.deleted,
                    path = FirestorePaths.budget(cloudUid, id),
                    map = budgetToMap(e.toDomain().copy(ownerId = cloudUid)),
                )
            }
            SAVINGS_GOAL -> {
                val e = savingsGoalDao.getByIdRaw(id) ?: return CloudOp.Drop
                upsertOrDelete(
                    deleted = e.deleted,
                    path = FirestorePaths.savingsGoal(cloudUid, id),
                    map = FirestoreMappers.goalToMap(e.toDomain().copy(ownerId = cloudUid)),
                )
            }
            SAVINGS_CONTRIBUTION -> {
                val e = contributionDao.getByIdRaw(id)
                    ?: return CloudOp.Drop // butuh goalId induk — tidak dapat dibangun ulang
                upsertOrDelete(
                    deleted = e.deleted,
                    path = "${FirestorePaths.savingsContributions(cloudUid, e.goalId)}/$id",
                    map = contributionToMap(e.toDomain()),
                )
            }
            DEBT -> {
                val e = debtDao.getByIdRaw(id) ?: return CloudOp.Drop
                upsertOrDelete(
                    deleted = e.deleted,
                    path = FirestorePaths.debt(cloudUid, id),
                    map = debtToMap(e.toDomain().copy(ownerId = cloudUid)),
                )
            }
            DEBT_PAYMENT -> {
                val e = debtPaymentDao.getByIdRaw(id) ?: return CloudOp.Drop
                upsertOrDelete(
                    deleted = e.deleted,
                    path = "${FirestorePaths.debtPayments(cloudUid, e.debtId)}/$id",
                    map = debtPaymentToMap(e.toDomain()),
                )
            }
            RECEIVABLE -> {
                val e = receivableDao.getByIdRaw(id) ?: return CloudOp.Drop
                upsertOrDelete(
                    deleted = e.deleted,
                    path = FirestorePaths.receivable(cloudUid, id),
                    map = FirestoreMappers.receivableToMap(e.toDomain().copy(ownerId = cloudUid)),
                )
            }
            RECEIVABLE_PAYMENT -> {
                val e = receivablePaymentDao.getByIdRaw(id) ?: return CloudOp.Drop
                upsertOrDelete(
                    deleted = e.deleted,
                    path = "${FirestorePaths.receivablePayments(cloudUid, e.receivableId)}/$id",
                    map = receivablePaymentToMap(e.toDomain()),
                )
            }
            BILL -> {
                val e = billDao.getByIdRaw(id) ?: return CloudOp.Drop
                upsertOrDelete(
                    deleted = e.deleted,
                    path = FirestorePaths.bill(cloudUid, id),
                    map = billToMap(e.toDomain().copy(ownerId = cloudUid)),
                )
            }
            SUBSCRIPTION -> {
                val e = subscriptionDao.getByIdRaw(id) ?: return CloudOp.Drop
                upsertOrDelete(
                    deleted = e.deleted,
                    path = FirestorePaths.subscription(cloudUid, id),
                    map = subscriptionToMap(e.toDomain().copy(ownerId = cloudUid)),
                )
            }
            RECURRING -> {
                val e = recurringDao.getByIdRaw(id) ?: return CloudOp.Drop
                upsertOrDelete(
                    deleted = e.deleted,
                    path = FirestorePaths.recurringTransaction(cloudUid, id),
                    map = recurringToMap(e.toDomain().copy(ownerId = cloudUid)),
                )
            }
            PROFILE -> {
                val e = profileDao.getFirst() ?: return CloudOp.Drop
                if (e.deleted) return CloudOp.Remove(FirestorePaths.userDoc(cloudUid))
                val p = e.toDomain().copy(uid = cloudUid)
                CloudOp.Upsert(
                    FirestorePaths.userDoc(cloudUid),
                    mapOf(
                        "ownerId" to cloudUid,
                        "displayName" to p.displayName,
                        "email" to p.email,
                        "photoUrl" to p.photoUrl,
                        "emailVerified" to p.emailVerified,
                        "phoneNumber" to p.phoneNumber,
                        "isAnonymous" to p.isAnonymous,
                        "createdAt" to p.createdAt,
                        "lastLoginAt" to p.lastLoginAt,
                        "updatedAt" to e.updatedAt,
                        "syncedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            AUDIT -> {
                val e = auditDao.getByIdRaw(id) ?: return CloudOp.Drop
                if (e.deleted) return CloudOp.Drop // audit tidak dihapus cloud (append-only)
                CloudOp.Upsert(
                    "${FirestorePaths.auditLogs(cloudUid)}/$id",
                    FirestoreMappers.auditToMap(e.toDomain()),
                )
            }
            else -> CloudOp.Drop
        }
    }

    private fun upsertOrDelete(deleted: Boolean, path: String, map: Map<String, Any?>): CloudOp =
        if (deleted) CloudOp.Remove(path) else CloudOp.Upsert(path, map)

    private suspend fun markEntitiesSyncing(items: List<OutboxEntity>) {
        items.groupBy { it.entityType }.forEach { (type, rows) ->
            val ids = rows.map { it.entityId }
            when (type) {
                ACCOUNT -> accountDao.markStatusByIds(ids, SyncStatus.SYNCING)
                CATEGORY -> categoryDao.markStatusByIds(ids, SyncStatus.SYNCING)
                TRANSACTION -> transactionDao.markStatusByIds(ids, SyncStatus.SYNCING)
                TRANSFER -> transferDao.markStatusByIds(ids, SyncStatus.SYNCING)
                BUDGET -> budgetDao.markStatusByIds(ids, SyncStatus.SYNCING)
                SAVINGS_GOAL -> savingsGoalDao.markStatusByIds(ids, SyncStatus.SYNCING)
                SAVINGS_CONTRIBUTION -> contributionDao.markStatusByIds(ids, SyncStatus.SYNCING)
                DEBT -> debtDao.markStatusByIds(ids, SyncStatus.SYNCING)
                DEBT_PAYMENT -> debtPaymentDao.markStatusByIds(ids, SyncStatus.SYNCING)
                RECEIVABLE -> receivableDao.markStatusByIds(ids, SyncStatus.SYNCING)
                RECEIVABLE_PAYMENT -> receivablePaymentDao.markStatusByIds(ids, SyncStatus.SYNCING)
                BILL -> billDao.markStatusByIds(ids, SyncStatus.SYNCING)
                SUBSCRIPTION -> subscriptionDao.markStatusByIds(ids, SyncStatus.SYNCING)
                RECURRING -> recurringDao.markStatusByIds(ids, SyncStatus.SYNCING)
                PROFILE -> profileDao.markAllStatus(SyncStatus.SYNCING)
                AUDIT -> auditDao.markStatusByIds(ids, SyncStatus.SYNCING)
            }
        }
    }

    private suspend fun markEntitySynced(item: OutboxEntity) {
        val ids = listOf(item.entityId)
        when (item.entityType) {
            ACCOUNT -> accountDao.markStatusByIds(ids, SyncStatus.SYNCED)
            CATEGORY -> categoryDao.markStatusByIds(ids, SyncStatus.SYNCED)
            TRANSACTION -> transactionDao.markStatusByIds(ids, SyncStatus.SYNCED)
            TRANSFER -> transferDao.markStatusByIds(ids, SyncStatus.SYNCED)
            BUDGET -> budgetDao.markStatusByIds(ids, SyncStatus.SYNCED)
            SAVINGS_GOAL -> savingsGoalDao.markStatusByIds(ids, SyncStatus.SYNCED)
            SAVINGS_CONTRIBUTION -> contributionDao.markStatusByIds(ids, SyncStatus.SYNCED)
            DEBT -> debtDao.markStatusByIds(ids, SyncStatus.SYNCED)
            DEBT_PAYMENT -> debtPaymentDao.markStatusByIds(ids, SyncStatus.SYNCED)
            RECEIVABLE -> receivableDao.markStatusByIds(ids, SyncStatus.SYNCED)
            RECEIVABLE_PAYMENT -> receivablePaymentDao.markStatusByIds(ids, SyncStatus.SYNCED)
            BILL -> billDao.markStatusByIds(ids, SyncStatus.SYNCED)
            SUBSCRIPTION -> subscriptionDao.markStatusByIds(ids, SyncStatus.SYNCED)
            RECURRING -> recurringDao.markStatusByIds(ids, SyncStatus.SYNCED)
            PROFILE -> profileDao.markAllStatus(SyncStatus.SYNCED)
            AUDIT -> auditDao.markStatusByIds(ids, SyncStatus.SYNCED)
        }
    }

    private suspend fun applyDeleteConfirmed(item: OutboxEntity) {
        val ids = listOf(item.entityId)
        when (item.entityType) {
            ACCOUNT -> accountDao.hardDeleteAll(ids)
            CATEGORY -> categoryDao.hardDeleteAll(ids)
            TRANSACTION -> transactionDao.hardDeleteAll(ids)
            TRANSFER -> transferDao.hardDeleteAll(ids)
            BUDGET -> budgetDao.hardDeleteAll(ids)
            SAVINGS_GOAL -> savingsGoalDao.hardDeleteAll(ids)
            SAVINGS_CONTRIBUTION -> contributionDao.hardDeleteAll(ids)
            DEBT -> debtDao.hardDeleteAll(ids)
            DEBT_PAYMENT -> debtPaymentDao.hardDeleteAll(ids)
            RECEIVABLE -> receivableDao.hardDeleteAll(ids)
            RECEIVABLE_PAYMENT -> receivablePaymentDao.hardDeleteAll(ids)
            BILL -> billDao.hardDeleteAll(ids)
            SUBSCRIPTION -> subscriptionDao.hardDeleteAll(ids)
            RECURRING -> recurringDao.hardDeleteAll(ids)
            PROFILE -> profileDao.markAllStatus(SyncStatus.SYNCED)
            AUDIT -> auditDao.markStatusByIds(ids, SyncStatus.SYNCED)
        }
    }

    /** Pulihkan baris yang macet berstatus SYNCING (proses terputus mendadak). */
    private suspend fun recoverStuckSyncing() {
        accountDao.resetSyncing()
        categoryDao.resetSyncing()
        transactionDao.resetSyncing()
        transferDao.resetSyncing()
        budgetDao.resetSyncing()
        savingsGoalDao.resetSyncing()
        contributionDao.resetSyncing()
        debtDao.resetSyncing()
        debtPaymentDao.resetSyncing()
        receivableDao.resetSyncing()
        receivablePaymentDao.resetSyncing()
        billDao.resetSyncing()
        subscriptionDao.resetSyncing()
        recurringDao.resetSyncing()
        profileDao.resetSyncing()
        auditDao.resetSyncing()
    }

    // ------------------------------------------------------------------ unduh

    private suspend fun downloadAll(fs: FirebaseFirestore, cloudUid: String): Int {
        var applied = 0
        applied += downloadAccounts(fs, cloudUid)
        applied += downloadCategories(fs, cloudUid)
        applied += downloadTransactions(fs, cloudUid)
        applied += downloadTransfers(fs, cloudUid)
        applied += downloadBudgets(fs, cloudUid)
        applied += downloadSavings(fs, cloudUid)
        applied += downloadDebts(fs, cloudUid)
        applied += downloadReceivables(fs, cloudUid)
        applied += downloadBills(fs, cloudUid)
        applied += downloadSubscriptions(fs, cloudUid)
        applied += downloadRecurring(fs, cloudUid)
        return applied
    }

    private fun remoteUpdatedAt(doc: DocumentSnapshot): Long =
        (doc.get("updatedAt") as? Timestamp)?.toDate()?.time
            ?: (doc.getLong("updatedAt") ?: 0L)

    private suspend fun downloadAccounts(fs: FirebaseFirestore, uid: String): Int {
        val docs = fs.collection(FirestorePaths.accounts(uid)).get().await().documents
        val remoteIds = docs.map { it.id }.toSet()
        val localSynced = accountDao.getSyncedIds().toSet()
        accountDao.hardDeleteAll((localSynced - remoteIds).toList())

        val upserts = mutableListOf<AccountEntity>()
        var conflicts = 0
        for (doc in docs) {
            val remote = doc.toAccount()
            val local = accountDao.getByIdRaw(doc.id)
            if (local == null) {
                upserts += remote.toEntity(SyncStatus.SYNCED)
                continue
            }
            if (local.deleted) continue
            when (ConflictPolicy.decide(local.syncStatus, local.updatedAt, remoteUpdatedAt(doc))) {
                DownloadDecision.APPLY_REMOTE -> upserts += remote.toEntity(SyncStatus.SYNCED)
                DownloadDecision.KEEP_LOCAL -> Unit
                DownloadDecision.MARK_CONFLICT -> markOutboxConflict(ACCOUNT, doc.id)
            }
        }
        if (upserts.isNotEmpty()) accountDao.upsertAll(upserts)
        return upserts.size + conflicts
    }

    private suspend fun downloadCategories(fs: FirebaseFirestore, uid: String): Int {
        val docs = fs.collection(FirestorePaths.categories(uid)).get().await().documents
        val remoteIds = docs.map { it.id }.toSet()
        val localSynced = categoryDao.getSyncedIds().toSet()
        categoryDao.hardDeleteAll((localSynced - remoteIds).toList())

        val upserts = mutableListOf<CategoryEntity>()
        var conflicts = 0
        for (doc in docs) {
            val remote = doc.toCategory()
            val local = categoryDao.getByIdRaw(doc.id)
            if (local == null) {
                upserts += remote.toEntity(SyncStatus.SYNCED)
                continue
            }
            if (local.deleted) continue
            when (ConflictPolicy.decide(local.syncStatus, local.updatedAt, remoteUpdatedAt(doc))) {
                DownloadDecision.APPLY_REMOTE -> upserts += remote.toEntity(SyncStatus.SYNCED)
                DownloadDecision.KEEP_LOCAL -> Unit
                DownloadDecision.MARK_CONFLICT -> markOutboxConflict(CATEGORY, doc.id)
            }
        }
        if (upserts.isNotEmpty()) categoryDao.upsertAll(upserts)
        return upserts.size + conflicts
    }

    private suspend fun downloadTransactions(fs: FirebaseFirestore, uid: String): Int {
        val docs = fs.collection(FirestorePaths.transactions(uid)).get().await().documents
        val remoteIds = docs.map { it.id }.toSet()
        val localSynced = transactionDao.getSyncedIds().toSet()
        transactionDao.hardDeleteAll((localSynced - remoteIds).toList())

        var applied = 0
        var conflicts = 0
        for (doc in docs) {
            val remote = doc.toTransaction()
            val local = transactionDao.getByIdRaw(doc.id)
            if (local == null) {
                transactionDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                applied++
                continue
            }
            if (local.deleted) continue
            when (ConflictPolicy.decide(local.syncStatus, local.updatedAt, remoteUpdatedAt(doc))) {
                DownloadDecision.APPLY_REMOTE -> {
                    transactionDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                    applied++
                }
                DownloadDecision.KEEP_LOCAL -> Unit
                DownloadDecision.MARK_CONFLICT -> markOutboxConflict(TRANSACTION, doc.id)
            }
        }
        return applied + conflicts
    }

    private suspend fun downloadTransfers(fs: FirebaseFirestore, uid: String): Int {
        val docs = fs.collection(FirestorePaths.transfers(uid)).get().await().documents
        val remoteIds = docs.map { it.id }.toSet()
        val localSynced = transferDao.getSyncedIds().toSet()
        transferDao.hardDeleteAll((localSynced - remoteIds).toList())
        var applied = 0
        for (doc in docs) {
            val local = transferDao.getByIdRaw(doc.id)
            if (local == null || local.deleted ||
                ConflictPolicy.decide(local.syncStatus, local.updatedAt, remoteUpdatedAt(doc)) ==
                DownloadDecision.APPLY_REMOTE
            ) {
                val createdAt = remoteUpdatedAt(doc)
                transferDao.upsert(
                    TransferEntity(
                        transferId = doc.id,
                        fromAccountId = doc.getString("fromAccountId") ?: "",
                        fromAccountName = doc.getString("fromAccountName") ?: "",
                        toAccountId = doc.getString("toAccountId") ?: "",
                        toAccountName = doc.getString("toAccountName") ?: "",
                        amount = doc.getLong("amount") ?: 0L,
                        dateIso = doc.getString("dateIso") ?: "",
                        outTransactionId = doc.getString("outTransactionId") ?: "",
                        inTransactionId = doc.getString("inTransactionId") ?: "",
                        note = doc.getString("note") ?: "",
                        createdAt = createdAt,
                        updatedAt = createdAt,
                        syncStatus = SyncStatus.SYNCED,
                        deleted = false,
                    ),
                )
                applied++
            }
        }
        return applied
    }

    private suspend fun downloadBudgets(fs: FirebaseFirestore, uid: String): Int {
        val docs = fs.collection(FirestorePaths.budgets(uid)).get().await().documents
        val remoteIds = docs.map { it.id }.toSet()
        val localSynced = budgetDao.getSyncedIds().toSet()
        budgetDao.hardDeleteAll((localSynced - remoteIds).toList())
        var applied = 0
        var conflicts = 0
        for (doc in docs) {
            val remote = doc.toBudget()
            val local = budgetDao.getByIdRaw(doc.id)
            if (local == null) {
                budgetDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                applied++
                continue
            }
            if (local.deleted) continue
            when (ConflictPolicy.decide(local.syncStatus, local.updatedAt, remoteUpdatedAt(doc))) {
                DownloadDecision.APPLY_REMOTE -> {
                    budgetDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                    applied++
                }
                DownloadDecision.KEEP_LOCAL -> Unit
                DownloadDecision.MARK_CONFLICT -> markOutboxConflict(BUDGET, doc.id)
            }
        }
        return applied + conflicts
    }

    private suspend fun downloadSavings(fs: FirebaseFirestore, uid: String): Int {
        val goalDocs = fs.collection(FirestorePaths.savingsGoals(uid)).get().await().documents
        val remoteGoalIds = goalDocs.map { it.id }.toSet()
        val localSyncedGoals = savingsGoalDao.getSyncedIds().toSet()
        savingsGoalDao.hardDeleteAll((localSyncedGoals - remoteGoalIds).toList())

        var applied = 0
        var conflicts = 0
        for (doc in goalDocs) {
            val remote = doc.toSavingsGoal()
            val local = savingsGoalDao.getByIdRaw(doc.id)
            if (local == null) {
                savingsGoalDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                applied++
            } else if (!local.deleted) {
                when (ConflictPolicy.decide(local.syncStatus, local.updatedAt, remoteUpdatedAt(doc))) {
                    DownloadDecision.APPLY_REMOTE -> {
                        savingsGoalDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                        applied++
                    }
                    DownloadDecision.KEEP_LOCAL -> Unit
                    DownloadDecision.MARK_CONFLICT -> markOutboxConflict(SAVINGS_GOAL, doc.id)
                }
            }

            // Subkoleksi kontribusi per goal.
            val contributionDocs = fs
                .collection(FirestorePaths.savingsContributions(uid, doc.id))
                .get().await().documents
            val remoteContributionIds = contributionDocs.map { it.id }.toSet()
            val localSyncedContributions = contributionDao.getSyncedIdsForParents(listOf(doc.id)).toSet()
            contributionDao.hardDeleteAll((localSyncedContributions - remoteContributionIds).toList())
            for (cDoc in contributionDocs) {
                val remoteC = cDoc.toContribution()
                val localC = contributionDao.getByIdRaw(cDoc.id)
                if (localC == null) {
                    contributionDao.upsert(remoteC.toEntity(SyncStatus.SYNCED))
                    applied++
                } else if (!localC.deleted) {
                    when (ConflictPolicy.decide(localC.syncStatus, localC.updatedAt, remoteUpdatedAt(cDoc))) {
                        DownloadDecision.APPLY_REMOTE -> {
                            contributionDao.upsert(remoteC.toEntity(SyncStatus.SYNCED))
                            applied++
                        }
                        DownloadDecision.KEEP_LOCAL -> Unit
                        DownloadDecision.MARK_CONFLICT -> markOutboxConflict(SAVINGS_CONTRIBUTION, cDoc.id)
                    }
                }
            }
        }
        // Kontribusi milik goal yang sudah dihapus di cloud ikut dihapus lokal.
        if (remoteGoalIds.isNotEmpty()) {
            val orphans = contributionDao.getSyncedIdsOutsideParents(remoteGoalIds.toList())
            if (orphans.isNotEmpty()) {
                contributionDao.hardDeleteAll(orphans)
                applied += orphans.size
            }
        }
        return applied + conflicts
    }

    private suspend fun downloadDebts(fs: FirebaseFirestore, uid: String): Int {
        val debtDocs = fs.collection(FirestorePaths.debts(uid)).get().await().documents
        val remoteIds = debtDocs.map { it.id }.toSet()
        val localSynced = debtDao.getSyncedIds().toSet()
        debtDao.hardDeleteAll((localSynced - remoteIds).toList())

        var applied = 0
        var conflicts = 0
        for (doc in debtDocs) {
            val remote = doc.toDebt()
            val local = debtDao.getByIdRaw(doc.id)
            if (local == null) {
                debtDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                applied++
            } else if (!local.deleted) {
                when (ConflictPolicy.decide(local.syncStatus, local.updatedAt, remoteUpdatedAt(doc))) {
                    DownloadDecision.APPLY_REMOTE -> {
                        debtDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                        applied++
                    }
                    DownloadDecision.KEEP_LOCAL -> Unit
                    DownloadDecision.MARK_CONFLICT -> markOutboxConflict(DEBT, doc.id)
                }
            }

            val paymentDocs = fs
                .collection(FirestorePaths.debtPayments(uid, doc.id))
                .get().await().documents
            val remotePaymentIds = paymentDocs.map { it.id }.toSet()
            val localSyncedPayments = debtPaymentDao.getSyncedIdsForParents(listOf(doc.id)).toSet()
            debtPaymentDao.hardDeleteAll((localSyncedPayments - remotePaymentIds).toList())
            for (pDoc in paymentDocs) {
                val remoteP = pDoc.toDebtPayment()
                val localP = debtPaymentDao.getByIdRaw(pDoc.id)
                if (localP == null) {
                    debtPaymentDao.upsert(remoteP.toEntity(SyncStatus.SYNCED))
                    applied++
                } else if (!localP.deleted) {
                    when (ConflictPolicy.decide(localP.syncStatus, localP.updatedAt, remoteUpdatedAt(pDoc))) {
                        DownloadDecision.APPLY_REMOTE -> {
                            debtPaymentDao.upsert(remoteP.toEntity(SyncStatus.SYNCED))
                            applied++
                        }
                        DownloadDecision.KEEP_LOCAL -> Unit
                        DownloadDecision.MARK_CONFLICT -> markOutboxConflict(DEBT_PAYMENT, pDoc.id)
                    }
                }
            }
        }
        if (remoteIds.isNotEmpty()) {
            val orphans = debtPaymentDao.getSyncedIdsOutsideParents(remoteIds.toList())
            if (orphans.isNotEmpty()) {
                debtPaymentDao.hardDeleteAll(orphans)
                applied += orphans.size
            }
        }
        return applied + conflicts
    }

    private suspend fun downloadReceivables(fs: FirebaseFirestore, uid: String): Int {
        val docs = fs.collection(FirestorePaths.receivables(uid)).get().await().documents
        val remoteIds = docs.map { it.id }.toSet()
        val localSynced = receivableDao.getSyncedIds().toSet()
        receivableDao.hardDeleteAll((localSynced - remoteIds).toList())

        var applied = 0
        var conflicts = 0
        for (doc in docs) {
            val remote = doc.toReceivable()
            val local = receivableDao.getByIdRaw(doc.id)
            if (local == null) {
                receivableDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                applied++
            } else if (!local.deleted) {
                when (ConflictPolicy.decide(local.syncStatus, local.updatedAt, remoteUpdatedAt(doc))) {
                    DownloadDecision.APPLY_REMOTE -> {
                        receivableDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                        applied++
                    }
                    DownloadDecision.KEEP_LOCAL -> Unit
                    DownloadDecision.MARK_CONFLICT -> markOutboxConflict(RECEIVABLE, doc.id)
                }
            }

            val paymentDocs = fs
                .collection(FirestorePaths.receivablePayments(uid, doc.id))
                .get().await().documents
            val remotePaymentIds = paymentDocs.map { it.id }.toSet()
            val localSyncedPayments = receivablePaymentDao.getSyncedIdsForParents(listOf(doc.id)).toSet()
            receivablePaymentDao.hardDeleteAll((localSyncedPayments - remotePaymentIds).toList())
            for (pDoc in paymentDocs) {
                val remoteP = pDoc.toReceivablePayment()
                val localP = receivablePaymentDao.getByIdRaw(pDoc.id)
                if (localP == null) {
                    receivablePaymentDao.upsert(remoteP.toEntity(SyncStatus.SYNCED))
                    applied++
                } else if (!localP.deleted) {
                    when (ConflictPolicy.decide(localP.syncStatus, localP.updatedAt, remoteUpdatedAt(pDoc))) {
                        DownloadDecision.APPLY_REMOTE -> {
                            receivablePaymentDao.upsert(remoteP.toEntity(SyncStatus.SYNCED))
                            applied++
                        }
                        DownloadDecision.KEEP_LOCAL -> Unit
                        DownloadDecision.MARK_CONFLICT -> markOutboxConflict(RECEIVABLE_PAYMENT, pDoc.id)
                    }
                }
            }
        }
        if (remoteIds.isNotEmpty()) {
            val orphans = receivablePaymentDao.getSyncedIdsOutsideParents(remoteIds.toList())
            if (orphans.isNotEmpty()) {
                receivablePaymentDao.hardDeleteAll(orphans)
                applied += orphans.size
            }
        }
        return applied + conflicts
    }

    private suspend fun downloadBills(fs: FirebaseFirestore, uid: String): Int {
        val docs = fs.collection(FirestorePaths.bills(uid)).get().await().documents
        val remoteIds = docs.map { it.id }.toSet()
        val localSynced = billDao.getSyncedIds().toSet()
        billDao.hardDeleteAll((localSynced - remoteIds).toList())
        var applied = 0
        var conflicts = 0
        for (doc in docs) {
            val remote = doc.toBill()
            val local = billDao.getByIdRaw(doc.id)
            if (local == null) {
                billDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                applied++
            } else if (!local.deleted) {
                when (ConflictPolicy.decide(local.syncStatus, local.updatedAt, remoteUpdatedAt(doc))) {
                    DownloadDecision.APPLY_REMOTE -> {
                        billDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                        applied++
                    }
                    DownloadDecision.KEEP_LOCAL -> Unit
                    DownloadDecision.MARK_CONFLICT -> markOutboxConflict(BILL, doc.id)
                }
            }
        }
        return applied + conflicts
    }

    private suspend fun downloadSubscriptions(fs: FirebaseFirestore, uid: String): Int {
        val docs = fs.collection(FirestorePaths.subscriptions(uid)).get().await().documents
        val remoteIds = docs.map { it.id }.toSet()
        val localSynced = subscriptionDao.getSyncedIds().toSet()
        subscriptionDao.hardDeleteAll((localSynced - remoteIds).toList())
        var applied = 0
        var conflicts = 0
        for (doc in docs) {
            val remote = doc.toSubscription()
            val local = subscriptionDao.getByIdRaw(doc.id)
            if (local == null) {
                subscriptionDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                applied++
            } else if (!local.deleted) {
                when (ConflictPolicy.decide(local.syncStatus, local.updatedAt, remoteUpdatedAt(doc))) {
                    DownloadDecision.APPLY_REMOTE -> {
                        subscriptionDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                        applied++
                    }
                    DownloadDecision.KEEP_LOCAL -> Unit
                    DownloadDecision.MARK_CONFLICT -> markOutboxConflict(SUBSCRIPTION, doc.id)
                }
            }
        }
        return applied + conflicts
    }

    private suspend fun downloadRecurring(fs: FirebaseFirestore, uid: String): Int {
        val docs = fs.collection(FirestorePaths.recurringTransactions(uid)).get().await().documents
        val remoteIds = docs.map { it.id }.toSet()
        val localSynced = recurringDao.getSyncedIds().toSet()
        recurringDao.hardDeleteAll((localSynced - remoteIds).toList())
        var applied = 0
        var conflicts = 0
        for (doc in docs) {
            val remote = doc.toRecurring()
            val local = recurringDao.getByIdRaw(doc.id)
            if (local == null) {
                recurringDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                applied++
            } else if (!local.deleted) {
                when (ConflictPolicy.decide(local.syncStatus, local.updatedAt, remoteUpdatedAt(doc))) {
                    DownloadDecision.APPLY_REMOTE -> {
                        recurringDao.upsert(remote.toEntity(SyncStatus.SYNCED))
                        applied++
                    }
                    DownloadDecision.KEEP_LOCAL -> Unit
                    DownloadDecision.MARK_CONFLICT -> markOutboxConflict(RECURRING, doc.id)
                }
            }
        }
        return applied + conflicts
    }

    // ------------------------------------------------------------ pengaturan

    private suspend fun syncSettingsDocs(cloudUid: String) {
        if (!syncPrefs.isSettingsPulled()) {
            runCatching { settingsRepository.pullCloudSettings(cloudUid) }
            syncPrefs.setSettingsPulled()
        }
        if (syncPrefs.isSettingsDirty()) {
            settingsRepository.pushCloudSettingsNow(cloudUid)
            syncPrefs.clearSettingsDirty()
        }
    }

    // ------------------------------------------------------------------ saldo

    /**
     * Saldo cache akun selalu dihitung ulang dari ledger agar tidak pernah
     * menyimpang dari riwayat transaksi. Selisih → diperbaiki + dijadwalkan
     * unggah (konvergen antar perangkat).
     */
    private suspend fun recomputeBalances() {
        val accounts = accountDao.getAllActive().map { it.toDomain() }
        if (accounts.isEmpty()) return
        val transactions = transactionDao.getAllActive().map { it.toDomain() }
        val expected = BalanceEngine.computeBalances(accounts, transactions)
        val now = System.currentTimeMillis()
        for (account in accounts) {
            val target = expected[account.id] ?: continue
            if (account.balanceCurrent != target) {
                accountDao.setBalance(account.id, target)
                accountDao.markStatus(account.id, SyncStatus.PENDING)
                outboxDao.enqueue(
                    OutboxEntity(
                        entityType = ACCOUNT,
                        entityId = account.id,
                        op = SyncOps.UPSERT,
                        enqueuedAt = now,
                    ),
                )
            }
        }
    }

    // ------------------------------------------------------------------ galat

    /** Tandai konflik pada baris outbox untuk satu entitas. */
    private suspend fun markOutboxConflict(entityType: String, entityId: String) {
        outboxDao.markConflict(
            OutboxEntity(
                entityType = entityType,
                entityId = entityId,
                op = SyncOps.UPSERT,
                enqueuedAt = System.currentTimeMillis(),
                lastError = CONFLICT_MARK,
            ),
        )
    }

    private fun friendlyError(t: Throwable): String {
        val raw = t.message.orEmpty()
        return when {
            raw.contains("PERMISSION_DENIED", true) || raw.contains("permission", true) ->
                "Akses Firestore ditolak. Pastikan Anonymous Authentication aktif dan " +
                    "Security Rules sudah diterbitkan (firestore.rules)."
            raw.contains("UNAVAILABLE", true) || raw.contains("network", true) ->
                "Koneksi ke Firestore gagal. Data tetap aman di perangkat dan akan " +
                    "dicoba ulang otomatis."
            raw.contains("NOT_FOUND", true) || raw.contains("does not exist", true) ->
                "Database Firestore belum dibuat di Firebase Console."
            else -> "Sinkronisasi gagal: ${raw.take(160).ifBlank { t.javaClass.simpleName }}"
        }
    }
}
