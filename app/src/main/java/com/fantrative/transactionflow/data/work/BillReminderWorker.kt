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
import com.fantrative.transactionflow.domain.model.NotificationType
import com.fantrative.transactionflow.domain.repository.BillRepository
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/**
 * Notifikasi #2 — Pengingat tagihan: H-remindDaysBefore dan pada hari jatuh tempo.
 * Dijalankan periodik; ID stabil per (tagihan, periode) agar tidak menumpuk.
 */
@HiltWorker
class BillReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val firebaseProvider: FirebaseProvider,
    private val billRepository: BillRepository,
    private val settingsRepository: SettingsRepository,
    private val notificationHelper: NotificationHelper,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = firebaseProvider.auth?.currentUser?.uid ?: return Result.success()
        val today = DateUtils.today()
        val settings = settingsRepository.notificationSettings.first()
        val bills = billRepository.getBills(uid).dataOrNull().orEmpty()
        for (bill in bills.filter { it.isActive }) {
            val dueDate = bill.dueDateForMonth(today)
            val daysUntil = DateUtils.daysBetween(today, dueDate)
            val periodKey = "%04d-%02d".format(today.year, today.monthValue)
            val key = "${bill.id}-$periodKey"
            when {
                daysUntil == 0L && bill.remindOnDueDate ->
                    notificationHelper.notify(
                        type = NotificationType.BILLS,
                        objectKey = key,
                        title = applicationContext.getString(R.string.notif_bill_due_today_title),
                        body = applicationContext.getString(
                            R.string.notif_bill_due_today_body,
                            bill.name, CurrencyUtils.formatRupiah(bill.amount),
                        ),
                        settings = settings,
                        deepLink = DeepLinks.BILLS,
                    )
                daysUntil in 1..bill.remindDaysBefore.toLong() ->
                    notificationHelper.notify(
                        type = NotificationType.BILLS,
                        objectKey = "$key-$daysUntil",
                        title = applicationContext.getString(R.string.notif_bill_upcoming_title),
                        body = applicationContext.getString(
                            R.string.notif_bill_upcoming_body,
                            bill.name, CurrencyUtils.formatRupiah(bill.amount),
                            daysUntil.toInt(), DateUtils.formatForDisplay(dueDate),
                        ),
                        settings = settings,
                        deepLink = DeepLinks.BILLS,
                    )
            }
        }
        return Result.success()
    }
}
