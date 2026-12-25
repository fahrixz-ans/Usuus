package com.fantrative.transactionflow.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Database lokal utama (offline-first).
 * Skema v1 — awal.
 * Skema v2 — kolom metadata hasil impor e-statement pada tabel transactions:
 * externalId, referenceNumber, currency, importBatchId, sourceFile,
 * providerName + dua indeks (externalId, importBatchId).
 * Perubahan skema WAJIB lewat Migration eksplisit (tidak destruktif).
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
    version = 2,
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

    companion object {
        /** Migrasi 1 → 2: tambah kolom metadata impor e-statement. */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE transactions ADD COLUMN externalId TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE transactions ADD COLUMN referenceNumber TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE transactions ADD COLUMN currency TEXT NOT NULL DEFAULT 'IDR'"
                )
                db.execSQL(
                    "ALTER TABLE transactions ADD COLUMN importBatchId TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE transactions ADD COLUMN sourceFile TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE transactions ADD COLUMN providerName TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_transactions_externalId " +
                        "ON transactions(externalId)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_transactions_importBatchId " +
                        "ON transactions(importBatchId)"
                )
            }
        }
    }
}
