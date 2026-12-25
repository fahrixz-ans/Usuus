package com.fantrative.transactionflow.data.firebase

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
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import java.time.LocalDate
import java.time.LocalTime

/**
 * Mapper dua arah domain <-> dokumen Firestore. Nama field selaras dengan
 * firestore.rules dan firestore.indexes.json.
 *
 * Konvensi timestamp (offline-first):
 * - createdAt/updatedAt = epochMillis ASLI dari perangkat yang mencatat
 *   (waktu transaksi pengguna dipertahankan, tidak diubah server).
 * - syncedAt = FieldValue.serverTimestamp() — waktu server MENERIMA data.
 */
object FirestoreMappers {

    private fun DocumentSnapshot.long(field: String): Long =
        (getLong(field) ?: ((get(field) as? Number)?.toLong())) ?: 0L

    private fun DocumentSnapshot.int(field: String): Int =
        (getLong(field) ?: 0L).toInt()

    private fun DocumentSnapshot.str(field: String): String = getString(field) ?: ""

    private fun DocumentSnapshot.bool(field: String): Boolean = getBoolean(field) ?: false

    private fun DocumentSnapshot.optStr(field: String): String? =
        getString(field)?.takeIf { it.isNotBlank() }

    private fun DocumentSnapshot.instant(field: String): Long =
        (get(field) as? com.google.firebase.Timestamp)?.toDate()?.time
            ?: (getLong(field) ?: 0L)

    private fun DocumentSnapshot.dateIso(field: String): LocalDate =
        runCatching { LocalDate.parse(str(field)) }.getOrDefault(LocalDate.now())

    private fun DocumentSnapshot.optDateIso(field: String): LocalDate? =
        optStr(field)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    private fun DocumentSnapshot.timeMinutes(field: String): LocalTime {
        val minutes = int(field)
        return LocalTime.of((minutes / 60).coerceIn(0, 23), (minutes % 60).coerceIn(0, 59))
    }

    // ---------- Account ----------

    fun accountToMap(a: Account): Map<String, Any?> = buildMap {
        put("ownerId", a.ownerId)
        put("name", a.name)
        put("type", a.type.name)
        put("balanceStart", a.balanceStart)
        put("balanceCurrent", a.balanceCurrent)
        put("isActive", a.isActive)
        put("lowBalanceThreshold", a.lowBalanceThreshold)
        put("createdAt", a.createdAt)
        put("updatedAt", a.updatedAt)
        put("syncedAt", FieldValue.serverTimestamp())
    }

    fun DocumentSnapshot.toAccount(): Account = Account(
        id = id,
        ownerId = str("ownerId"),
        name = str("name"),
        type = enumOr(AccountType.OTHER),
        balanceStart = long("balanceStart"),
        balanceCurrent = long("balanceCurrent"),
        isActive = bool("isActive"),
        lowBalanceThreshold = long("lowBalanceThreshold"),
        createdAt = instant("createdAt"),
        updatedAt = instant("updatedAt"),
    )

    private inline fun <reified E : Enum<E>> DocumentSnapshot.enumOr(default: E, field: String = "type"): E =
        (getString(field)?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: default)

    // ---------- Transaction ----------

    fun transactionToMap(tx: Transaction): Map<String, Any?> = buildMap {
        put("ownerId", tx.ownerId)
        put("type", tx.type.name)
        put("direction", tx.direction?.name)
        put("amount", tx.amount)
        put("categoryId", tx.categoryId)
        put("categoryName", tx.categoryName)
        put("name", tx.name)
        put("accountId", tx.accountId)
        put("accountName", tx.accountName)
        put("counterAccountId", tx.counterAccountId)
        put("counterAccountName", tx.counterAccountName)
        put("transferId", tx.transferId)
        put("dateIso", tx.date.toString())
        put("timeMinutes", tx.time.hour * 60 + tx.time.minute)
        put("dateEpoch", com.fantrative.transactionflow.core.DateUtils.epochMillis(tx.date))
        put("note", tx.note)
        put("tags", tx.tags)
        put("attachments", tx.attachments)
        put(
            "splits",
            tx.splits.map {
                mapOf(
                    "categoryId" to it.categoryId,
                    "categoryName" to it.categoryName,
                    "amount" to it.amount,
                )
            },
        )
        put("reimbursementStatus", tx.reimbursementStatus.name)
        put("reimbursedAmount", tx.reimbursedAmount)
        put("source", tx.source.name)
        put("createdAt", tx.createdAt)
        put("updatedAt", tx.updatedAt)
        // Metadata hasil impor e-statement (null-safe saat unduh).
        put("externalId", tx.externalId.ifBlank { null })
        put("referenceNumber", tx.referenceNumber.ifBlank { null })
        put("currency", tx.currency)
        put("importBatchId", tx.importBatchId.ifBlank { null })
        put("sourceFile", tx.sourceFile.ifBlank { null })
        put("providerName", tx.providerName.ifBlank { null })
        put("syncedAt", FieldValue.serverTimestamp())
    }

