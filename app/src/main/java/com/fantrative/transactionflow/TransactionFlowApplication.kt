package com.fantrative.transactionflow

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.fantrative.transactionflow.core.ConnectivityObserver
import com.fantrative.transactionflow.core.CrashReporter
import com.fantrative.transactionflow.data.notifications.NotificationChannels
import com.fantrative.transactionflow.data.sync.SilentAuthManager
import com.fantrative.transactionflow.data.sync.SyncIdentity
import com.fantrative.transactionflow.data.sync.SyncScheduler
import com.fantrative.transactionflow.di.ApplicationScope
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class TransactionFlowApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var notificationChannels: NotificationChannels

    @Inject
    lateinit var identity: SyncIdentity

    @Inject
    lateinit var silentAuthManager: SilentAuthManager

    @Inject
    lateinit var connectivityObserver: ConnectivityObserver

    @Inject
    lateinit var syncScheduler: SyncScheduler

    @Inject
    @ApplicationScope
    lateinit var appScope: CoroutineScope

    /** WorkManager dengan worker factory Hilt (inisialisasi sesuai permintaan). */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()

        // 1. Jejak crash disimpan ke berkas lokal untuk diagnosis
        //    (crash TETAP terjadi & terlihat — tidak disembunyikan).
        CrashReporter.install(this)

        // 2. Identitas lokal stabil per instalasi (tanpa login interaktif).
        identity.initSync()
        identity.refreshCloudUser()

        // 3. Channel notifikasi.
        notificationChannels.createAllChannels()

        // 4. Latar belakang: autentikasi anonim senyap + sinkronisasi awal.
        appScope.launch {
            silentAuthManager.ensureSignedIn()
            syncScheduler.requestSync()
        }

        // 5. Koneksi kembali tersedia → sinkronkan antrean tertunda.
        appScope.launch {
            connectivityObserver.observe().collect { online ->
                if (online) syncScheduler.requestSync()
            }
        }

        // 6. Jaring pengaman berkala (bertahan restart perangkat).
        syncScheduler.schedulePeriodicSafetyNet()
    }
}
