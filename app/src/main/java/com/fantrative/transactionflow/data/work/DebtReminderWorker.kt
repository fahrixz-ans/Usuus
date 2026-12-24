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
import com.fantrative.transactionflow.domain.model.DebtStatus
import com.fantrative.transactionflow.domain.model.NotificationType
import com.fantrative.transactionflow.domain.repository.DebtRepository
import com.fantrative.transactionflow.domain.repository.ReceivableRepository
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/** Notifikasi #3 — Pengingat utang & piutang berdasarkan tanggal jatuh tempo. */
@HiltWorker
class DebtReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val firebaseProvider: FirebaseProvider,
    private val debtRepository: DebtRepository,
    private val receivableRepository: ReceivableRepository,
    private val settingsRepository: SettingsRepository,
    private val notificationHelper: NotificationHelper,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = firebaseProvider.auth?.currentUser?.uid ?: return Result.success()
        val today = DateUtils.today()
        val settings = settingsRepository.notificationSettings.first()

        val debts = debtRepository.getDebts(uid).dataOrNull().orEmpty()
        for (debt in debts.filter { it.status == DebtStatus.ACTIVE && it.dueDate != null }) {
            val due = debt.dueDate ?: continue
            val daysUntil = DateUtils.daysBetween(today, due)
            if (daysUntil in -30..3L) {
                notificationHelper.notify(
                    type = NotificationType.DEBTS,
                    objectKey = "${debt.id}-$due",
                    title = applicationContext.getString(R.string.notif_debt_due_title, "Utang"),
                    body = applicationContext.getString(
                        R.string.notif_debt_due_body,
                        "Utang",
                        CurrencyUtils.formatRupiah(debt.amountRemaining),
                        debt.personName,
                        DateUtils.formatForDisplay(due),
                    ),
                    settings = settings,
                    deepLink = DeepLinks.DEBTS,
                )
            }
        }

        val receivables = receivableRepository.getReceivables(uid).dataOrNull().orEmpty()
        for (receivable in receivables.filter {
            it.status == com.fantrative.transactionflow.domain.model.ReceivableStatus.ACTIVE &&
                it.dueDate != null
        }) {
            val due = receivable.dueDate ?: continue
            val daysUntil = DateUtils.daysBetween(today, due)
            if (daysUntil in -30..3L) {
                notificationHelper.notify(
                    type = NotificationType.DEBTS,
                    objectKey = "r-${receivable.id}-$due",
                    title = applicationContext.getString(R.string.notif_receivable_due_title),
                    body = applicationContext.getString(
                        R.string.notif_receivable_due_body,
                        CurrencyUtils.formatRupiah(receivable.amountRemaining),
                        receivable.personName,
                        DateUtils.formatForDisplay(due),
                    ),
                    settings = settings,
                    deepLink = DeepLinks.DEBTS,
                )
            }
        }
        return Result.success()
    }
}