    fun DocumentSnapshot.toTransaction(): Transaction = Transaction(
        id = id,
        ownerId = str("ownerId"),
        type = runCatching { TransactionType.valueOf(str("type")) }.getOrDefault(TransactionType.EXPENSE),
        direction = optStr("direction")?.let { runCatching { TransferDirection.valueOf(it) }.getOrNull() },
        amount = long("amount"),
        categoryId = str("categoryId"),
        categoryName = str("categoryName"),
        name = str("name"),
        accountId = str("accountId"),
        accountName = str("accountName"),
        counterAccountId = str("counterAccountId"),
        counterAccountName = str("counterAccountName"),
        transferId = str("transferId"),
        date = dateIso("dateIso"),
        time = timeMinutes("timeMinutes"),
        note = str("note"),
        tags = (get("tags") as? List<*>)?.filterIsInstance<String>().orEmpty(),
        attachments = (get("attachments") as? List<*>)?.filterIsInstance<String>().orEmpty(),
        splits = (get("splits") as? List<*>).orEmpty().mapNotNull { raw ->
            (raw as? Map<*, *>)?.let { m ->
                SplitPart(
                    categoryId = (m["categoryId"] as? String).orEmpty(),
                    categoryName = (m["categoryName"] as? String).orEmpty(),
                    amount = (m["amount"] as? Long) ?: ((m["amount"] as? Number)?.toLong() ?: 0L),
                )
            }
        },
        reimbursementStatus = optStr("reimbursementStatus")
            ?.let { runCatching { ReimbursementStatus.valueOf(it) }.getOrNull() }
            ?: ReimbursementStatus.NONE,
        reimbursedAmount = long("reimbursedAmount"),
        source = optStr("source")?.let { runCatching { EntrySource.valueOf(it) }.getOrNull() }
            ?: EntrySource.MANUAL,
        createdAt = instant("createdAt"),
        updatedAt = instant("updatedAt"),
        externalId = optStr("externalId").orEmpty(),
        referenceNumber = optStr("referenceNumber").orEmpty(),
        currency = optStr("currency") ?: "IDR",
        importBatchId = optStr("importBatchId").orEmpty(),
        sourceFile = optStr("sourceFile").orEmpty(),
        providerName = optStr("providerName").orEmpty(),
    )

    // ---------- Category ----------

    fun categoryToMap(c: Category): Map<String, Any?> = buildMap {
        put("ownerId", c.ownerId)
        put("name", c.name)
        put("type", c.type.name)
        put("iconKey", c.iconKey)
        put("colorHex", c.colorHex)
        put("isDefault", c.isDefault)
        put("isActive", c.isActive)
        put("createdAt", c.createdAt)
        put("syncedAt", FieldValue.serverTimestamp())
    }

    fun DocumentSnapshot.toCategory(): Category = Category(
        id = id,
        ownerId = str("ownerId"),
        name = str("name"),
        type = runCatching { CategoryType.valueOf(str("type")) }.getOrDefault(CategoryType.EXPENSE),
        iconKey = str("iconKey").ifBlank { "category" },
        colorHex = str("colorHex").ifBlank { "#4F46E5" },
        isDefault = bool("isDefault"),
        isActive = bool("isActive"),
        createdAt = instant("createdAt"),
    )

    // ---------- Budget ----------

    fun budgetToMap(b: Budget): Map<String, Any?> = buildMap {
        put("ownerId", b.ownerId)
        put("name", b.name)
        put("period", b.period.name)
        put("amountLimit", b.amountLimit)
        put("categoryId", b.categoryId)
        put("categoryName", b.categoryName)
        put("isActive", b.isActive)
        put("lastAlertPeriodKey", b.lastAlertPeriodKey)
        put("lastAlertLevel", b.lastAlertLevel.name)
        put("createdAt", b.createdAt)
        put("updatedAt", b.updatedAt)
        put("syncedAt", FieldValue.serverTimestamp())
    }

