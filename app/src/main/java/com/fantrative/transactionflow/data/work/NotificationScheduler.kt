package com.fantrative.transactionflow.data.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.fantrative.transactionflow.domain.model.NotificationSettings
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Penjadwal seluruh notifikasi.
 *
 * - Pengingat harian 21.00 & ringkasan harian: AlarmManager tepat waktu
 *   (bila izin SCHEDULE_EXACT_ALARM tersedia), fallback ke WorkManager.
 * - Pemeriksaan berkala (tagihan, utang, transaksi berulang, langganan,
 *   target tabungan, rekonsiliasi): WorkManager periodik dengan nama unik
 *   (anti penjadwalan ganda).
 * - Dipanggil ulang saat: aplikasi dibuka, boot selesai, zona waktu berubah,
 *   dan pengaturan notifikasi diubah.
 */
@Singleton
class NotificationScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun scheduleAllAsync() {
        scope.launch { scheduleAll() }
    }

    suspend fun scheduleAll() {
        val settings = settingsRepository.notificationSettings.first()

        // 1. Pengingat transaksi harian pukul 21.00 (alarm tepat waktu).
        if (settings.dailyReminder || settings.dailySummary) {
            scheduleExactAlarms(settings)
        }

        // 2. Pemeriksaan berkala.
        schedulePeriodic(
            uniqueName = "tf_bill_reminder",
            klass = BillReminderWorker::class.java,
            hours = 12,
        )
        schedulePeriodic(
            uniqueName = "tf_debt_reminder",
            klass = DebtReminderWorker::class.java,
            hours = 12,
        )
        schedulePeriodic(
            uniqueName = "tf_recurring_reminder",
            klass = RecurringReminderWorker::class.java,
            hours = 12,
        )
        schedulePeriodic(
            uniqueName = "tf_subscription_reminder",
            klass = SubscriptionReminderWorker::class.java,
            hours = 12,
        )
        schedulePeriodic(
            uniqueName = "tf_savings_reminder",
            klass = SavingsGoalReminderWorker::class.java,
            hours = 24,
        )
        schedulePeriodic(
            uniqueName = "tf_reconciliation",
            klass = ReconciliationWorker::class.java,
            hours = 24,
        )
        schedulePeriodic(
            uniqueName = "tf_low_balance_check",
            klass = LowBalanceWorker::class.java,
            hours = 24,
        )
    }

    /** Alarm tepat waktu untuk 21.00 (pengingat) dan jam ringkasan harian. */
    private fun scheduleExactAlarms(settings: NotificationSettings) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return
        val canExact = android.os.Build.VERSION.SDK_INT < 31 || alarmManager.canScheduleExactAlarms()

        if (settings.dailyReminder) {
            val next = DateUtilsNext.nextAt(21, 0)
            val pending = alarmPendingIntent(AlarmReceiver.EXTRA_DAILY_REMINDER, 2101)
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, next, pending
                )
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
            }
        }
        if (settings.dailySummary) {
            val minutes = settings.dailySummaryMinutes.coerceIn(0, 23 * 60 + 59)
            val next = DateUtilsNext.nextAt(minutes / 60, minutes % 60)
            val pending = alarmPendingIntent(AlarmReceiver.EXTRA_DAILY_SUMMARY, 2102)
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, next, pending
                )
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
            }
        }
    }

    private fun alarmPendingIntent(extra: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_EXACT_ALARM
            putExtra(extra, true)
        }
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun <T : androidx.work.ListenableWorker> schedulePeriodic(
        uniqueName: String,
        klass: Class<T>,
        hours: Long,
    ) {
        val request = androidx.work.PeriodicWorkRequest.Builder(klass, hours, TimeUnit.HOURS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            uniqueName, ExistingPeriodicWorkPolicy.KEEP, request
        )
    }

    /** Pemeriksaan anggaran setelah pengeluaran baru (event-driven). */
    fun scheduleBudgetCheck() {
        val request = OneTimeWorkRequestBuilder<BudgetCheckWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "tf_budget_check_once", ExistingWorkPolicy.REPLACE, request
        )
    }

    /** Pemeriksaan saldo rendah setelah transaksi (event-driven). */
    fun scheduleLowBalanceCheck() {
        val request = OneTimeWorkRequestBuilder<LowBalanceWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "tf_low_balance_once", ExistingWorkPolicy.REPLACE, request
        )
    }
}

/** Util waktu kecil untuk scheduler. */
object DateUtilsNext {
    fun nextAt(hour: Int, minute: Int): Long {
        val now = LocalDateTime.now()
        var target = now.toLocalDate().atTime(hour, minute)
        if (!target.isAfter(now)) target = target.plusDays(1)
        return java.time.ZonedDateTime.of(target, java.time.ZoneId.systemDefault())
            .toInstant().toEpochMilli()
    }
}
