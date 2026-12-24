package com.fantrative.transactionflow.data.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Penerima alarm tepat waktu (21.00 & ringkasan harian) dari AlarmManager.
 * Meneruskan pekerjaan ke WorkManager agar tahan doze dan aman saat proses mati.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val workManager = WorkManager.getInstance(context)
        when {
            intent.getBooleanExtra(EXTRA_DAILY_REMINDER, false) -> {
                workManager.enqueueUniqueWork(
                    "tf_daily_reminder_once",
                    ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<DailyReminderWorker>()
                        .setBackoffCriteria(BackoffPolicy.LINEAR, 5, TimeUnit.MINUTES)
                        .build(),
                )
            }
            intent.getBooleanExtra(EXTRA_DAILY_SUMMARY, false) -> {
                workManager.enqueueUniqueWork(
                    "tf_daily_summary_once",
                    ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<DailySummaryWorker>()
                        .setBackoffCriteria(BackoffPolicy.LINEAR, 5, TimeUnit.MINUTES)
                        .build(),
                )
            }
        }
    }

    companion object {
        const val ACTION_EXACT_ALARM =
            "com.fantrative.transactionflow.action.EXACT_ALARM"
        const val EXTRA_DAILY_REMINDER = "extra_daily_reminder"
        const val EXTRA_DAILY_SUMMARY = "extra_daily_summary"
    }
}
