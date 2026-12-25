package com.fantrative.transactionflow.data.local

import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.AccountType
import com.fantrative.transactionflow.domain.model.AuditEvent
import com.fantrative.transactionflow.domain.model.AuditLogEntry
import com.fantrative.transactionflow.domain.model.Bill
import com.fantrative.transactionflow.domain.model.Budget
import com.fantrative.transactionflow.domain.model.BudgetAlertLevel
import com.fantrative.transactionflow.domain.model.BudgetPeriod
import com.fantrative.transactionflow.domain.model.BillingCycle
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.CategoryType
import com.fantrative.transactionflow.domain.model.Debt
import com.fantrative.transactionflow.domain.model.DebtPayment
import com.fantrative.transactionflow.domain.model.DebtStatus
import com.fantrative.transactionflow.domain.model.EntrySource
import com.fantrative.transactionflow.domain.model.Frequency
import com.fantrative.transactionflow.domain.model.Receivable
import com.fantrative.transactionflow.domain.model.ReceivablePayment
import com.fantrative.transactionflow.domain.model.ReceivableStatus
import com.fantrative.transactionflow.domain.model.RecurringTransaction
import com.fantrative.transactionflow.domain.model.ReimbursementStatus
import com.fantrative.transactionflow.domain.model.SavingsContribution
import com.fantrative.transactionflow.domain.model.SavingsGoal
import com.fantrative.transactionflow.domain.model.SavingsReminder
import com.fantrative.transactionflow.domain.model.SplitPart
import com.fantrative.transactionflow.domain.model.Subscription
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.model.TransferDirection
import com.fantrative.transactionflow.domain.model.UserProfile
import java.time.LocalDate
import java.time.LocalTime

/**
 * Mapper dua arah domain <-> entitas Room. Konversi tanggal memakai DateUtils
 * (ISO "yyyy-MM-dd") agar identik dengan format Firestore.
 */
object EntityMappers {

    private fun parseDate(iso: String?): LocalDate =
        iso?.let { DateUtils.parseDateKey(it) } ?: LocalDate.now()

    private fun parseDateOpt(iso: String?): LocalDate? =
        iso?.let { DateUtils.parseDateKey(it) }

    private fun parseTime(minutes: Int): LocalTime = LocalTime.of(
        (minutes / 60).coerceIn(0, 23),
        (minutes % 60).coerceIn(0, 59),
    )

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: default

    // ---------------- Account ----------------

    fun Account.toEntity(syncStatus: String, deleted: Boolean = false): AccountEntity =
        AccountEntity(
            id = id,
            ownerId = ownerId,
            name = name,
            type = type.name,
            balanceStart = balanceStart,
            balanceCurrent = balanceCurrent,
            isActive = isActive,
            lowBalanceThreshold = lowBalanceThreshold,
            createdAt = createdAt,
            updatedAt = updatedAt,
            syncStatus = syncStatus,
            deleted = deleted,
        )

