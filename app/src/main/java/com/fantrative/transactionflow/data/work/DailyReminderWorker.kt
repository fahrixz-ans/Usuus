package com.fantrative.transactionflow.data.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fantrative.transactionflow.R
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.notifications.DeepLinks
import com.fantrative.transactionflow.data.notifications.NotificationHelper
import com.fantrative.transactionflow.domain.engine.ReminderGate
import com.fantrative.transactionflow.domain.model.NotificationType
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/**
 * Notifikasi #1 — Pengingat transaksi harian pukul 21.00.
 * HANYA tampil bila belum ada transaksi pada tanggal lokal hari ini.
 * Teks tidak boleh diubah (wajib sesuai spesifikasi produk).
 */
@HiltWorker
class DailyReminderWorker @AssistedInject constructor(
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
            val result = transactionRepository.getTransactionsBetween(uid, today, today)
            val transactions = result.dataOrNull().orEmpty()
            val shouldRemind = ReminderGate.shouldSendDailyReminder(transactions, today)
            if (shouldRemind) {
                notificationHelper.notify(
                    type = NotificationType.DAILY_REMINDER,
                    objectKey = today.toString(),
                    title = applicationContext.getString(R.string.notif_daily_reminder_title),
                    body = applicationContext.getString(R.string.notif_daily_reminder_body),
                    settings = settingsRepository.notificationSettings.first(),
                    deepLink = DeepLinks.ADD_TRANSACTION,
                )
            }
        }
        // Jadwalkan ulang alarm untuk besok (21.00 berikutnya).
        scheduler.scheduleAllAsync()
        return Result.success()
    }
}
