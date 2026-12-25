package com.fantrative.transactionflow.data.backup

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Bill
import com.fantrative.transactionflow.domain.model.Budget
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.Debt
import com.fantrative.transactionflow.domain.model.DebtPayment
import com.fantrative.transactionflow.domain.model.Receivable
import com.fantrative.transactionflow.domain.model.ReceivablePayment
import com.fantrative.transactionflow.domain.model.RecurringTransaction
import com.fantrative.transactionflow.domain.model.SavingsContribution
import com.fantrative.transactionflow.domain.model.SavingsGoal
import com.fantrative.transactionflow.domain.model.Subscription
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.UserProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Amplop berkas backup (sebelum dienkripsi). */
@Serializable
data class BackupEnvelope(
    val magic: String = "TFBACKUP",
    val version: Int = 1,
    val checksum: String,
    val createdAtEpochMillis: Long,
    val itemCount: Int,
    val payload: String,
)

/** Hasil pembuatan payload backup. */
data class BuiltBackup(
    val envelopeJson: String,
    val itemCount: Int,
    val checksum: String,
)

/** Pratinjau restore untuk konfirmasi pengguna. */
data class BackupPreview(
    val createdAtEpochMillis: Long,
    val itemCount: Int,
    val accountCount: Int,
    val transactionCount: Int,
    val budgetCount: Int,
    val savingsGoalCount: Int,
    val debtCount: Int,
    val receivableCount: Int,
    val billCount: Int,
    val subscriptionCount: Int,
    val recurringCount: Int,
    val categoryCount: Int,
    val email: String,
    val issues: List<String>,
)

/**
 * Kodek backup: domain -> DTO -> JSON -> amplop (dengan checksum SHA-256)
 * dan sebaliknya. Integritas divalidasi ulang saat restore.
 */
@Singleton
class BackupCodec @Inject constructor() {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun buildPayload(
        profile: UserProfile?,
        accounts: List<Account>,
        categories: List<Category>,
        transactions: List<Transaction>,
        budgets: List<Budget>,
        goals: List<SavingsGoal>,
        contributions: List<SavingsContribution>,
        debts: List<Debt>,
        debtPayments: List<DebtPayment>,
        receivables: List<Receivable>,
        receivablePayments: List<ReceivablePayment>,
        bills: List<Bill>,
        subscriptions: List<Subscription>,
        recurring: List<RecurringTransaction>,
        checksumFn: (String) -> String,
    ): BuiltBackup {
        val dto = BackupDtoV1(
            createdAtEpochMillis = System.currentTimeMillis(),
            profile = profile?.let {
                ProfileDto(it.displayName, it.email, it.photoUrl, it.createdAt)
            },
            accounts = accounts.map {
                AccountDto(
                    it.id, it.name, it.type.name, it.balanceStart, it.balanceCurrent,
                    it.isActive, it.lowBalanceThreshold, it.createdAt, it.updatedAt,
                )
            },
            categories = categories.map {
                CategoryDto(it.id, it.name, it.type.name, it.iconKey, it.colorHex, it.isDefault, it.isActive, it.createdAt)
            },
            transactions = transactions.map {
                TransactionDto(
                    id = it.id, type = it.type.name, direction = it.direction?.name,
                    amount = it.amount, categoryId = it.categoryId, categoryName = it.categoryName,
                    name = it.name, accountId = it.accountId, accountName = it.accountName,
                    counterAccountId = it.counterAccountId, counterAccountName = it.counterAccountName,
                    transferId = it.transferId, dateIso = it.date.toString(),
                    timeMinutes = it.time.hour * 60 + it.time.minute, note = it.note,
                    tags = it.tags, attachments = it.attachments,
                    splits = it.splits.map { s -> SplitDto(s.categoryId, s.categoryName, s.amount) },
                    reimbursementStatus = it.reimbursementStatus.name,
                    reimbursedAmount = it.reimbursedAmount, source = it.source.name,
                    createdAtEpochMillis = it.createdAt, updatedAtEpochMillis = it.updatedAt,
                    externalId = it.externalId, referenceNumber = it.referenceNumber,
                    currency = it.currency, importBatchId = it.importBatchId,
                    sourceFile = it.sourceFile, providerName = it.providerName,
                )
            },
            budgets = budgets.map {
                BudgetDto(
                    it.id, it.name, it.period.name, it.amountLimit, it.categoryId,
                    it.categoryName, it.isActive, it.lastAlertPeriodKey, it.lastAlertLevel.name,
                    it.createdAt, it.updatedAt,
                )
            },
            savingsGoals = goals.map {
                SavingsGoalDto(
                    it.id, it.name, it.targetAmount, it.savedAmount, it.targetDate?.toString(),
                    it.reminder.name, it.customDay, it.isActive, it.createdAt, it.updatedAt,
                )
            },
            savingsContributions = contributions.map {
                ContributionDto(it.id, it.goalId, it.amount, it.date.toString(), it.note, it.linkedTransactionId, it.createdAt)
            },
            debts = debts.map {
                DebtDto(
                    it.id, it.personName, it.amountOriginal, it.amountRemaining,
                    it.dueDate?.toString(), it.installmentAmount, it.installmentFrequency.name,
                    it.status.name, it.note, it.createdAt, it.updatedAt,
                )
            },
            debtPayments = debtPayments.map {
                DebtPaymentDto(it.id, it.debtId, it.amount, it.date.toString(), it.note, it.linkedTransactionId, it.createdAt)
            },
            receivables = receivables.map {
                ReceivableDto(
                    it.id, it.personName, it.amountOriginal, it.amountRemaining,
                    it.dueDate?.toString(), it.status.name, it.note, it.createdAt, it.updatedAt,
                )
            },
            receivablePayments = receivablePayments.map {
                ReceivablePaymentDto(it.id, it.receivableId, it.amount, it.date.toString(), it.note, it.linkedTransactionId, it.createdAt)
            },
            bills = bills.map {
                BillDto(
                    it.id, it.name, it.amount, it.dueDayOfMonth, it.remindDaysBefore,
                    it.remindOnDueDate, it.autoAccountId, it.autoCategoryId, it.isActive,
                    it.lastPaidPeriod, it.createdAt, it.updatedAt,
                )
            },
            subscriptions = subscriptions.map {
                SubscriptionDto(
                    it.id, it.name, it.amount, it.cycle.name, it.nextBillingDate.toString(),
                    it.remindDaysBefore, it.categoryId, it.isActive, it.note, it.createdAt, it.updatedAt,
                )
            },
            recurringTransactions = recurring.map {
                RecurringDto(
                    it.id, it.name, it.type.name, it.amount, it.categoryId, it.categoryName,
                    it.accountId, it.accountName, it.note, it.frequency.name,
                    it.nextRunDate.toString(), it.lastRunDate?.toString(), it.isActive,
                    it.createdAt, it.updatedAt,
                )
            },
        )
        val payload = json.encodeToString(BackupDtoV1.serializer(), dto)
        val checksum = checksumFn(payload)
        val envelope = BackupEnvelope(
            checksum = checksum,
            createdAtEpochMillis = dto.createdAtEpochMillis,
            itemCount = dto.totalItemCount(),
            payload = payload,
        )
        return BuiltBackup(
            envelopeJson = json.encodeToString(BackupEnvelope.serializer(), envelope),
            itemCount = envelope.itemCount,
            checksum = checksum,
        )
    }

