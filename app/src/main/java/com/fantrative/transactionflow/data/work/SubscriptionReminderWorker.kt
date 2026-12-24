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
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.SubscriptionRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/** Notifikasi #8 — Pengingat perpanjangan langganan sebelum tanggal tagih. */
@HiltWorker
class SubscriptionReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val firebaseProvider: FirebaseProvider,
    private val subscriptionRepository: SubscriptionRepository,
    private val settingsRepository: SettingsRepository,
    private val notificationHelper: NotificationHelper,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = firebaseProvider.auth?.currentUser?.uid ?: return Result.success()
        val today = DateUtils.today()
        val settings = settingsRepository.notificationSettings.first()
        val subscriptions = subscriptionRepository.getSubscriptions(uid).dataOrNull().orEmpty()
        for (subscription in subscriptions.filter { it.isActive }) {
            val daysUntil = DateUtils.daysBetween(today, subscription.nextBillingDate)
            if (daysUntil in 0..subscription.remindDaysBefore.toLong()) {
                notificationHelper.notify(
                    type = NotificationType.SUBSCRIPTION,
                    objectKey = "${subscription.id}-${subscription.nextBillingDate}",
                    title = applicationContext.getString(R.string.notif_subscription_title),
                    body = applicationContext.getString(
                        R.string.notif_subscription_body,
                        subscription.name,
                        CurrencyUtils.formatRupiah(subscription.amount),
                        DateUtils.formatForDisplay(subscription.nextBillingDate),
                    ),
                    settings = settings,
                    deepLink = DeepLinks.SUBSCRIPTIONS,
                )
            }
        }
        return Result.success()
    }
}
