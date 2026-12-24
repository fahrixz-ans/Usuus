package com.fantrative.transactionflow.data.backup

import android.content.Context
import com.fantrative.transactionflow.R
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.data.notifications.DeepLinks
import com.fantrative.transactionflow.data.notifications.NotificationHelper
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
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manajer backup & restore:
 * - Backup: seluruh data pengguna -> JSON (dengan checksum SHA-256)
 *   -> AES-256-GCM dengan passphrase -> berkas .tfbackup.
 * - Restore: dekripsi -> verifikasi integritas -> pemeriksaan relasi
 *   -> pratinjau untuk pengguna -> konfirmasi -> tulis ke Firestore.
 * - Mode restore: GABUNGKAN (lewati ID yang sudah ada, anti duplikat)
 *   atau GANTI (hapus koleksi lama lalu tulis ulang).
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firebaseProvider: FirebaseProvider,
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
        val result = com.fantrative.transactionflow.core.appResult("Backup gagal.") {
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
            var fetched = 0
            var emptyYears = 0
            while (emptyYears < 2) {
                val from = LocalDate.of(year, 1, 1)
                val to = LocalDate.of(year, 12, 31)
                val batch = transactionRepository
                    .getTransactionsBetween(uid, from, to).dataOrNull().orEmpty()
                if (batch.isEmpty()) emptyYears++ else {
                    emptyYears = 0
                    transactions += batch
                    fetched += batch.size
                }
                year--
                if (year < 2015) break
            }
            // Kontribusi semua target.
            val contributions = goals.flatMap { goal ->
                val snapshot = savingsGoalRepository.observeContributions(uid, goal.id).first()
                snapshot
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

            // Metadata + audit + notifikasi.
            runCatching {
                val db = firebaseProvider.requireDb()
                db.document(FirestorePaths.backupsMetadata(uid)).collection("entries")
                    .document()
                    .set(
                        mapOf(
                            "fileName" to file.name,
                            "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                            "itemCount" to built.itemCount,
                            "sizeBytes" to file.length(),
                            "encrypted" to true,
                            "checksum" to crypto.sha256Hex(encrypted),
                        )
                    )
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
     * Terapkan restore. HARUS dipanggil setelah konfirmasi pengguna.
     * @param mode MERGE: lewati ID yang sudah ada; REPLACE: ganti seluruh koleksi.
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
            return AppResult.Failure(
                "Ada masalah relasi data pada backup: ${issues.first()}"
            )
        }

        return com.fantrative.transactionflow.core.appResult("Restore gagal ditulis.") {
            val db = firebaseProvider.requireDb()
            var written = 0

            fun nextBatch() = db.batch()
            var batch = nextBatch()
            var ops = 0

            suspend fun commitIfLarge() {
                if (ops >= 400) {
                    batch.commit().await()
                    ops = 0
                    batch = nextBatch()
                }
            }

            suspend fun writeCollection(
                collectionPath: String,
                items: List<Pair<String, Map<String, Any?>>>,
                replace: Boolean,
            ) {
                if (replace) {
                    db.collection(collectionPath).get().await()
                        .documents.forEach { doc -> batch.delete(doc.reference); ops++ }
                }
                val existingIds = if (!replace) {
                    db.collection(collectionPath).get().await().documents.map { it.id }.toSet()
                } else emptySet()
                for ((id, data) in items) {
                    if (!replace && id in existingIds) continue
                    batch.set(db.document("$collectionPath/$id"), data)
                    ops++
                    written++
                    commitIfLarge()
                }
            }

            writeCollection(
                FirestorePaths.accounts(uid),
                dto.accounts.map {
                    it.id to mapOf(
                        "ownerId" to uid, "name" to it.name, "type" to it.type,
                        "balanceStart" to it.balanceStart, "balanceCurrent" to it.balanceCurrent,
                        "isActive" to it.isActive,
                        "lowBalanceThreshold" to it.lowBalanceThreshold,
                        "createdAt" to it.createdAtEpochMillis,
                        "updatedAt" to it.updatedAtEpochMillis,
                    )
                },
                mode == RestoreMode.REPLACE,
            )
            writeCollection(
                FirestorePaths.categories(uid),
                dto.categories.map {
                    it.id to mapOf(
                        "ownerId" to uid, "name" to it.name, "type" to it.type,
                        "iconKey" to it.iconKey, "colorHex" to it.colorHex,
                        "isDefault" to it.isDefault, "isActive" to it.isActive,
                        "createdAt" to it.createdAtEpochMillis,
                    )
                },
                mode == RestoreMode.REPLACE,
            )
            writeCollection(
                FirestorePaths.transactions(uid),
                dto.transactions.map {
                    it.id to mapOf<String, Any?>(
                        "ownerId" to uid, "type" to it.type, "direction" to it.direction,
                        "amount" to it.amount, "categoryId" to it.categoryId,
                        "categoryName" to it.categoryName, "name" to it.name,
                        "accountId" to it.accountId, "accountName" to it.accountName,
                        "counterAccountId" to it.counterAccountId,
                        "counterAccountName" to it.counterAccountName,
                        "transferId" to it.transferId, "dateIso" to it.dateIso,
                        "timeMinutes" to it.timeMinutes,
                        "dateEpoch" to 0L,
                        "note" to it.note, "tags" to it.tags, "attachments" to it.attachments,
                        "splits" to it.splits.map { s ->
                            mapOf(
                                "categoryId" to s.categoryId,
                                "categoryName" to s.categoryName,
                                "amount" to s.amount,
                            )
                        },
                        "reimbursementStatus" to it.reimbursementStatus,
                        "reimbursedAmount" to it.reimbursedAmount,
                        "source" to it.source,
                        "createdAt" to it.createdAtEpochMillis,
                        "updatedAt" to it.updatedAtEpochMillis,
                    )
                },
                mode == RestoreMode.REPLACE,
            )
            writeCollection(
                FirestorePaths.budgets(uid),
                dto.budgets.map {
                    it.id to mapOf<String, Any?>(
                        "ownerId" to uid, "name" to it.name, "period" to it.period,
                        "amountLimit" to it.amountLimit, "categoryId" to it.categoryId,
                        "categoryName" to it.categoryName, "isActive" to it.isActive,
                        "lastAlertPeriodKey" to it.lastAlertPeriodKey,
                        "lastAlertLevel" to it.lastAlertLevel,
                        "createdAt" to it.createdAtEpochMillis,
                        "updatedAt" to it.updatedAtEpochMillis,
                    )
                },
                mode == RestoreMode.REPLACE,
            )
            writeCollection(
                FirestorePaths.savingsGoals(uid),
                dto.savingsGoals.map {
                    it.id to mapOf<String, Any?>(
                        "ownerId" to uid, "name" to it.name, "targetAmount" to it.targetAmount,
                        "savedAmount" to it.savedAmount, "targetDateIso" to it.targetDateIso,
                        "reminder" to it.reminder, "customDay" to it.customDay,
                        "isActive" to it.isActive,
                        "createdAt" to it.createdAtEpochMillis,
                        "updatedAt" to it.updatedAtEpochMillis,
                    )
                },
                mode == RestoreMode.REPLACE,
            )
            dto.savingsContributions.forEach { c ->
                batch.set(
                    db.document(
                        FirestorePaths.savingsContributions(uid, c.goalId) + "/" + c.id
                    ),
                    mapOf(
                        "goalId" to c.goalId, "amount" to c.amount, "dateIso" to c.dateIso,
                        "note" to c.note, "linkedTransactionId" to c.linkedTransactionId,
                        "createdAt" to c.createdAtEpochMillis,
                    )
                )
                written++
                ops++
                commitIfLarge()
            }
            writeCollection(
                FirestorePaths.debts(uid),
                dto.debts.map {
                    it.id to mapOf<String, Any?>(
                        "ownerId" to uid, "personName" to it.personName,
                        "amountOriginal" to it.amountOriginal,
                        "amountRemaining" to it.amountRemaining,
                        "dueDateIso" to it.dueDateIso,
                        "installmentAmount" to it.installmentAmount,
                        "installmentFrequency" to it.installmentFrequency,
                        "status" to it.status, "note" to it.note,
                        "createdAt" to it.createdAtEpochMillis,
                        "updatedAt" to it.updatedAtEpochMillis,
                    )
                },
                mode == RestoreMode.REPLACE,
            )
            dto.debtPayments.forEach { p ->
                batch.set(
                    db.document(FirestorePaths.debtPayments(uid, p.debtId) + "/" + p.id),
                    mapOf(
                        "debtId" to p.debtId, "amount" to p.amount, "dateIso" to p.dateIso,
                        "note" to p.note, "linkedTransactionId" to p.linkedTransactionId,
                        "createdAt" to p.createdAtEpochMillis,
                    )
                )
                written++
                ops++
                commitIfLarge()
            }
            writeCollection(
                FirestorePaths.receivables(uid),
                dto.receivables.map {
                    it.id to mapOf<String, Any?>(
                        "ownerId" to uid, "personName" to it.personName,
                        "amountOriginal" to it.amountOriginal,
                        "amountRemaining" to it.amountRemaining,
                        "dueDateIso" to it.dueDateIso, "status" to it.status, "note" to it.note,
                        "createdAt" to it.createdAtEpochMillis,
                        "updatedAt" to it.updatedAtEpochMillis,
                    )
                },
                mode == RestoreMode.REPLACE,
            )
            dto.receivablePayments.forEach { p ->
                batch.set(
                    db.document(FirestorePaths.receivablePayments(uid, p.receivableId) + "/" + p.id),
                    mapOf(
                        "receivableId" to p.receivableId, "amount" to p.amount,
                        "dateIso" to p.dateIso, "note" to p.note,
                        "linkedTransactionId" to p.linkedTransactionId,
                        "createdAt" to p.createdAtEpochMillis,
                    )
                )
                written++
                ops++
                commitIfLarge()
            }
            writeCollection(
                FirestorePaths.bills(uid),
                dto.bills.map {
                    it.id to mapOf<String, Any?>(
                        "ownerId" to uid, "name" to it.name, "amount" to it.amount,
                        "dueDayOfMonth" to it.dueDayOfMonth,
                        "remindDaysBefore" to it.remindDaysBefore,
                        "remindOnDueDate" to it.remindOnDueDate,
                        "autoAccountId" to it.autoAccountId,
                        "autoCategoryId" to it.autoCategoryId,
                        "isActive" to it.isActive, "lastPaidPeriod" to it.lastPaidPeriod,
                        "createdAt" to it.createdAtEpochMillis,
                        "updatedAt" to it.updatedAtEpochMillis,
                    )
                },
                mode == RestoreMode.REPLACE,
            )
            writeCollection(
                FirestorePaths.subscriptions(uid),
                dto.subscriptions.map {
                    it.id to mapOf<String, Any?>(
                        "ownerId" to uid, "name" to it.name, "amount" to it.amount,
                        "cycle" to it.cycle, "nextBillingDateIso" to it.nextBillingDateIso,
                        "remindDaysBefore" to it.remindDaysBefore, "categoryId" to it.categoryId,
                        "isActive" to it.isActive, "note" to it.note,
                        "createdAt" to it.createdAtEpochMillis,
                        "updatedAt" to it.updatedAtEpochMillis,
                    )
                },
                mode == RestoreMode.REPLACE,
            )
            writeCollection(
                FirestorePaths.recurringTransactions(uid),
                dto.recurringTransactions.map {
                    it.id to mapOf<String, Any?>(
                        "ownerId" to uid, "name" to it.name, "type" to it.type,
                        "amount" to it.amount, "categoryId" to it.categoryId,
                        "categoryName" to it.categoryName, "accountId" to it.accountId,
                        "accountName" to it.accountName, "note" to it.note,
                        "frequency" to it.frequency, "nextRunDateIso" to it.nextRunDateIso,
                        "lastRunDateIso" to it.lastRunDateIso, "isActive" to it.isActive,
                        "createdAt" to it.createdAtEpochMillis,
                        "updatedAt" to it.updatedAtEpochMillis,
                    )
                },
                mode == RestoreMode.REPLACE,
            )
            batch.commit()
            auditLogRepository.log(uid, AuditEvent.BACKUP_RESTORED, "Restore selesai ($written item).")
            written
        }
    }
}

enum class RestoreMode { MERGE, REPLACE }
