package com.fantrative.transactionflow.di

import android.content.Context
import androidx.room.Room
import com.fantrative.transactionflow.data.local.AccountDao
import com.fantrative.transactionflow.data.local.AuditLogDao
import com.fantrative.transactionflow.data.local.BillDao
import com.fantrative.transactionflow.data.local.BudgetDao
import com.fantrative.transactionflow.data.local.CategoryDao
import com.fantrative.transactionflow.data.local.DebtDao
import com.fantrative.transactionflow.data.local.DebtPaymentDao
import com.fantrative.transactionflow.data.local.OutboxDao
import com.fantrative.transactionflow.data.local.ProfileDao
import com.fantrative.transactionflow.data.local.ReceivableDao
import com.fantrative.transactionflow.data.local.ReceivablePaymentDao
import com.fantrative.transactionflow.data.local.RecurringDao
import com.fantrative.transactionflow.data.local.SavingsContributionDao
import com.fantrative.transactionflow.data.local.SavingsGoalDao
import com.fantrative.transactionflow.data.local.SubscriptionDao
import com.fantrative.transactionflow.data.local.TransactionDao
import com.fantrative.transactionflow.data.local.TransactionFlowDatabase
import com.fantrative.transactionflow.data.local.TransferDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): TransactionFlowDatabase =
        Room.databaseBuilder(context, TransactionFlowDatabase::class.java, "transaction_flow.db")
            // Tanpa fallbackToDestructiveMigration: perubahan skema di masa depan
            // wajib menyertakan Migration eksplisit agar data tidak hilang.
            .addMigrations(TransactionFlowDatabase.MIGRATION_1_2)
            .build()

    @Provides fun provideAccountDao(db: TransactionFlowDatabase): AccountDao = db.accountDao()
    @Provides fun provideCategoryDao(db: TransactionFlowDatabase): CategoryDao = db.categoryDao()
    @Provides fun provideTransactionDao(db: TransactionFlowDatabase): TransactionDao = db.transactionDao()
    @Provides fun provideTransferDao(db: TransactionFlowDatabase): TransferDao = db.transferDao()
    @Provides fun provideBudgetDao(db: TransactionFlowDatabase): BudgetDao = db.budgetDao()
    @Provides fun provideSavingsGoalDao(db: TransactionFlowDatabase): SavingsGoalDao = db.savingsGoalDao()
    @Provides fun provideSavingsContributionDao(db: TransactionFlowDatabase): SavingsContributionDao = db.savingsContributionDao()
    @Provides fun provideDebtDao(db: TransactionFlowDatabase): DebtDao = db.debtDao()
    @Provides fun provideDebtPaymentDao(db: TransactionFlowDatabase): DebtPaymentDao = db.debtPaymentDao()
    @Provides fun provideReceivableDao(db: TransactionFlowDatabase): ReceivableDao = db.receivableDao()
    @Provides fun provideReceivablePaymentDao(db: TransactionFlowDatabase): ReceivablePaymentDao = db.receivablePaymentDao()
    @Provides fun provideBillDao(db: TransactionFlowDatabase): BillDao = db.billDao()
    @Provides fun provideSubscriptionDao(db: TransactionFlowDatabase): SubscriptionDao = db.subscriptionDao()
    @Provides fun provideRecurringDao(db: TransactionFlowDatabase): RecurringDao = db.recurringDao()
    @Provides fun provideProfileDao(db: TransactionFlowDatabase): ProfileDao = db.profileDao()
    @Provides fun provideAuditLogDao(db: TransactionFlowDatabase): AuditLogDao = db.auditLogDao()
    @Provides fun provideOutboxDao(db: TransactionFlowDatabase): OutboxDao = db.outboxDao()
}