    fun DocumentSnapshot.toBudget(): Budget = Budget(
        id = id,
        ownerId = str("ownerId"),
        name = str("name"),
        period = runCatching { BudgetPeriod.valueOf(str("period")) }.getOrDefault(BudgetPeriod.MONTHLY),
        amountLimit = long("amountLimit"),
        categoryId = optStr("categoryId"),
        categoryName = str("categoryName"),
        isActive = bool("isActive"),
        lastAlertPeriodKey = str("lastAlertPeriodKey"),
        lastAlertLevel = optStr("lastAlertLevel")
            ?.let { runCatching { BudgetAlertLevel.valueOf(it) }.getOrNull() }
            ?: BudgetAlertLevel.NONE,
        createdAt = instant("createdAt"),
        updatedAt = instant("updatedAt"),
    )

    // ---------- Savings ----------

    fun goalToMap(g: SavingsGoal): Map<String, Any?> = buildMap {
        put("ownerId", g.ownerId)
        put("name", g.name)
        put("targetAmount", g.targetAmount)
        put("savedAmount", g.savedAmount)
        put("targetDateIso", g.targetDate?.toString())
        put("reminder", g.reminder.name)
        put("customDay", g.customDay)
        put("isActive", g.isActive)
        put("createdAt", g.createdAt)
        put("updatedAt", g.updatedAt)
        put("syncedAt", FieldValue.serverTimestamp())
    }

    fun DocumentSnapshot.toSavingsGoal(): SavingsGoal = SavingsGoal(
        id = id,
        ownerId = str("ownerId"),
        name = str("name"),
        targetAmount = long("targetAmount"),
        savedAmount = long("savedAmount"),
        targetDate = optDateIso("targetDateIso"),
        reminder = optStr("reminder")?.let { runCatching { SavingsReminder.valueOf(it) }.getOrNull() }
            ?: SavingsReminder.NONE,
        customDay = int("customDay").coerceIn(1, 28),
        isActive = bool("isActive"),
        createdAt = instant("createdAt"),
        updatedAt = instant("updatedAt"),
    )

    fun contributionToMap(c: SavingsContribution): Map<String, Any?> = buildMap {
        put("goalId", c.goalId)
        put("amount", c.amount)
        put("dateIso", c.date.toString())
        put("note", c.note)
        put("linkedTransactionId", c.linkedTransactionId)
        put("createdAt", c.createdAt)
        put("updatedAt", c.createdAt)
        put("syncedAt", FieldValue.serverTimestamp())
    }

    fun DocumentSnapshot.toContribution(): SavingsContribution = SavingsContribution(
        id = id,
        goalId = str("goalId"),
        amount = long("amount"),
        date = dateIso("dateIso"),
        note = str("note"),
        linkedTransactionId = str("linkedTransactionId"),
        createdAt = instant("createdAt"),
    )

    // ---------- Debt ----------

    fun debtToMap(d: Debt): Map<String, Any?> = buildMap {
        put("ownerId", d.ownerId)
        put("personName", d.personName)
        put("amountOriginal", d.amountOriginal)
        put("amountRemaining", d.amountRemaining)
        put("dueDateIso", d.dueDate?.toString())
        put("installmentAmount", d.installmentAmount)
        put("installmentFrequency", d.installmentFrequency.name)
        put("status", d.status.name)
        put("note", d.note)
        put("createdAt", d.createdAt)
        put("updatedAt", d.updatedAt)
        put("syncedAt", FieldValue.serverTimestamp())
    }

    fun DocumentSnapshot.toDebt(): Debt = Debt(
        id = id,
        ownerId = str("ownerId"),
        personName = str("personName"),
        amountOriginal = long("amountOriginal"),
        amountRemaining = long("amountRemaining"),
        dueDate = optDateIso("dueDateIso"),
        installmentAmount = long("installmentAmount"),
        installmentFrequency = optStr("installmentFrequency")
            ?.let { runCatching { Frequency.valueOf(it) }.getOrNull() }
            ?: Frequency.MONTHLY,
        status = optStr("status")?.let { runCatching { DebtStatus.valueOf(it) }.getOrNull() }
            ?: DebtStatus.ACTIVE,
        note = str("note"),
        createdAt = instant("createdAt"),
        updatedAt = instant("updatedAt"),
    )

