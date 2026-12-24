package com.fantrative.transactionflow.data.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fantrative.transactionflow.R
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.notifications.DeepLinks
import com.fantrative.transactionflow.data.notifications.NotificationHelper
import com.fantrative.transactionflow.domain.engine.BudgetEvaluator
import com.fantrative.transactionflow.domain.model.NotificationType
import com.fantrative.transactionflow.domain.repository.BudgetRepository
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/**
 * Notifikasi #5 — Peringatan anggaran 75%, 90%, 100%.
 * Dijalankan setiap ada pengeluaran baru (event-driven) + berkala.
 * Hanya memberi tahu saat level NAIK (anti notifikasi ganda).
 */
@HiltWorker
class BudgetCheckWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val firebaseProvider: FirebaseProvider,
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val settingsRepository: SettingsRepository,
    private val notificationHelper: NotificationHelper,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = firebaseProvider.auth?.currentUser?.uid ?: return Result.success()
        val today = DateUtils.today()
        val settings = settingsRepository.notificationSettings.first()
        val budgets = budgetRepository.getBudgets(uid).dataOrNull().orEmpty()
        if (budgets.none { it.isActive }) return Result.success()

        // Ambil transaksi bulan berjalan (cukup untuk semua jenis periode anggaran).
        val monthStart = DateUtils.monthStart(today)
        val transactions = transactionRepository
            .getTransactionsBetween(uid, monthStart, DateUtils.monthEnd(today))
            .dataOrNull().orEmpty()

        for (budget in budgets.filter { it.isActive }) {
            val spent = BudgetEvaluator.spentForBudget(transactions, budget, today)
            val level = BudgetEvaluator.alertLevel(spent, budget.amountLimit)
            if (BudgetEvaluator.shouldNotify(level, budget, today)) {
                val titleRes = when (level) {
                    com.fantrative.transactionflow.domain.model.BudgetAlertLevel.P75 ->
                        R.string.notif_budget_75_title
                    com.fantrative.transactionflow.domain.model.BudgetAlertLevel.P90 ->
                        R.string.notif_budget_90_title
                    else -> R.string.notif_budget_100_title
                }
                notificationHelper.notify(
                    type = NotificationType.BUDGET,
                    objectKey = "${budget.id}-${BudgetEvaluator.periodKey(budget.period, today)}",
                    title = applicationContext.getString(titleRes),
                    body = applicationContext.getString(
                        R.string.notif_budget_body,
                        budget.name,
                        CurrencyUtils.formatRupiah(spent),
                        CurrencyUtils.formatRupiah(budget.amountLimit),
                    ),
                    settings = settings,
                    deepLink = DeepLinks.BUDGET,
                )
                budgetRepository.markAlerted(
                    uid, budget.id, BudgetEvaluator.periodKey(budget.period, today), level
                )
            }
        }
        return Result.success()
    }
}
