package com.fantrative.transactionflow.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val id: String,
    val ownerId: String = "",
    val name: String = "",
    val period: String = "MONTHLY",
    val amountLimit: Long = 0L,
    val categoryId: String? = null,
    val categoryName: String = "",
    val isActive: Boolean = true,
    val lastAlertPeriodKey: String = "",
    val lastAlertLevel: String = "NONE",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey val id: String,
    val ownerId: String = "",
    val name: String = "",
    val targetAmount: Long = 0L,
    val savedAmount: Long = 0L,
    val targetDateIso: String? = null,
    val reminder: String = "NONE",
    val customDay: Int = 1,
    val isActive: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)

@Entity(
    tableName = "savings_contributions",
    indices = [Index("goalId")],
)
data class SavingsContributionEntity(
    @PrimaryKey val id: String,
    val goalId: String = "",
    val amount: Long = 0L,
    val dateIso: String = "",
    val note: String = "",
    val linkedTransactionId: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)

@Entity(tableName = "bills")
data class BillEntity(
    @PrimaryKey val id: String,
    val ownerId: String = "",
    val name: String = "",
    val amount: Long = 0L,
    val dueDayOfMonth: Int = 1,
    val remindDaysBefore: Int = 3,
    val remindOnDueDate: Boolean = true,
    val autoAccountId: String = "",
    val autoCategoryId: String = "",
    val isActive: Boolean = true,
    val lastPaidPeriod: String = "",
    val note: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey val id: String,
    val ownerId: String = "",
    val name: String = "",
    val amount: Long = 0L,
    val cycle: String = "MONTHLY",
    val nextBillingDateIso: String = "",
    val remindDaysBefore: Int = 3,
    val categoryId: String = "",
    val isActive: Boolean = true,
    val note: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)

@Entity(tableName = "recurring_transactions")
data class RecurringTransactionEntity(
    @PrimaryKey val id: String,
    val ownerId: String = "",
    val name: String = "",
    val type: String = "EXPENSE",
    val amount: Long = 0L,
    val categoryId: String = "",
    val categoryName: String = "",
    val accountId: String = "",
    val accountName: String = "",
    val note: String = "",
    val frequency: String = "MONTHLY",
    val nextRunDateIso: String = "",
    val lastRunDateIso: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)
