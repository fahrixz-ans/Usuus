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
import com.fantrative.transactionflow.domain.engine.SavingsProgressCalculator
import com.fantrative.transactionflow.domain.model.NotificationType
import com.fantrative.transactionflow.domain.model.SavingsReminder
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.SavingsGoalRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/** Notifikasi #6 — Pengingat target tabungan sesuai jadwal pengguna. */
@HiltWorker
class SavingsGoalReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val firebaseProvider: FirebaseProvider,
    private val savingsGoalRepository: SavingsGoalRepository,
    private val settingsRepository: SettingsRepository,
    private val notificationHelper: NotificationHelper,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = firebaseProvider.auth?.currentUser?.uid ?: return Result.success()
        val today = DateUtils.today()
        val settings = settingsRepository.notificationSettings.first()
        val goals = savingsGoalRepository.getGoals(uid).dataOrNull().orEmpty()
        for (goal in goals.filter { it.isActive && !it.isCompleted }) {
            val shouldRemind = when (goal.reminder) {
                SavingsReminder.NONE -> false
                SavingsReminder.WEEKLY -> today.dayOfWeek == java.time.DayOfWeek.MONDAY
                SavingsReminder.MONTHLY -> today.dayOfMonth == 1
                SavingsReminder.CUSTOM -> today.dayOfMonth == goal.customDay
            }
            if (shouldRemind) {
                notificationHelper.notify(
                    type = NotificationType.SAVINGS,
                    objectKey = "${goal.id}-${today.withDayOfMonth(1)}",
                    title = applicationContext.getString(R.string.notif_savings_title, goal.name),
                    body = applicationContext.getString(
                        R.string.notif_savings_body,
                        goal.name,
                        CurrencyUtils.formatRupiah(goal.savedAmount),
                        CurrencyUtils.formatRupiah(goal.targetAmount),
                        SavingsProgressCalculator.progressPercent(goal).toString(),
                    ),
                    settings = settings,
                    deepLink = DeepLinks.SAVINGS,
                )
            }
        }
        return Result.success()
    }
}
