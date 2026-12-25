package com.fantrative.transactionflow.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Pekerja sinkronisasi WorkManager:
 * - NetworkType.CONNECTED (dijadwalkan SyncScheduler).
 * - Unique work — tidak pernah berjalan dobel.
 * - Backoff eksponensial (diatur pada WorkRequest).
 * - Bertahan menutup aplikasi / restart perangkat; antrean outbox Room
 *   menjamin kelanjutan pekerjaan yang belum selesai.
 */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val engine: CloudSyncEngine,
    private val silentAuth: SilentAuthManager,
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val MAX_WORK_ATTEMPTS = 12
    }

    override suspend fun doWork(): Result {
        if (runAttemptCount >= MAX_WORK_ATTEMPTS) {
            // Antrean tetap dipertahankan di Room; pengguna dapat mencoba
            // ulang dari halaman Informasi Sinkronisasi.
            return Result.failure()
        }
        return when (engine.syncNow().outcome) {
            SyncOutcome.SUCCESS -> Result.success()
            SyncOutcome.RETRY -> Result.retry()
            SyncOutcome.SKIPPED_OFFLINE,
            SyncOutcome.SKIPPED_NO_CLOUD,
            -> Result.success()
        }
    }
}
