package com.fantrative.transactionflow.di

import com.fantrative.transactionflow.data.repository.AccountRepositoryImpl
import com.fantrative.transactionflow.data.repository.AuditLogRepositoryImpl
import com.fantrative.transactionflow.data.repository.AuthRepositoryImpl
import com.fantrative.transactionflow.data.repository.BillRepositoryImpl
import com.fantrative.transactionflow.data.repository.BudgetRepositoryImpl
import com.fantrative.transactionflow.data.repository.CategoryRepositoryImpl
import com.fantrative.transactionflow.data.repository.DebtRepositoryImpl
import com.fantrative.transactionflow.data.repository.ReceivableRepositoryImpl
import com.fantrative.transactionflow.data.repository.RecurringTransactionRepositoryImpl
import com.fantrative.transactionflow.data.repository.SettingsRepositoryImpl
import com.fantrative.transactionflow.data.repository.SubscriptionRepositoryImpl
import com.fantrative.transactionflow.data.repository.TransactionRepositoryImpl
import com.fantrative.transactionflow.data.repository.UserRepositoryImpl
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.AuditLogRepository
import com.fantrative.transactionflow.domain.repository.AuthRepository
import com.fantrative.transactionflow.domain.repository.BillRepository
import com.fantrative.transactionflow.domain.repository.BudgetRepository
import com.fantrative.transactionflow.domain.repository.CategoryRepository
import com.fantrative.transactionflow.domain.repository.DebtRepository
import com.fantrative.transactionflow.domain.repository.ReceivableRepository
import com.fantrative.transactionflow.domain.repository.RecurringTransactionRepository
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.SubscriptionRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import com.fantrative.transactionflow.domain.repository.UserRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Pengikatan antarmuka domain -> implementasi data (Hilt). */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindUserRepository(impl: UserRepositoryImpl): UserRepository

    @Binds
    @Singleton
    abstract fun bindAccountRepository(impl: AccountRepositoryImpl): AccountRepository

    @Binds
    @Singleton
    abstract fun bindTransactionRepository(impl: TransactionRepositoryImpl): TransactionRepository

    @Binds
    @Singleton
    abstract fun bindCategoryRepository(impl: CategoryRepositoryImpl): CategoryRepository

    @Binds
    @Singleton
    abstract fun bindBudgetRepository(impl: BudgetRepositoryImpl): BudgetRepository

    @Binds
    @Singleton
    abstract fun bindSavingsGoalRepository(
        impl: com.fantrative.transactionflow.data.repository.SavingsGoalRepositoryImpl,
    ): com.fantrative.transactionflow.domain.repository.SavingsGoalRepository

    @Binds
    @Singleton
    abstract fun bindDebtRepository(impl: DebtRepositoryImpl): DebtRepository

    @Binds
    @Singleton
    abstract fun bindReceivableRepository(impl: ReceivableRepositoryImpl): ReceivableRepository

    @Binds
    @Singleton
    abstract fun bindBillRepository(impl: BillRepositoryImpl): BillRepository

    @Binds
    @Singleton
    abstract fun bindSubscriptionRepository(impl: SubscriptionRepositoryImpl): SubscriptionRepository

    @Binds
    @Singleton
    abstract fun bindRecurringRepository(
        impl: RecurringTransactionRepositoryImpl,
    ): RecurringTransactionRepository

    @Binds
    @Singleton
    abstract fun bindAuditLogRepository(impl: AuditLogRepositoryImpl): AuditLogRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository
}
