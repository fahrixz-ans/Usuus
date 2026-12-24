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
import com.fantrative.transactionflow.data.notifications.NotificationAction
import com.fantrative.transactionflow.data.notifications.NotificationActionReceiver
import com.fantrative.transactionflow.data.notifications.NotificationHelper
import com.fantrative.transactionflow.domain.model.NotificationType
import com.fantrative.transactionflow.domain.repository.RecurringTransactionRepository
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/**
 * Notifikasi #7 — Pengingat transaksi berulang.
 * Menampilkan aksi "Catat Sekarang" (realisasi SETELAH konfirmasi pengguna
 * menekan tombol) dan "Lewati". Sebelum dikonfirmasi, saldo tidak berubah.
 */
@HiltWorker
class RecurringReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val firebaseProvider: FirebaseProvider,
    private val recurringRepository: RecurringTransactionRepository,
    private val settingsRepository: SettingsRepository,
    private val notificationHelper: NotificationHelper,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = firebaseProvider.auth?.currentUser?.uid ?: return Result.success()
        val today = DateUtils.today()
        val settings = settingsRepository.notificationSettings.first()
        val recurringList = recurringRepository.getRecurring(uid).dataOrNull().orEmpty()
        for (recurring in recurringList.filter { it.isActive }) {
            if (!recurring.nextRunDate.isAfter(today)) {
                notificationHelper.notify(
                    type = NotificationType.RECURRING,
                    objectKey = "${recurring.id}-${recurring.nextRunDate}",
                    title = applicationContext.getString(R.string.notif_recurring_title),
                    body = applicationContext.getString(
                        R.string.notif_recurring_body,
                        recurring.name,
                        CurrencyUtils.formatRupiah(recurring.amount),
                    ),
                    settings = settings,
                    deepLink = DeepLinks.ADD_TRANSACTION,
                    actions = listOf(
                        NotificationAction(
                            title = applicationContext.getString(R.string.notif_action_record_now),
                            intentAction = NotificationActionReceiver.ACTION_REALIZE_RECURRING,
                            objectId = recurring.id,
                            requestCode = recurring.id.hashCode(),
                        ),
                        NotificationAction(
                            title = applicationContext.getString(R.string.notif_action_dismiss),
                            intentAction = NotificationActionReceiver.ACTION_SKIP_RECURRING,
                            objectId = recurring.id,
                            requestCode = (recurring.id + "skip").hashCode(),
                        ),
                    ),
                )
            }
        }
        return Result.success()
    }
}
