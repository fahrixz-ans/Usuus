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
import com.fantrative.transactionflow.domain.engine.BalanceEngine
import com.fantrative.transactionflow.domain.model.NotificationType
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/** Notifikasi #10 — Ringkasan keuangan harian (pemasukan & pengeluaran hari ini). */
@HiltWorker
class DailySummaryWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val firebaseProvider: FirebaseProvider,
    private val transactionRepository: TransactionRepository,
    private val settingsRepository: SettingsRepository,
    private val notificationHelper: NotificationHelper,
    private val scheduler: NotificationScheduler,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = firebaseProvider.auth?.currentUser?.uid
        if (uid != null) {
            val today = DateUtils.today()
            val transactions = transactionRepository
                .getTransactionsBetween(uid, today, today).dataOrNull().orEmpty()
            val (income, expense) = BalanceEngine.incomeExpenseTotals(transactions)
            notificationHelper.notify(
                type = NotificationType.DAILY_SUMMARY,
                objectKey = today.toString(),
                title = applicationContext.getString(
                    R.string.notif_daily_summary_title, DateUtils.formatForDisplay(today)
                ),
                body = applicationContext.getString(
                    R.string.notif_daily_summary_body,
                    CurrencyUtils.formatRupiah(income),
                    CurrencyUtils.formatRupiah(expense),
                ),
                settings = settingsRepository.notificationSettings.first(),
                deepLink = DeepLinks.REPORTS,
            )
        }
        scheduler.scheduleAllAsync()
        return Result.success()
    }
}