    fun debtPaymentToMap(p: DebtPayment): Map<String, Any?> = buildMap {
        put("debtId", p.debtId)
        put("amount", p.amount)
        put("dateIso", p.date.toString())
        put("note", p.note)
        put("linkedTransactionId", p.linkedTransactionId)
        put("createdAt", p.createdAt)
        put("updatedAt", p.createdAt)
        put("syncedAt", FieldValue.serverTimestamp())
    }

    fun DocumentSnapshot.toDebtPayment(): DebtPayment = DebtPayment(
        id = id,
        debtId = str("debtId"),
        amount = long("amount"),
        date = dateIso("dateIso"),
        note = str("note"),
        linkedTransactionId = str("linkedTransactionId"),
        createdAt = instant("createdAt"),
    )

    // ---------- Receivable ----------

    fun receivableToMap(r: Receivable): Map<String, Any?> = buildMap {
        put("ownerId", r.ownerId)
        put("personName", r.personName)
        put("amountOriginal", r.amountOriginal)
        put("amountRemaining", r.amountRemaining)
        put("dueDateIso", r.dueDate?.toString())
        put("status", r.status.name)
        put("note", r.note)
        put("createdAt", r.createdAt)
        put("updatedAt", r.updatedAt)
        put("syncedAt", FieldValue.serverTimestamp())
    }

    fun DocumentSnapshot.toReceivable(): Receivable = Receivable(
        id = id,
        ownerId = str("ownerId"),
        personName = str("personName"),
        amountOriginal = long("amountOriginal"),
        amountRemaining = long("amountRemaining"),
        dueDate = optDateIso("dueDateIso"),
        status = optStr("status")?.let { runCatching { ReceivableStatus.valueOf(it) }.getOrNull() }
            ?: ReceivableStatus.ACTIVE,
        note = str("note"),
        createdAt = instant("createdAt"),
        updatedAt = instant("updatedAt"),
    )

    fun receivablePaymentToMap(p: ReceivablePayment): Map<String, Any?> = buildMap {
        put("receivableId", p.receivableId)
        put("amount", p.amount)
        put("dateIso", p.date.toString())
        put("note", p.note)
        put("linkedTransactionId", p.linkedTransactionId)
        put("createdAt", p.createdAt)
        put("updatedAt", p.createdAt)
        put("syncedAt", FieldValue.serverTimestamp())
    }

    fun DocumentSnapshot.toReceivablePayment(): ReceivablePayment = ReceivablePayment(
        id = id,
        receivableId = str("receivableId"),
        amount = long("amount"),
        date = dateIso("dateIso"),
        note = str("note"),
        linkedTransactionId = str("linkedTransactionId"),
        createdAt = instant("createdAt"),
    )

    // ---------- Bill ----------

    fun billToMap(b: Bill): Map<String, Any?> = buildMap {
        put("ownerId", b.ownerId)
        put("name", b.name)
        put("amount", b.amount)
        put("dueDayOfMonth", b.dueDayOfMonth)
        put("remindDaysBefore", b.remindDaysBefore)
        put("remindOnDueDate", b.remindOnDueDate)
        put("autoAccountId", b.autoAccountId)
        put("autoCategoryId", b.autoCategoryId)
        put("isActive", b.isActive)
        put("lastPaidPeriod", b.lastPaidPeriod)
        put("note", b.note)
        put("createdAt", b.createdAt)
        put("updatedAt", b.updatedAt)
        put("syncedAt", FieldValue.serverTimestamp())
    }

    fun DocumentSnapshot.toBill(): Bill = Bill(
        id = id,
        ownerId = str("ownerId"),
        name = str("name"),
        amount = long("amount"),
        dueDayOfMonth = int("dueDayOfMonth").coerceIn(1, 31),
        remindDaysBefore = int("remindDaysBefore"),
        remindOnDueDate = bool("remindOnDueDate"),
        autoAccountId = str("autoAccountId"),
        autoCategoryId = str("autoCategoryId"),
        isActive = bool("isActive"),
        lastPaidPeriod = str("lastPaidPeriod"),
        note = str("note"),
        createdAt = instant("createdAt"),
        updatedAt = instant("updatedAt"),
    )

    // ---------- Subscription ----------

