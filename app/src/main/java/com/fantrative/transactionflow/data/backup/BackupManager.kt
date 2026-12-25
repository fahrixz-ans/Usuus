package com.fantrative.transactionflow.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.fantrative.transactionflow.R
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.data.local.AccountEntity
import com.fantrative.transactionflow.data.local.BillEntity
import com.fantrative.transactionflow.data.local.BudgetEntity
import com.fantrative.transactionflow.data.local.CategoryEntity
import com.fantrative.transactionflow.data.local.DebtEntity
import com.fantrative.transactionflow.data.local.DebtPaymentEntity
import com.fantrative.transactionflow.data.local.OutboxEntity
import com.fantrative.transactionflow.data.local.ReceivableEntity
import com.fantrative.transactionflow.data.local.ReceivablePaymentEntity
import com.fantrative.transactionflow.data.local.RecurringTransactionEntity
import com.fantrative.transactionflow.data.local.SavingsContributionEntity
import com.fantrative.transactionflow.data.local.SavingsGoalEntity
import com.fantrative.transactionflow.data.local.SplitPartColumn
import com.fantrative.transactionflow.data.local.SubscriptionEntity
import com.fantrative.transactionflow.data.local.SyncEntityTypes
import com.fantrative.transactionflow.data.local.SyncOps
import com.fantrative.transactionflow.data.local.SyncStatus
import com.fantrative.transactionflow.data.local.TransactionEntity
import com.fantrative.transactionflow.data.local.TransactionFlowDatabase
import com.fantrative.transactionflow.data.notifications.DeepLinks
import com.fantrative.transactionflow.data.notifications.NotificationHelper
import com.fantrative.transactionflow.data.sync.SyncScheduler
import com.fantrative.transactionflow.domain.model.AuditEvent
import com.fantrative.transactionflow.domain.model.NotificationType
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.AuditLogRepository
import com.fantrative.transactionflow.domain.repository.BillRepository
import com.fantrative.transactionflow.domain.repository.BudgetRepository
import com.fantrative.transactionflow.domain.repository.CategoryRepository
import com.fantrative.transactionflow.domain.repository.DebtRepository
import com.fantrative.transactionflow.domain.repository.ReceivableRepository
import com.fantrative.transactionflow.domain.repository.RecurringTransactionRepository
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.SavingsGoalRepository
import com.fantrative.transactionflow.domain.repository.SubscriptionRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import com.fantrative.transactionflow.domain.repository.UserRepository
import com.fantrative.transactionflow.security.CryptoManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manajer backup & restore (offline-first):
 * - Backup membaca dari Room (bekerja penuh tanpa internet) → JSON + checksum
 *   SHA-256 → AES-256-GCM dengan passphrase → berkas .tfbackup.
 * - Restore menulis ke Room + antrean outbox; cloud menyusul saat online.
 * - Mode restore: GABUNGKAN (lewati ID yang sudah ada) atau GANTI (hapus
 *   data tersinkron yang tidak ada di backup; perubahan lokal yang belum
 *   tersinkron tetap dipertahankan demi keamanan data).
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firebaseProvider: FirebaseProvider,
    private val db: TransactionFlowDatabase,
    private val syncScheduler: SyncScheduler,
    private val userRepository: UserRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val savingsGoalRepository: SavingsGoalRepository,
    private val debtRepository: DebtRepository,
    private val receivableRepository: ReceivableRepository,
    private val billRepository: BillRepository,
    private val subscriptionRepository: SubscriptionRepository,
    private val recurringRepository: RecurringTransactionRepository,
    private val settingsRepository: SettingsRepository,
    private val auditLogRepository: AuditLogRepository,
    private val codec: BackupCodec,
    private val crypto: CryptoManager,
    private val notificationHelper: NotificationHelper,
) {

    /** Buat backup terenkripsi, kembalikan path berkas lokal. */
    suspend fun createBackup(uid: String, passphrase: CharArray): AppResult<File> {
        val result = appResult("Backup gagal.") {
            val profile = userRepository.getProfile(uid).dataOrNull()
            val accounts = accountRepository.getAccounts(uid).dataOrNull().orEmpty()
            val categories = categoryRepository.getCategories(uid).dataOrNull().orEmpty()
            val budgets = budgetRepository.getBudgets(uid).dataOrNull().orEmpty()
            val debts = debtRepository.getDebts(uid).dataOrNull().orEmpty()
            val receivables = receivableRepository.getReceivables(uid).dataOrNull().orEmpty()
            val bills = billRepository.getBills(uid).dataOrNull().orEmpty()
            val subscriptions = subscriptionRepository.getSubscriptions(uid).dataOrNull().orEmpty()
            val recurring = recurringRepository.getRecurring(uid).dataOrNull().orEmpty()
            val goals = savingsGoalRepository.getGoals(uid).dataOrNull().orEmpty()

            // Transaksi diambil per rentang tahun (aman untuk data besar).
            val transactions = mutableListOf<com.fantrative.transactionflow.domain.model.Transaction>()
            val today = LocalDate.now()
            var year = today.year
            var emptyYears = 0
            while (emptyYears < 2) {
                val from = LocalDate.of(year, 1, 1)
                val to = LocalDate.of(year, 12, 31)
                val batch = transactionRepository
                    .getTransactionsBetween(uid, from, to).dataOrNull().orEmpty()
                if (batch.isEmpty()) emptyYears++
                else {
                    emptyYears = 0
                    transactions += batch
                }
                year--
                if (year < 2015) break
            }

            val contributions = goals.flatMap { goal ->
                savingsGoalRepository.observeContributions(uid, goal.id).first()
            }

            val built = codec.buildPayload(
                profile = profile,
                accounts = accounts,
                categories = categories,
                transactions = transactions,
                budgets = budgets,
                goals = goals,
                contributions = contributions,
                debts = debts,
                debtPayments = debts.flatMap { debt ->
                    debtRepository.observePayments(uid, debt.id).first()
                },
                receivables = receivables,
                receivablePayments = receivables.flatMap { receivable ->
                    receivableRepository.observePayments(uid, receivable.id).first()
                },
                bills = bills,
                subscriptions = subscriptions,
                recurring = recurring,
                checksumFn = { crypto.sha256Hex(it.toByteArray()) },
            )
            val encrypted = crypto.encryptWithPassword(built.envelopeJson.toByteArray(), passphrase)

            val dir = File(context.filesDir, "backups").apply { mkdirs() }
            val file = File(dir, "tf-backup-${System.currentTimeMillis()}.tfbackup")
            file.writeBytes(encrypted)

            // Metadata cloud: opsional (best-effort) — backup tetap sukses
            // walaupun sedang offline / cloud belum dikonfigurasi.
            runCatching {
                val cloud = firebaseProvider.db
                if (cloud != null) {
                    cloud.document(FirestorePaths.backupsMetadata(uid)).collection("entries")
                        .document()
                        .set(
                            mapOf(
                                "fileName" to file.name,
                                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                                "itemCount" to built.itemCount,
                                "sizeBytes" to file.length(),
                                "encrypted" to true,
                                "checksum" to crypto.sha256Hex(encrypted),
                            ),
                        )
                }
            }
            auditLogRepository.log(uid, AuditEvent.BACKUP_CREATED, "Backup dibuat (${transactions.size} transaksi).")
            notifyBackup(true, "")
            file
        }
        if (result is AppResult.Failure) {
            notifyBackup(false, result.message)
            auditLogRepository.runCatching {
                auditLogRepository.log(uid, AuditEvent.BACKUP_FAILED, "Backup gagal: ${result.message}")
            }
        }
        return result
    }

    private suspend fun notifyBackup(success: Boolean, error: String) {
        val settings = settingsRepository.notificationSettings.first()
        if (success) {
            notificationHelper.notify(
                type = NotificationType.BACKUP,
                objectKey = "last",
                title = context.getString(R.string.notif_backup_success_title),
                body = context.getString(R.string.notif_backup_success_body),
                settings = settings,
                deepLink = DeepLinks.BACKUP,
            )
        } else {
            notificationHelper.notify(
                type = NotificationType.BACKUP,
                objectKey = "last",
                title = context.getString(R.string.notif_backup_failed_title),
                body = context.getString(R.string.notif_backup_failed_body, error),
                settings = settings,
                deepLink = DeepLinks.BACKUP,
            )
        }
    }

    // ------------------------------------------------------------- restore

    /** Dekripsi + verifikasi berkas untuk pratinjau (sebelum konfirmasi). */
    fun previewBackup(bytes: ByteArray, passphrase: CharArray): AppResult<BackupPreview> {
        val envelopeJson = try {
            crypto.decryptWithPassword(bytes, passphrase).decodeToString()
        } catch (t: Throwable) {
            return AppResult.Failure(t.message ?: "Berkas backup tidak dapat dibaca.", t)
        }
        val dtoResult = codec.parseEnvelope(envelopeJson) { crypto.sha256Hex(it.toByteArray()) }
        val dto = dtoResult.dataOrNull()
            ?: return AppResult.Failure((dtoResult as AppResult.Failure).message)
        val issues = codec.verifyRelations(dto)
        return AppResult.Success(codec.previewOf(dto, issues))
    }

    /** Simpan berkas hasil preview ke sementara sebelum diterapkan. */
    fun cacheForRestore(bytes: ByteArray): File {
        val dir = File(context.cacheDir, "restore").apply { mkdirs() }
        val f = File(dir, "pending.tfbackup")
        f.writeBytes(bytes)
        return f
    }

    /**
     * Terapkan restore ke Room. HARUS dipanggil setelah konfirmasi pengguna.
     * @param mode MERGE: lewati ID yang sudah ada; REPLACE: data tersinkron
     * yang tidak ada di backup dihapus (perubahan lokal tertahan tetap aman).
     */
    suspend fun applyRestore(
        uid: String,
        file: File,
        passphrase: CharArray,
        mode: RestoreMode,
    ): AppResult<Int> {
        val envelopeJson = try {
            crypto.decryptWithPassword(file.readBytes(), passphrase).decodeToString()
        } catch (t: Throwable) {
            return AppResult.Failure(t.message ?: "Restore gagal.", t)
        }
        val dtoResult = codec.parseEnvelope(envelopeJson) { crypto.sha256Hex(it.toByteArray()) }
        val dto = dtoResult.dataOrNull()
            ?: return AppResult.Failure((dtoResult as AppResult.Failure).message)
        val issues = codec.verifyRelations(dto)
        if (issues.isNotEmpty()) {
            return AppResult.Failure("Ada masalah relasi data pada backup: ${issues.first()}")
        }

        return appResult("Restore gagal ditulis.") {
            var written = 0
            val timestamp = System.currentTimeMillis()
            val outbox = db.outboxDao()

            fun queue(type: String, id: String, op: String = SyncOps.UPSERT) =
                OutboxEntity(entityType = type, entityId = id, op = op, enqueuedAt = timestamp)

            db.withTransaction {
                val replace = mode == RestoreMode.REPLACE

                // --- REPLACE: tandai hapus data tersinkron yang tidak ada di backup.
                if (replace) {
                    fun List<String>.notInBackup(ids: Set<String>) = filter { it !in ids }
                    val accIds = dto.accounts.map { it.id }.toSet()
                    accountDaoSynced().notInBackup(accIds).forEach {
                        softDelete(SyncEntityTypes.ACCOUNT, it, timestamp)
                    }
                    val catIds = dto.categories.map { it.id }.toSet()
                    categoryDaoSynced().notInBackup(catIds).forEach {
                        softDelete(SyncEntityTypes.CATEGORY, it, timestamp)
                    }
                    val txIds = dto.transactions.map { it.id }.toSet()
                    transactionDaoSynced().notInBackup(txIds).forEach {
                        softDelete(SyncEntityTypes.TRANSACTION, it, timestamp)
                    }
                    val budgetIds = dto.budgets.map { it.id }.toSet()
                    budgetDaoSynced().notInBackup(budgetIds).forEach {
                        softDelete(SyncEntityTypes.BUDGET, it, timestamp)
                    }
                    val goalIds = dto.savingsGoals.map { it.id }.toSet()
                    goalDaoSynced().notInBackup(goalIds).forEach {
                        softDelete(SyncEntityTypes.SAVINGS_GOAL, it, timestamp)
                    }
                    val contributionIds = dto.savingsContributions.map { it.id }.toSet()
                    contributionDaoSynced().notInBackup(contributionIds).forEach {
                        softDelete(SyncEntityTypes.SAVINGS_CONTRIBUTION, it, timestamp)
                    }
                    val debtIds = dto.debts.map { it.id }.toSet()
                    debtDaoSynced().notInBackup(debtIds).forEach {
                        softDelete(SyncEntityTypes.DEBT, it, timestamp)
                    }
                    val debtPaymentIds = dto.debtPayments.map { it.id }.toSet()
                    debtPaymentDaoSynced().notInBackup(debtPaymentIds).forEach {
                        softDelete(SyncEntityTypes.DEBT_PAYMENT, it, timestamp)
                    }
                    val receivableIds = dto.receivables.map { it.id }.toSet()
                    receivableDaoSynced().notInBackup(receivableIds).forEach {
                        softDelete(SyncEntityTypes.RECEIVABLE, it, timestamp)
                    }
                    val receivablePaymentIds = dto.receivablePayments.map { it.id }.toSet()
                    receivablePaymentDaoSynced().notInBackup(receivablePaymentIds).forEach {
                        softDelete(SyncEntityTypes.RECEIVABLE_PAYMENT, it, timestamp)
                    }
                    val billIds = dto.bills.map { it.id }.toSet()
                    billDaoSynced().notInBackup(billIds).forEach {
                        softDelete(SyncEntityTypes.BILL, it, timestamp)
                    }
                    val subIds = dto.subscriptions.map { it.id }.toSet()
                    subscriptionDaoSynced().notInBackup(subIds).forEach {
                        softDelete(SyncEntityTypes.SUBSCRIPTION, it, timestamp)
                    }
                    val recurringIds = dto.recurringTransactions.map { it.id }.toSet()
                    recurringDaoSynced().notInBackup(recurringIds).forEach {
                        softDelete(SyncEntityTypes.RECURRING, it, timestamp)
                    }
                }

                // --- Tulis setiap koleksi (MERGE: lewati ID yang sudah ada).
                for (item in dto.accounts) {
                    if (mode == RestoreMode.MERGE && db.accountDao().getByIdRaw(item.id) != null) continue
                    db.accountDao().upsert(item.toEntity(uid))
                    outbox.enqueue(queue(SyncEntityTypes.ACCOUNT, item.id))
                    written++
                }
                for (item in dto.categories) {
                    if (mode == RestoreMode.MERGE && db.categoryDao().getByIdRaw(item.id) != null) continue
                    db.categoryDao().upsert(item.toEntity(uid))
                    outbox.enqueue(queue(SyncEntityTypes.CATEGORY, item.id))
                    written++
                }
                for (item in dto.transactions) {
                    if (mode == RestoreMode.MERGE && db.transactionDao().getByIdRaw(item.id) != null) continue
                    db.transactionDao().upsert(item.toEntity(uid))
                    outbox.enqueue(queue(SyncEntityTypes.TRANSACTION, item.id))
                    written++
                }
                for (item in dto.budgets) {
                    if (mode == RestoreMode.MERGE && db.budgetDao().getByIdRaw(item.id) != null) continue
                    db.budgetDao().upsert(item.toEntity(uid))
                    outbox.enqueue(queue(SyncEntityTypes.BUDGET, item.id))
                    written++
                }
                for (item in dto.savingsGoals) {
                    if (mode == RestoreMode.MERGE && db.savingsGoalDao().getByIdRaw(item.id) != null) continue
                    db.savingsGoalDao().upsert(item.toEntity(uid))
                    outbox.enqueue(queue(SyncEntityTypes.SAVINGS_GOAL, item.id))
                    written++
                }
                for (item in dto.savingsContributions) {
                    if (mode == RestoreMode.MERGE && db.savingsContributionDao().getByIdRaw(item.id) != null) continue
                    db.savingsContributionDao().upsert(item.toEntity(uid))
                    outbox.enqueue(queue(SyncEntityTypes.SAVINGS_CONTRIBUTION, item.id))
                    written++
                }
                for (item in dto.debts) {
                    if (mode == RestoreMode.MERGE && db.debtDao().getByIdRaw(item.id) != null) continue
                    db.debtDao().upsert(item.toEntity(uid))
                    outbox.enqueue(queue(SyncEntityTypes.DEBT, item.id))
                    written++
                }
                for (item in dto.debtPayments) {
                    if (mode == RestoreMode.MERGE && db.debtPaymentDao().getByIdRaw(item.id) != null) continue
                    db.debtPaymentDao().upsert(item.toEntity(uid))
                    outbox.enqueue(queue(SyncEntityTypes.DEBT_PAYMENT, item.id))
                    written++
                }
                for (item in dto.receivables) {
                    if (mode == RestoreMode.MERGE && db.receivableDao().getByIdRaw(item.id) != null) continue
                    db.receivableDao().upsert(item.toEntity(uid))
                    outbox.enqueue(queue(SyncEntityTypes.RECEIVABLE, item.id))
                    written++
                }
                for (item in dto.receivablePayments) {
                    if (mode == RestoreMode.MERGE && db.receivablePaymentDao().getByIdRaw(item.id) != null) continue
                    db.receivablePaymentDao().upsert(item.toEntity(uid))
                    outbox.enqueue(queue(SyncEntityTypes.RECEIVABLE_PAYMENT, item.id))
                    written++
                }
                for (item in dto.bills) {
                    if (mode == RestoreMode.MERGE && db.billDao().getByIdRaw(item.id) != null) continue
                    db.billDao().upsert(item.toEntity(uid))
                    outbox.enqueue(queue(SyncEntityTypes.BILL, item.id))
                    written++
                }
                for (item in dto.subscriptions) {
                    if (mode == RestoreMode.MERGE && db.subscriptionDao().getByIdRaw(item.id) != null) continue
                    db.subscriptionDao().upsert(item.toEntity(uid))
                    outbox.enqueue(queue(SyncEntityTypes.SUBSCRIPTION, item.id))
                    written++
                }
                for (item in dto.recurringTransactions) {
                    if (mode == RestoreMode.MERGE && db.recurringDao().getByIdRaw(item.id) != null) continue
                    db.recurringDao().upsert(item.toEntity(uid))
                    outbox.enqueue(queue(SyncEntityTypes.RECURRING, item.id))
                    written++
                }
            }
            syncScheduler.requestSync()
            auditLogRepository.log(uid, AuditEvent.BACKUP_RESTORED, "Restore selesai ($written item).")
            written
        }
    }

    // ------------------------------------------------------- helper internal

    private suspend fun accountDaoSynced() = db.accountDao().getSyncedIds()
    private suspend fun categoryDaoSynced() = db.categoryDao().getSyncedIds()
    private suspend fun transactionDaoSynced() = db.transactionDao().getSyncedIds()
    private suspend fun budgetDaoSynced() = db.budgetDao().getSyncedIds()
    private suspend fun goalDaoSynced() = db.savingsGoalDao().getSyncedIds()
    private suspend fun contributionDaoSynced() = db.savingsContributionDao().getSyncedIds()
    private suspend fun debtDaoSynced() = db.debtDao().getSyncedIds()
    private suspend fun debtPaymentDaoSynced() = db.debtPaymentDao().getSyncedIds()
    private suspend fun receivableDaoSynced() = db.receivableDao().getSyncedIds()
    private suspend fun receivablePaymentDaoSynced() = db.receivablePaymentDao().getSyncedIds()
    private suspend fun billDaoSynced() = db.billDao().getSyncedIds()
    private suspend fun subscriptionDaoSynced() = db.subscriptionDao().getSyncedIds()
    private suspend fun recurringDaoSynced() = db.recurringDao().getSyncedIds()

    /** Hapus lunak data tersinkron (tombstone) + antrean DELETE cloud. */
    private suspend fun softDelete(entityType: String, id: String, timestamp: Long) {
        when (entityType) {
            SyncEntityTypes.ACCOUNT -> db.accountDao().getByIdRaw(id)?.let {
                db.accountDao().upsert(it.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                db.outboxDao().enqueue(OutboxEntity(entityType = entityType, entityId = id, op = SyncOps.DELETE, enqueuedAt = timestamp))
            }
            SyncEntityTypes.CATEGORY -> db.categoryDao().getByIdRaw(id)?.let {
                db.categoryDao().upsert(it.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                db.outboxDao().enqueue(OutboxEntity(entityType = entityType, entityId = id, op = SyncOps.DELETE, enqueuedAt = timestamp))
            }
            SyncEntityTypes.TRANSACTION -> db.transactionDao().getByIdRaw(id)?.let {
                db.transactionDao().upsert(it.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                db.outboxDao().enqueue(OutboxEntity(entityType = entityType, entityId = id, op = SyncOps.DELETE, enqueuedAt = timestamp))
            }
            SyncEntityTypes.BUDGET -> db.budgetDao().getByIdRaw(id)?.let {
                db.budgetDao().upsert(it.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                db.outboxDao().enqueue(OutboxEntity(entityType = entityType, entityId = id, op = SyncOps.DELETE, enqueuedAt = timestamp))
            }
            SyncEntityTypes.SAVINGS_GOAL -> db.savingsGoalDao().getByIdRaw(id)?.let {
                db.savingsGoalDao().upsert(it.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                db.outboxDao().enqueue(OutboxEntity(entityType = entityType, entityId = id, op = SyncOps.DELETE, enqueuedAt = timestamp))
            }
            SyncEntityTypes.SAVINGS_CONTRIBUTION -> db.savingsContributionDao().getByIdRaw(id)?.let {
                db.savingsContributionDao().upsert(it.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                db.outboxDao().enqueue(OutboxEntity(entityType = entityType, entityId = id, op = SyncOps.DELETE, enqueuedAt = timestamp))
            }
            SyncEntityTypes.DEBT -> db.debtDao().getByIdRaw(id)?.let {
                db.debtDao().upsert(it.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                db.outboxDao().enqueue(OutboxEntity(entityType = entityType, entityId = id, op = SyncOps.DELETE, enqueuedAt = timestamp))
            }
            SyncEntityTypes.DEBT_PAYMENT -> db.debtPaymentDao().getByIdRaw(id)?.let {
                db.debtPaymentDao().upsert(it.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                db.outboxDao().enqueue(OutboxEntity(entityType = entityType, entityId = id, op = SyncOps.DELETE, enqueuedAt = timestamp))
            }
            SyncEntityTypes.RECEIVABLE -> db.receivableDao().getByIdRaw(id)?.let {
                db.receivableDao().upsert(it.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                db.outboxDao().enqueue(OutboxEntity(entityType = entityType, entityId = id, op = SyncOps.DELETE, enqueuedAt = timestamp))
            }
            SyncEntityTypes.RECEIVABLE_PAYMENT -> db.receivablePaymentDao().getByIdRaw(id)?.let {
                db.receivablePaymentDao().upsert(it.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                db.outboxDao().enqueue(OutboxEntity(entityType = entityType, entityId = id, op = SyncOps.DELETE, enqueuedAt = timestamp))
            }
            SyncEntityTypes.BILL -> db.billDao().getByIdRaw(id)?.let {
                db.billDao().upsert(it.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                db.outboxDao().enqueue(OutboxEntity(entityType = entityType, entityId = id, op = SyncOps.DELETE, enqueuedAt = timestamp))
            }
            SyncEntityTypes.SUBSCRIPTION -> db.subscriptionDao().getByIdRaw(id)?.let {
                db.subscriptionDao().upsert(it.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                db.outboxDao().enqueue(OutboxEntity(entityType = entityType, entityId = id, op = SyncOps.DELETE, enqueuedAt = timestamp))
            }
            SyncEntityTypes.RECURRING -> db.recurringDao().getByIdRaw(id)?.let {
                db.recurringDao().upsert(it.copy(deleted = true, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                db.outboxDao().enqueue(OutboxEntity(entityType = entityType, entityId = id, op = SyncOps.DELETE, enqueuedAt = timestamp))
            }
        }
    }

    // ------------------------------------------------- DTO -> Entity mapper

    private fun AccountDto.toEntity(ownerId: String) = AccountEntity(
        id = id, ownerId = ownerId, name = name, type = type,
        balanceStart = balanceStart, balanceCurrent = balanceCurrent,
        isActive = isActive, lowBalanceThreshold = lowBalanceThreshold,
        createdAt = createdAtEpochMillis, updatedAt = updatedAtEpochMillis,
        syncStatus = SyncStatus.PENDING, deleted = false,
    )

    private fun CategoryDto.toEntity(ownerId: String) = CategoryEntity(
        id = id, ownerId = ownerId, name = name, type = type,
        iconKey = iconKey, colorHex = colorHex, isDefault = isDefault, isActive = isActive,
        createdAt = createdAtEpochMillis, updatedAt = createdAtEpochMillis,
        syncStatus = SyncStatus.PENDING, deleted = false,
    )

    private fun TransactionDto.toEntity(ownerId: String) = TransactionEntity(
        id = id, ownerId = ownerId, type = type, direction = direction,
        amount = amount, categoryId = categoryId, categoryName = categoryName,
        name = name, accountId = accountId, accountName = accountName,
        counterAccountId = counterAccountId, counterAccountName = counterAccountName,
        transferId = transferId, dateIso = dateIso, timeMinutes = timeMinutes,
        note = note, tags = tags, attachments = attachments,
        splits = splits.map { SplitPartColumn(it.categoryId, it.categoryName, it.amount) },
        reimbursementStatus = reimbursementStatus, reimbursedAmount = reimbursedAmount,
        source = source, createdAt = createdAtEpochMillis, updatedAt = updatedAtEpochMillis,
        externalId = externalId, referenceNumber = referenceNumber, currency = currency,
        importBatchId = importBatchId, sourceFile = sourceFile, providerName = providerName,
        syncStatus = SyncStatus.PENDING, deleted = false,
    )

    private fun BudgetDto.toEntity(ownerId: String) = BudgetEntity(
        id = id, ownerId = ownerId, name = name, period = period,
        amountLimit = amountLimit, categoryId = categoryId, categoryName = categoryName,
        isActive = isActive, lastAlertPeriodKey = lastAlertPeriodKey, lastAlertLevel = lastAlertLevel,
        createdAt = createdAtEpochMillis, updatedAt = updatedAtEpochMillis,
        syncStatus = SyncStatus.PENDING, deleted = false,
    )

    private fun SavingsGoalDto.toEntity(ownerId: String) = SavingsGoalEntity(
        id = id, ownerId = ownerId, name = name,
        targetAmount = targetAmount, savedAmount = savedAmount,
        targetDateIso = targetDateIso, reminder = reminder, customDay = customDay,
        isActive = isActive, createdAt = createdAtEpochMillis, updatedAt = updatedAtEpochMillis,
        syncStatus = SyncStatus.PENDING, deleted = false,
    )

    private fun ContributionDto.toEntity(ownerId: String) = SavingsContributionEntity(
        id = id, goalId = goalId, amount = amount, dateIso = dateIso,
        note = note, linkedTransactionId = linkedTransactionId,
        createdAt = createdAtEpochMillis, updatedAt = createdAtEpochMillis,
        syncStatus = SyncStatus.PENDING, deleted = false,
    )

    private fun DebtDto.toEntity(ownerId: String) = DebtEntity(
        id = id, ownerId = ownerId, personName = personName,
        amountOriginal = amountOriginal, amountRemaining = amountRemaining,
        dueDateIso = dueDateIso, installmentAmount = installmentAmount,
        installmentFrequency = installmentFrequency, status = status, note = note,
        createdAt = createdAtEpochMillis, updatedAt = updatedAtEpochMillis,
        syncStatus = SyncStatus.PENDING, deleted = false,
    )

    private fun DebtPaymentDto.toEntity(ownerId: String) = DebtPaymentEntity(
        id = id, debtId = debtId, amount = amount, dateIso = dateIso,
        note = note, linkedTransactionId = linkedTransactionId,
        createdAt = createdAtEpochMillis, updatedAt = createdAtEpochMillis,
        syncStatus = SyncStatus.PENDING, deleted = false,
    )

    private fun ReceivableDto.toEntity(ownerId: String) = ReceivableEntity(
        id = id, ownerId = ownerId, personName = personName,
        amountOriginal = amountOriginal, amountRemaining = amountRemaining,
        dueDateIso = dueDateIso, status = status, note = note,
        createdAt = createdAtEpochMillis, updatedAt = updatedAtEpochMillis,
        syncStatus = SyncStatus.PENDING, deleted = false,
    )

    private fun ReceivablePaymentDto.toEntity(ownerId: String) = ReceivablePaymentEntity(
        id = id, receivableId = receivableId, amount = amount, dateIso = dateIso,
        note = note, linkedTransactionId = linkedTransactionId,
        createdAt = createdAtEpochMillis, updatedAt = createdAtEpochMillis,
        syncStatus = SyncStatus.PENDING, deleted = false,
    )

    private fun BillDto.toEntity(ownerId: String) = BillEntity(
        id = id, ownerId = ownerId, name = name, amount = amount,
        dueDayOfMonth = dueDayOfMonth, remindDaysBefore = remindDaysBefore,
        remindOnDueDate = remindOnDueDate, autoAccountId = autoAccountId,
        autoCategoryId = autoCategoryId, isActive = isActive,
        lastPaidPeriod = lastPaidPeriod, note = "",
        createdAt = createdAtEpochMillis, updatedAt = updatedAtEpochMillis,
        syncStatus = SyncStatus.PENDING, deleted = false,
    )

    private fun SubscriptionDto.toEntity(ownerId: String) = SubscriptionEntity(
        id = id, ownerId = ownerId, name = name, amount = amount,
        cycle = cycle, nextBillingDateIso = nextBillingDateIso,
        remindDaysBefore = remindDaysBefore, categoryId = categoryId,
        isActive = isActive, note = note,
        createdAt = createdAtEpochMillis, updatedAt = updatedAtEpochMillis,
        syncStatus = SyncStatus.PENDING, deleted = false,
    )

    private fun RecurringDto.toEntity(ownerId: String) = RecurringTransactionEntity(
        id = id, ownerId = ownerId, name = name, type = type, amount = amount,
        categoryId = categoryId, categoryName = categoryName,
        accountId = accountId, accountName = accountName, note = note,
        frequency = frequency, nextRunDateIso = nextRunDateIso, lastRunDateIso = lastRunDateIso,
        isActive = isActive, createdAt = createdAtEpochMillis, updatedAt = updatedAtEpochMillis,
        syncStatus = SyncStatus.PENDING, deleted = false,
    )
}

enum class RestoreMode { MERGE, REPLACE }
