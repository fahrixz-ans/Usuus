package com.fantrative.transactionflow.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Penjadwal sinkronisasi berbasis WorkManager (bertahan setelah aplikasi
 * ditutup / perangkat direstart). Nama unik mencegah pekerjaan duplikat.
 */
@Singleton
class SyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        const val UNIQUE_SYNC = "tf_cloud_sync"
        const val UNIQUE_PERIODIC_SYNC = "tf_cloud_sync_periodic"
        private const val SAFETY_NET_HOURS = 6L
    }

    /**
     * Minta satu siklus sinkronisasi. Trigger: penulisan data lokal, aplikasi
     * dibuka, koneksi kembali tersedia, tombol coba lagi.
     *
     * @param userInitiated true = REPLACE (paksa jalankan sekarang, dipakai
     * tombol manual); false = KEEP (tidak duplikat dengan pekerjaan berjalan).
     */
    fun requestSync(userInitiated: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(UNIQUE_SYNC)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_SYNC,
            if (userInitiated) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    /** Jaring pengaman berkala (mis. pekerjaan satu kali hilang saat restart). */
    fun schedulePeriodicSafetyNet() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(SAFETY_NET_HOURS, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(UNIQUE_PERIODIC_SYNC)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_SYNC,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}
