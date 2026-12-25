package com.fantrative.transactionflow.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Database lokal utama (offline-first). Skema v1 — dibuat baru pada versi ini;
 * perubahan skema berikutnya WAJIB lewat Migration eksplisit (tidak destruktif).
 * Skema diekspor ke app/schemas untuk pengujian migrasi.
 */
@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        TransferEntity::class,
        BudgetEntity::class,
        SavingsGoalEntity::class,
        SavingsContributionEntity::class,
        DebtEntity::class,
        DebtPaymentEntity::class,
        ReceivableEntity::class,
        ReceivablePaymentEntity::class,
        BillEntity::class,
        SubscriptionEntity::class,
        RecurringTransactionEntity::class,
        UserProfileEntity::class,
        AuditLogEntity::class,
        OutboxEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class TransactionFlowDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun transferDao(): TransferDao
    abstract fun budgetDao(): BudgetDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun savingsContributionDao(): SavingsContributionDao
    abstract fun debtDao(): DebtDao
    abstract fun debtPaymentDao(): DebtPaymentDao
    abstract fun receivableDao(): ReceivableDao
    abstract fun receivablePaymentDao(): ReceivablePaymentDao
    abstract fun billDao(): BillDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun recurringDao(): RecurringDao
    abstract fun profileDao(): ProfileDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun outboxDao(): OutboxDao
}