    fun parseEnvelope(
        envelopeJson: String,
        checksumFn: (String) -> String,
    ): AppResult<BackupDtoV1> = try {
        val envelope = json.decodeFromString(BackupEnvelope.serializer(), envelopeJson)
        require(envelope.magic == "TFBACKUP") { "Berkas bukan backup Transaction Flow." }
        require(envelope.version == 1) { "Versi berkas backup tidak didukung." }
        val actualChecksum = checksumFn(envelope.payload)
        require(actualChecksum == envelope.checksum) {
            "Integritas berkas backup GAGAL (checksum tidak cocok). Berkas mungkin rusak atau diubah."
        }
        AppResult.Success(
            json.decodeFromString(BackupDtoV1.serializer(), envelope.payload)
        )
    } catch (t: Throwable) {
        AppResult.Failure(t.message ?: "Berkas backup tidak valid.", t)
    }

    /** Pemeriksaan hubungan antar-data sebelum restore. */
    fun verifyRelations(dto: BackupDtoV1): List<String> {
        val issues = mutableListOf<String>()
        val accountIds = dto.accounts.map { it.id }.toSet()
        val categoryIds = dto.categories.map { it.id }.toSet()
        val goalIds = dto.savingsGoals.map { it.id }.toSet()
        val debtIds = dto.debts.map { it.id }.toSet()
        val receivableIds = dto.receivables.map { it.id }.toSet()

        dto.transactions.filter { it.accountId !in accountIds }.take(3).forEach {
            issues.add("Transaksi '${it.name}' merujuk akun yang tidak ada di backup.")
        }
        dto.transactions.filter {
            it.type == "TRANSFER" && it.counterAccountId !in accountIds
        }.take(3).forEach {
            issues.add("Transfer '${it.name}' merujuk akun tujuan yang tidak ada di backup.")
        }
        dto.transactions.filter {
            it.type != "TRANSFER" && it.categoryId.isNotBlank() && it.categoryId !in categoryIds && it.categoryId != "adjustment"
        }.take(3).forEach {
            issues.add("Transaksi '${it.name}' merujuk kategori yang tidak ada di backup.")
        }
        // Transfer harus berpasangan.
        val transferGroups = dto.transactions.filter { it.type == "TRANSFER" }
            .groupBy { it.transferId }
        transferGroups.entries
            .filter { it.key.isNotBlank() && it.value.size != 2 }
            .take(3)
            .forEach { (id, items) ->
                issues.add("Transfer '$id' tidak berpasangan (${items.size} entri).")
            }
        dto.savingsContributions.filter { it.goalId !in goalIds }.take(3).forEach {
            issues.add("Kontribusi merujuk target tabungan yang tidak ada.")
        }
        dto.debtPayments.filter { it.debtId !in debtIds }.take(3).forEach {
            issues.add("Pembayaran utang merujuk utang yang tidak ada.")
        }
        dto.receivablePayments.filter { it.receivableId !in receivableIds }.take(3).forEach {
            issues.add("Pembayaran piutang merujuk piutang yang tidak ada.")
        }
        return issues
    }

    fun previewOf(dto: BackupDtoV1, issues: List<String>): BackupPreview = BackupPreview(
        createdAtEpochMillis = dto.createdAtEpochMillis,
        itemCount = dto.totalItemCount(),
        accountCount = dto.accounts.size,
        transactionCount = dto.transactions.size,
        budgetCount = dto.budgets.size,
        savingsGoalCount = dto.savingsGoals.size,
        debtCount = dto.debts.size,
        receivableCount = dto.receivables.size,
        billCount = dto.bills.size,
        subscriptionCount = dto.subscriptions.size,
        recurringCount = dto.recurringTransactions.size,
        categoryCount = dto.categories.size,
        email = dto.profile?.email ?: "",
        issues = issues,
    )
}
