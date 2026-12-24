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
import com.fantrative.transactionflow.domain.model.NotificationType
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/** Notifikasi #12 — Pengingat rekonsiliasi saldo berkala (harian/jam sesuai pengaturan). */
@HiltWorker
class ReconciliationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val firebaseProvider: FirebaseProvider,
    private val settingsRepository: SettingsRepository,
    private val notificationHelper: NotificationHelper,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = firebaseProvider.auth?.currentUser?.uid ?: return Result.success()
        val settings = settingsRepository.notificationSettings.first()
        val now = DateUtils.now()
        val today = DateUtils.today()
        // reconciliationDay: 1=Senin..7=Minggu
        val dayMatches = today.dayOfWeek.value == settings.reconciliationDay.coerceIn(1, 7)
        val hourReached = now.hour >= settings.reconciliationHour.coerceIn(0, 23)
        if (dayMatches && hourReached) {
            notificationHelper.notify(
                type = NotificationType.RECONCILIATION,
                objectKey = today.toString(),
                title = applicationContext.getString(R.string.notif_reconcile_title),
                body = applicationContext.getString(R.string.notif_reconcile_body),
                settings = settings,
                deepLink = DeepLinks.ACCOUNTS,
            )
        }
        return Result.success()
    }
}