    fun AccountEntity.toDomain(): Account = Account(
        id = id,
        ownerId = ownerId,
        name = name,
        type = enumOr(type, AccountType.OTHER),
        balanceStart = balanceStart,
        balanceCurrent = balanceCurrent,
        isActive = isActive,
        lowBalanceThreshold = lowBalanceThreshold,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    // ---------------- Category ----------------

    fun Category.toEntity(syncStatus: String, deleted: Boolean = false): CategoryEntity =
        CategoryEntity(
            id = id,
            ownerId = ownerId,
            name = name,
            type = type.name,
            iconKey = iconKey,
            colorHex = colorHex,
            isDefault = isDefault,
            isActive = isActive,
            createdAt = createdAt,
            syncStatus = syncStatus,
            deleted = deleted,
        )

    fun CategoryEntity.toDomain(): Category = Category(
        id = id,
        ownerId = ownerId,
        name = name,
        type = enumOr(type, CategoryType.EXPENSE),
        iconKey = iconKey.ifBlank { "category" },
        colorHex = colorHex.ifBlank { "#4F46E5" },
        isDefault = isDefault,
        isActive = isActive,
        createdAt = createdAt,
    )

    // ---------------- Transaction ----------------

    fun Transaction.toEntity(syncStatus: String, deleted: Boolean = false): TransactionEntity =
        TransactionEntity(
            id = id,
            ownerId = ownerId,
            type = type.name,
            direction = direction?.name,
            amount = amount,
            categoryId = categoryId,
            categoryName = categoryName,
            name = name,
            accountId = accountId,
            accountName = accountName,
            counterAccountId = counterAccountId,
            counterAccountName = counterAccountName,
            transferId = transferId,
            dateIso = date.toString(),
            timeMinutes = time.hour * 60 + time.minute,
            note = note,
            tags = tags,
            attachments = attachments,
            splits = splits.map { SplitPartColumn(it.categoryId, it.categoryName, it.amount) },
            reimbursementStatus = reimbursementStatus.name,
            reimbursedAmount = reimbursedAmount,
            source = source.name,
            createdAt = createdAt,
            updatedAt = updatedAt,
            externalId = externalId,
            referenceNumber = referenceNumber,
            currency = currency,
            importBatchId = importBatchId,
            sourceFile = sourceFile,
            providerName = providerName,
            syncStatus = syncStatus,
            deleted = deleted,
        )

    fun TransactionEntity.toDomain(): Transaction = Transaction(
        id = id,
        ownerId = ownerId,
        type = enumOr(type, TransactionType.EXPENSE),
        direction = direction?.let { runCatching { TransferDirection.valueOf(it) }.getOrNull() },
        amount = amount,
        categoryId = categoryId,
        categoryName = categoryName,
        name = name,
        accountId = accountId,
        accountName = accountName,
        counterAccountId = counterAccountId,
        counterAccountName = counterAccountName,
        transferId = transferId,
        date = parseDate(dateIso),
        time = parseTime(timeMinutes),
        note = note,
        tags = tags,
        attachments = attachments,
        splits = splits.map { SplitPart(it.categoryId, it.categoryName, it.amount) },
        reimbursementStatus = enumOr(reimbursementStatus, ReimbursementStatus.NONE),
        reimbursedAmount = reimbursedAmount,
        source = enumOr(source, EntrySource.MANUAL),
        createdAt = createdAt,
        updatedAt = updatedAt,
        externalId = externalId,
        referenceNumber = referenceNumber,
        currency = currency,
        importBatchId = importBatchId,
        sourceFile = sourceFile,
        providerName = providerName,
    )

    // ---------------- Transfer metadata ----------------

    fun TransferEntity.toDomainFields(): Triple<String, String, Long> =
        Triple(fromAccountId, toAccountId, amount)

    // ---------------- Budget ----------------

    fun Budget.toEntity(syncStatus: String, deleted: Boolean = false): BudgetEntity =
        BudgetEntity(
            id = id,
            ownerId = ownerId,
            name = name,
            period = period.name,
            amountLimit = amountLimit,
            categoryId = categoryId,
            categoryName = categoryName,
            isActive = isActive,
            lastAlertPeriodKey = lastAlertPeriodKey,
            lastAlertLevel = lastAlertLevel.name,
            createdAt = createdAt,
            updatedAt = updatedAt,
            syncStatus = syncStatus,
            deleted = deleted,
        )

    fun BudgetEntity.toDomain(): Budget = Budget(
        id = id,
        ownerId = ownerId,
        name = name,
        period = enumOr(period, BudgetPeriod.MONTHLY),
        amountLimit = amountLimit,
        categoryId = categoryId,
        categoryName = categoryName,
        isActive = isActive,
        lastAlertPeriodKey = lastAlertPeriodKey,
        lastAlertLevel = enumOr(lastAlertLevel, BudgetAlertLevel.NONE),
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    // ---------------- Savings ----------------

    fun SavingsGoal.toEntity(syncStatus: String, deleted: Boolean = false): SavingsGoalEntity =
        SavingsGoalEntity(
            id = id,
            ownerId = ownerId,
            name = name,
            targetAmount = targetAmount,
            savedAmount = savedAmount,
            targetDateIso = targetDate?.toString(),
            reminder = reminder.name,
            customDay = customDay,
            isActive = isActive,
            createdAt = createdAt,
            updatedAt = updatedAt,
            syncStatus = syncStatus,
            deleted = deleted,
        )

    fun SavingsGoalEntity.toDomain(): SavingsGoal = SavingsGoal(
        id = id,
        ownerId = ownerId,
        name = name,
        targetAmount = targetAmount,
        savedAmount = savedAmount,
        targetDate = parseDateOpt(targetDateIso),
        reminder = enumOr(reminder, SavingsReminder.NONE),
        customDay = customDay.coerceIn(1, 28),
        isActive = isActive,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    fun SavingsContribution.toEntity(syncStatus: String, deleted: Boolean = false): SavingsContributionEntity =
        SavingsContributionEntity(
            id = id,
            goalId = goalId,
            amount = amount,
            dateIso = date.toString(),
            note = note,
            linkedTransactionId = linkedTransactionId,
            createdAt = createdAt,
            updatedAt = createdAt,
            syncStatus = syncStatus,
            deleted = deleted,
        )

    fun SavingsContributionEntity.toDomain(): SavingsContribution = SavingsContribution(
        id = id,
        goalId = goalId,
        amount = amount,
        date = parseDate(dateIso),
        note = note,
        linkedTransactionId = linkedTransactionId,
        createdAt = createdAt,
    )

    // ---------------- Debt ----------------

    fun Debt.toEntity(syncStatus: String, deleted: Boolean = false): DebtEntity =
        DebtEntity(
            id = id,
            ownerId = ownerId,
            personName = personName,
            amountOriginal = amountOriginal,
            amountRemaining = amountRemaining,
            dueDateIso = dueDate?.toString(),
            installmentAmount = installmentAmount,
            installmentFrequency = installmentFrequency.name,
            status = status.name,
            note = note,
            createdAt = createdAt,
            updatedAt = updatedAt,
            syncStatus = syncStatus,
            deleted = deleted,
        )

    fun DebtEntity.toDomain(): Debt = Debt(
        id = id,
        ownerId = ownerId,
        personName = personName,
        amountOriginal = amountOriginal,
        amountRemaining = amountRemaining,
        dueDate = parseDateOpt(dueDateIso),
        installmentAmount = installmentAmount,
        installmentFrequency = enumOr(installmentFrequency, Frequency.MONTHLY),
        status = enumOr(status, DebtStatus.ACTIVE),
        note = note,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    fun DebtPayment.toEntity(syncStatus: String, deleted: Boolean = false): DebtPaymentEntity =
        DebtPaymentEntity(
            id = id,
            debtId = debtId,
            amount = amount,
            dateIso = date.toString(),
            note = note,
            linkedTransactionId = linkedTransactionId,
            createdAt = createdAt,
            updatedAt = createdAt,
            syncStatus = syncStatus,
            deleted = deleted,
        )

    fun DebtPaymentEntity.toDomain(): DebtPayment = DebtPayment(
        id = id,
        debtId = debtId,
        amount = amount,
        date = parseDate(dateIso),
        note = note,
        linkedTransactionId = linkedTransactionId,
        createdAt = createdAt,
    )

    // ---------------- Receivable ----------------

    fun Receivable.toEntity(syncStatus: String, deleted: Boolean = false): ReceivableEntity =
        ReceivableEntity(
            id = id,
            ownerId = ownerId,
            personName = personName,
            amountOriginal = amountOriginal,
            amountRemaining = amountRemaining,
            dueDateIso = dueDate?.toString(),
            status = status.name,
            note = note,
            createdAt = createdAt,
            updatedAt = updatedAt,
            syncStatus = syncStatus,
            deleted = deleted,
        )

    fun ReceivableEntity.toDomain(): Receivable = Receivable(
        id = id,
        ownerId = ownerId,
        personName = personName,
        amountOriginal = amountOriginal,
        amountRemaining = amountRemaining,
        dueDate = parseDateOpt(dueDateIso),
        status = enumOr(status, ReceivableStatus.ACTIVE),
        note = note,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    fun ReceivablePayment.toEntity(syncStatus: String, deleted: Boolean = false): ReceivablePaymentEntity =
        ReceivablePaymentEntity(
            id = id,
            receivableId = receivableId,
            amount = amount,
            dateIso = date.toString(),
            note = note,
            linkedTransactionId = linkedTransactionId,
            createdAt = createdAt,
            updatedAt = createdAt,
            syncStatus = syncStatus,
            deleted = deleted,
        )

    fun ReceivablePaymentEntity.toDomain(): ReceivablePayment = ReceivablePayment(
        id = id,
        receivableId = receivableId,
        amount = amount,
        date = parseDate(dateIso),
        note = note,
        linkedTransactionId = linkedTransactionId,
        createdAt = createdAt,
    )

    // ---------------- Bill ----------------

    fun Bill.toEntity(syncStatus: String, deleted: Boolean = false): BillEntity =
        BillEntity(
            id = id,
            ownerId = ownerId,
            name = name,
            amount = amount,
            dueDayOfMonth = dueDayOfMonth,
            remindDaysBefore = remindDaysBefore,
            remindOnDueDate = remindOnDueDate,
            autoAccountId = autoAccountId,
            autoCategoryId = autoCategoryId,
            isActive = isActive,
            lastPaidPeriod = lastPaidPeriod,
            note = note,
            createdAt = createdAt,
            updatedAt = updatedAt,
            syncStatus = syncStatus,
            deleted = deleted,
        )

    fun BillEntity.toDomain(): Bill = Bill(
        id = id,
        ownerId = ownerId,
        name = name,
        amount = amount,
        dueDayOfMonth = dueDayOfMonth.coerceIn(1, 31),
        remindDaysBefore = remindDaysBefore,
        remindOnDueDate = remindOnDueDate,
        autoAccountId = autoAccountId,
        autoCategoryId = autoCategoryId,
        isActive = isActive,
        lastPaidPeriod = lastPaidPeriod,
        note = note,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    // ---------------- Subscription ----------------

    fun Subscription.toEntity(syncStatus: String, deleted: Boolean = false): SubscriptionEntity =
        SubscriptionEntity(
            id = id,
            ownerId = ownerId,
            name = name,
            amount = amount,
            cycle = cycle.name,
            nextBillingDateIso = nextBillingDate.toString(),
            remindDaysBefore = remindDaysBefore,
            categoryId = categoryId,
            isActive = isActive,
            note = note,
            createdAt = createdAt,
            updatedAt = updatedAt,
            syncStatus = syncStatus,
            deleted = deleted,
        )

    fun SubscriptionEntity.toDomain(): Subscription = Subscription(
        id = id,
        ownerId = ownerId,
        name = name,
        amount = amount,
        cycle = enumOr(cycle, BillingCycle.MONTHLY),
        nextBillingDate = parseDate(nextBillingDateIso),
        remindDaysBefore = remindDaysBefore,
        categoryId = categoryId,
        isActive = isActive,
        note = note,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    // ---------------- Recurring ----------------

    fun RecurringTransaction.toEntity(syncStatus: String, deleted: Boolean = false): RecurringTransactionEntity =
        RecurringTransactionEntity(
            id = id,
            ownerId = ownerId,
            name = name,
            type = type.name,
            amount = amount,
            categoryId = categoryId,
            categoryName = categoryName,
            accountId = accountId,
            accountName = accountName,
            note = note,
            frequency = frequency.name,
            nextRunDateIso = nextRunDate.toString(),
            lastRunDateIso = lastRunDate?.toString(),
            isActive = isActive,
            createdAt = createdAt,
            updatedAt = updatedAt,
            syncStatus = syncStatus,
            deleted = deleted,
        )

    fun RecurringTransactionEntity.toDomain(): RecurringTransaction = RecurringTransaction(
        id = id,
        ownerId = ownerId,
        name = name,
        type = enumOr(type, TransactionType.EXPENSE),
        amount = amount,
        categoryId = categoryId,
        categoryName = categoryName,
        accountId = accountId,
        accountName = accountName,
        note = note,
        frequency = enumOr(frequency, Frequency.MONTHLY),
        nextRunDate = parseDate(nextRunDateIso),
        lastRunDate = parseDateOpt(lastRunDateIso),
        isActive = isActive,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    // ---------------- Profile & Audit ----------------

    fun UserProfile.toEntity(syncStatus: String, deleted: Boolean = false): UserProfileEntity =
        UserProfileEntity(
            uid = uid,
            displayName = displayName,
            email = email,
            photoUrl = photoUrl,
            emailVerified = emailVerified,
            phoneNumber = phoneNumber,
            isAnonymous = isAnonymous,
            createdAt = createdAt,
            lastLoginAt = lastLoginAt,
            updatedAt = lastLoginAt,
            syncStatus = syncStatus,
            deleted = deleted,
        )

    fun UserProfileEntity.toDomain(): UserProfile = UserProfile(
        uid = uid,
        displayName = displayName,
        email = email,
        photoUrl = photoUrl,
        emailVerified = emailVerified,
        phoneNumber = phoneNumber,
        isAnonymous = isAnonymous,
        createdAt = createdAt,
        lastLoginAt = lastLoginAt,
    )

    fun AuditLogEntry.toEntity(syncStatus: String): AuditLogEntity = AuditLogEntity(
        id = id,
        ownerId = ownerId,
        event = event.name,
        message = message,
        createdAt = createdAt,
        updatedAt = createdAt,
        syncStatus = syncStatus,
        deleted = false,
    )

    fun AuditLogEntity.toDomain(): AuditLogEntry = AuditLogEntry(
        id = id,
        ownerId = ownerId,
        event = enumOr(event, AuditEvent.UNKNOWN),
        message = message,
        createdAt = createdAt,
    )
}
