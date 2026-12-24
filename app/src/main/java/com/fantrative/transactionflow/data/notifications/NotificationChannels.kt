package com.fantrative.transactionflow.data.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.fantrative.transactionflow.R
import com.fantrative.transactionflow.domain.model.NotificationType
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Registrasi 12 channel notifikasi Android. */
@Singleton
class NotificationChannels @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun createAllChannels() {
        val manager = NotificationManagerCompat.from(context)
        val importance = NotificationManager.IMPORTANCE_DEFAULT
        val definitions = listOf(
            Triple(
                NotificationType.DAILY_REMINDER,
                context.getString(R.string.channel_daily_reminder),
                context.getString(R.string.channel_daily_reminder_desc),
            ),
            Triple(
                NotificationType.BILLS,
                context.getString(R.string.channel_bills),
                context.getString(R.string.channel_bills_desc),
            ),
            Triple(
                NotificationType.DEBTS,
                context.getString(R.string.channel_debts),
                context.getString(R.string.channel_debts_desc),
            ),
            Triple(
                NotificationType.LOW_BALANCE,
                context.getString(R.string.channel_low_balance),
                context.getString(R.string.channel_low_balance_desc),
            ),
            Triple(
                NotificationType.BUDGET,
                context.getString(R.string.channel_budget),
                context.getString(R.string.channel_budget_desc),
            ),
            Triple(
                NotificationType.SAVINGS,
                context.getString(R.string.channel_savings),
                context.getString(R.string.channel_savings_desc),
            ),
            Triple(
                NotificationType.RECURRING,
                context.getString(R.string.channel_recurring),
                context.getString(R.string.channel_recurring_desc),
            ),
            Triple(
                NotificationType.SUBSCRIPTION,
                context.getString(R.string.channel_subscription),
                context.getString(R.string.channel_subscription_desc),
            ),
            Triple(
                NotificationType.BACKUP,
                context.getString(R.string.channel_backup),
                context.getString(R.string.channel_backup_desc),
            ),
            Triple(
                NotificationType.DAILY_SUMMARY,
                context.getString(R.string.channel_summary),
                context.getString(R.string.channel_summary_desc),
            ),
            Triple(
                NotificationType.DUPLICATE,
                context.getString(R.string.channel_watchdog),
                context.getString(R.string.channel_watchdog_desc),
            ),
            Triple(
                NotificationType.RECONCILIATION,
                context.getString(R.string.channel_reconciliation),
                context.getString(R.string.channel_reconciliation_desc),
            ),
        )
        for ((type, name, description) in definitions) {
            manager.createNotificationChannel(
                NotificationChannel(type.channelId, name, importance).apply {
                    this.description = description
                }
            )
        }
    }
}
