package com.fantrative.transactionflow.data.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fantrative.transactionflow.R
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.notifications.DeepLinks
import com.fantrative.transactionflow.data.notifications.NotificationHelper
import com.fantrative.transactionflow.domain.model.NotificationType
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/**
 * Notifikasi #4 — Peringatan saldo rendah.
 * Batas minimum dapat diatur per akun (0 = nonaktif).
 * Dijalankan event-driven setelah transaksi + pemeriksaan berkala.
 */
@HiltWorker
class LowBalanceWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val firebaseProvider: FirebaseProvider,
    private val accountRepository: AccountRepository,
    private val settingsRepository: SettingsRepository,
    private val notificationHelper: NotificationHelper,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = firebaseProvider.auth?.currentUser?.uid ?: return Result.success()
        val settings = settingsRepository.notificationSettings.first()
        val accounts = accountRepository.getAccounts(uid).dataOrNull().orEmpty()
        for (account in accounts.filter { it.isActive && it.lowBalanceThreshold > 0 }) {
            if (account.balanceCurrent < account.lowBalanceThreshold) {
                notificationHelper.notify(
                    type = NotificationType.LOW_BALANCE,
                    objectKey = account.id,
                    title = applicationContext.getString(
                        R.string.notif_low_balance_title, account.name
                    ),
                    body = applicationContext.getString(
                        R.string.notif_low_balance_body,
                        account.name,
                        CurrencyUtils.formatRupiah(account.balanceCurrent),
                        CurrencyUtils.formatRupiah(account.lowBalanceThreshold),
                    ),
                    settings = settings,
                    deepLink = DeepLinks.ACCOUNTS,
                )
            }
        }
        return Result.success()
    }
}
