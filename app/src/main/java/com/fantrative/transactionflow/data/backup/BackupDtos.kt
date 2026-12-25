package com.fantrative.transactionflow.data.backup

import kotlinx.serialization.Serializable

/**
 * DTO backup versi 1. Semua field primitif agar serialisasi JSON
 * stabil lintas versi aplikasi. Relasi antar data dipertahankan lewat ID.
 */
@Serializable
data class BackupDtoV1(
    val version: Int = 1,
    val createdAtEpochMillis: Long = 0L,
    val profile: ProfileDto? = null,
    val accounts: List<AccountDto> = emptyList(),
    val categories: List<CategoryDto> = emptyList(),
    val transactions: List<TransactionDto> = emptyList(),
    val budgets: List<BudgetDto> = emptyList(),
    val savingsGoals: List<SavingsGoalDto> = emptyList(),
    val savingsContributions: List<ContributionDto> = emptyList(),
    val debts: List<DebtDto> = emptyList(),
    val debtPayments: List<DebtPaymentDto> = emptyList(),
    val receivables: List<ReceivableDto> = emptyList(),
    val receivablePayments: List<ReceivablePaymentDto> = emptyList(),
    val bills: List<BillDto> = emptyList(),
    val subscriptions: List<SubscriptionDto> = emptyList(),
    val recurringTransactions: List<RecurringDto> = emptyList(),
) {
    fun totalItemCount(): Int = accounts.size + categories.size + transactions.size +
        budgets.size + savingsGoals.size + savingsContributions.size + debts.size +
        debtPayments.size + receivables.size + receivablePayments.size + bills.size +
        subscriptions.size + recurringTransactions.size
}

@Serializable
data class ProfileDto(
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val createdAtEpochMillis: Long = 0L,
)

@Serializable
data class AccountDto(
    val id: String,
    val name: String,
    val type: String,
    val balanceStart: Long = 0L,
    val balanceCurrent: Long = 0L,
    val isActive: Boolean = true,
    val lowBalanceThreshold: Long = 0L,
    val createdAtEpochMillis: Long = 0L,
    val updatedAtEpochMillis: Long = 0L,
)

@Serializable
data class CategoryDto(
    val id: String,
    val name: String,
    val type: String,
    val iconKey: String = "category",
    val colorHex: String = "#4F46E5",
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    val createdAtEpochMillis: Long = 0L,
)

@Serializable
data class TransactionDto(
    val id: String,
    val type: String,
    val direction: String? = null,
    val amount: Long,
    val categoryId: String = "",
    val categoryName: String = "",
    val name: String = "",
    val accountId: String,
    val accountName: String = "",
    val counterAccountId: String = "",
    val counterAccountName: String = "",
    val transferId: String = "",
    val dateIso: String,
    val timeMinutes: Int = 0,
    val note: String = "",
    val tags: List<String> = emptyList(),
    val attachments: List<String> = emptyList(),
    val splits: List<SplitDto> = emptyList(),
    val reimbursementStatus: String = "NONE",
    val reimbursedAmount: Long = 0L,
    val source: String = "MANUAL",
    val createdAtEpochMillis: Long = 0L,
    val updatedAtEpochMillis: Long = 0L,
    // Metadata hasil impor e-statement (kompatibel mundur: default kosong).
    val externalId: String = "",
    val referenceNumber: String = "",
    val currency: String = "IDR",
    val importBatchId: String = "",
    val sourceFile: String = "",
    val providerName: String = "",
)

@Serializable
data class SplitDto(
    val categoryId: String = "",
    val categoryName: String = "",
    val amount: Long = 0L,
)

@Serializable
data class BudgetDto(
    val id: String,
    val name: String,
    val period: String,
    val amountLimit: Long,
    val categoryId: String? = null,
    val categoryName: String = "",
    val isActive: Boolean = true,
    val lastAlertPeriodKey: String = "",
    val lastAlertLevel: String = "NONE",
    val createdAtEpochMillis: Long = 0L,
    val updatedAtEpochMillis: Long = 0L,
)

@Serializable
data class SavingsGoalDto(
    val id: String,
    val name: String,
    val targetAmount: Long,
    val savedAmount: Long = 0L,
    val targetDateIso: String? = null,
    val reminder: String = "NONE",
    val customDay: Int = 1,
    val isActive: Boolean = true,
    val createdAtEpochMillis: Long = 0L,
    val updatedAtEpochMillis: Long = 0L,
)

@Serializable
data class ContributionDto(
    val id: String,
    val goalId: String,
    val amount: Long,
    val dateIso: String,
    val note: String = "",
    val linkedTransactionId: String = "",
    val createdAtEpochMillis: Long = 0L,
)

@Serializable
data class DebtDto(
    val id: String,
    val personName: String,
    val amountOriginal: Long,
    val amountRemaining: Long,
    val dueDateIso: String? = null,
    val installmentAmount: Long = 0L,
    val installmentFrequency: String = "MONTHLY",
    val status: String = "ACTIVE",
    val note: String = "",
    val createdAtEpochMillis: Long = 0L,
    val updatedAtEpochMillis: Long = 0L,
)

@Serializable
data class DebtPaymentDto(
    val id: String,
    val debtId: String,
    val amount: Long,
    val dateIso: String,
    val note: String = "",
    val linkedTransactionId: String = "",
    val createdAtEpochMillis: Long = 0L,
)

@Serializable
data class ReceivableDto(
    val id: String,
    val personName: String,
    val amountOriginal: Long,
    val amountRemaining: Long,
    val dueDateIso: String? = null,
    val status: String = "ACTIVE",
    val note: String = "",
    val createdAtEpochMillis: Long = 0L,
    val updatedAtEpochMillis: Long = 0L,
)

@Serializable
data class ReceivablePaymentDto(
    val id: String,
    val receivableId: String,
    val amount: Long,
    val dateIso: String,
    val note: String = "",
    val linkedTransactionId: String = "",
    val createdAtEpochMillis: Long = 0L,
)

@Serializable
data class BillDto(
    val id: String,
    val name: String,
    val amount: Long,
    val dueDayOfMonth: Int,
    val remindDaysBefore: Int = 3,
    val remindOnDueDate: Boolean = true,
    val autoAccountId: String = "",
    val autoCategoryId: String = "",
    val isActive: Boolean = true,
    val lastPaidPeriod: String = "",
    val createdAtEpochMillis: Long = 0L,
    val updatedAtEpochMillis: Long = 0L,
)

@Serializable
data class SubscriptionDto(
    val id: String,
    val name: String,
    val amount: Long,
    val cycle: String,
    val nextBillingDateIso: String,
    val remindDaysBefore: Int = 3,
    val categoryId: String = "",
    val isActive: Boolean = true,
    val note: String = "",
    val createdAtEpochMillis: Long = 0L,
    val updatedAtEpochMillis: Long = 0L,
)

@Serializable
data class RecurringDto(
    val id: String,
    val name: String,
    val type: String,
    val amount: Long,
    val categoryId: String = "",
    val categoryName: String = "",
    val accountId: String = "",
    val accountName: String = "",
    val note: String = "",
    val frequency: String,
    val nextRunDateIso: String,
    val lastRunDateIso: String? = null,
    val isActive: Boolean = true,
    val createdAtEpochMillis: Long = 0L,
    val updatedAtEpochMillis: Long = 0L,
)
