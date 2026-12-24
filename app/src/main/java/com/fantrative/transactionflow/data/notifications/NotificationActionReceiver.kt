package com.fantrative.transactionflow.data.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.repository.RecurringTransactionRepositoryImpl
import com.fantrative.transactionflow.domain.repository.RecurringTransactionRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Penerima aksi tombol notifikasi:
 * - ACTIon_REALIZE_RECURRING: pengguna menekan "Catat Sekarang" pada pengingat
 *   transaksi berulang -> transaksi nyata dibuat SETELAH konfirmasi ini.
 * - ACTION_SKIP_RECURRING: lewati satu siklus.
 */
@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {

    @Inject
    lateinit var recurringRepository: RecurringTransactionRepositoryImpl

    @Inject
    lateinit var firebaseProvider: FirebaseProvider

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        val uid = firebaseProvider.auth?.currentUser?.uid ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_REALIZE_RECURRING -> {
                        recurringRepository.realizeRecurring(uid, id)
                    }
                    ACTION_SKIP_RECURRING -> {
                        recurringRepository.skipOnce(uid, id)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_ID = "extra_object_id"
        const val ACTION_REALIZE_RECURRING =
            "com.fantrative.transactionflow.action.REALIZE_RECURRING"
        const val ACTION_SKIP_RECURRING =
            "com.fantrative.transactionflow.action.SKIP_RECURRING"
    }
}