    fun subscriptionToMap(s: Subscription): Map<String, Any?> = buildMap {
        put("ownerId", s.ownerId)
        put("name", s.name)
        put("amount", s.amount)
        put("cycle", s.cycle.name)
        put("nextBillingDateIso", s.nextBillingDate.toString())
        put("remindDaysBefore", s.remindDaysBefore)
        put("categoryId", s.categoryId)
        put("isActive", s.isActive)
        put("note", s.note)
        put("createdAt", s.createdAt)
        put("updatedAt", s.updatedAt)
        put("syncedAt", FieldValue.serverTimestamp())
    }

    fun DocumentSnapshot.toSubscription(): Subscription = Subscription(
        id = id,
        ownerId = str("ownerId"),
        name = str("name"),
        amount = long("amount"),
        cycle = optStr("cycle")?.let { runCatching { BillingCycle.valueOf(it) }.getOrNull() }
            ?: BillingCycle.MONTHLY,
        nextBillingDate = dateIso("nextBillingDateIso"),
        remindDaysBefore = int("remindDaysBefore"),
        categoryId = str("categoryId"),
        isActive = bool("isActive"),
        note = str("note"),
        createdAt = instant("createdAt"),
        updatedAt = instant("updatedAt"),
    )

    // ---------- Recurring ----------

    fun recurringToMap(r: RecurringTransaction): Map<String, Any?> = buildMap {
        put("ownerId", r.ownerId)
        put("name", r.name)
        put("type", r.type.name)
        put("amount", r.amount)
        put("categoryId", r.categoryId)
        put("categoryName", r.categoryName)
        put("accountId", r.accountId)
        put("accountName", r.accountName)
        put("note", r.note)
        put("frequency", r.frequency.name)
        put("nextRunDateIso", r.nextRunDate.toString())
        put("lastRunDateIso", r.lastRunDate?.toString())
        put("isActive", r.isActive)
        put("createdAt", r.createdAt)
        put("updatedAt", r.updatedAt)
        put("syncedAt", FieldValue.serverTimestamp())
    }

    fun DocumentSnapshot.toRecurring(): RecurringTransaction = RecurringTransaction(
        id = id,
        ownerId = str("ownerId"),
        name = str("name"),
        type = runCatching { TransactionType.valueOf(str("type")) }.getOrDefault(TransactionType.EXPENSE),
        amount = long("amount"),
        categoryId = str("categoryId"),
        categoryName = str("categoryName"),
        accountId = str("accountId"),
        accountName = str("accountName"),
        note = str("note"),
        frequency = optStr("frequency")?.let { runCatching { Frequency.valueOf(it) }.getOrNull() }
            ?: Frequency.MONTHLY,
        nextRunDate = dateIso("nextRunDateIso"),
        lastRunDate = optDateIso("lastRunDateIso"),
        isActive = bool("isActive"),
        createdAt = instant("createdAt"),
        updatedAt = instant("updatedAt"),
    )

    // ---------- Audit ----------

    fun auditToMap(entry: AuditLogEntry): Map<String, Any?> = mapOf(
        "event" to entry.event.name,
        "message" to entry.message,
        "createdAt" to entry.createdAt,
        "updatedAt" to entry.createdAt,
        "syncedAt" to FieldValue.serverTimestamp(),
    )

    fun DocumentSnapshot.toAuditLog(): AuditLogEntry = AuditLogEntry(
        id = id,
        ownerId = str("ownerId"),
        event = optStr("event")?.let { runCatching { AuditEvent.valueOf(it) }.getOrNull() }
            ?: AuditEvent.UNKNOWN,
        message = str("message"),
        createdAt = instant("createdAt"),
    )

    // ---------- Transfer metadata ----------

    fun transferMetaToMap(
        fromAccountId: String,
        fromAccountName: String,
        toAccountId: String,
        toAccountName: String,
        amount: Long,
        dateIso: String,
        outTransactionId: String,
        inTransactionId: String,
        note: String,
        createdAt: Long,
        updatedAt: Long,
    ): Map<String, Any?> = mapOf(
        "fromAccountId" to fromAccountId,
        "fromAccountName" to fromAccountName,
        "toAccountId" to toAccountId,
        "toAccountName" to toAccountName,
        "amount" to amount,
        "dateIso" to dateIso,
        "outTransactionId" to outTransactionId,
        "inTransactionId" to inTransactionId,
        "note" to note,
        "createdAt" to createdAt,
        "updatedAt" to updatedAt,
        "syncedAt" to FieldValue.serverTimestamp(),
    )
}
