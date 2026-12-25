package com.fantrative.transactionflow.data.sync

import com.fantrative.transactionflow.core.ConnectivityObserver
import com.fantrative.transactionflow.data.local.TransactionFlowDatabase
import com.fantrative.transactionflow.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** Label status sinkronisasi untuk indikator UI. */
enum class SyncLabel { SYNCED, PENDING, SYNCING, FAILED, CONFLICT, OFFLINE, LOCAL_ONLY }

data class SyncStatusUi(
    val label: SyncLabel,
    val pendingCount: Int = 0,
    val failedCount: Int = 0,
    val conflictCount: Int = 0,
    val lastSyncAt: Long = 0L,
    val lastError: String? = null,
    val online: Boolean = true,
    val cloudAvailable: Boolean = false,
)

/**
 * Sumber tunggal status koneksi + sinkronisasi untuk indikator kecil di
 * Dashboard dan halaman Informasi Sinkronisasi. Tidak ada popup — hanya
 * status pasif yang diperbarui lewat Flow.
 */
@Singleton
class SyncStatusTracker @Inject constructor(
    db: TransactionFlowDatabase,
    connectivityObserver: ConnectivityObserver,
    identity: SyncIdentity,
    engine: CloudSyncEngine,
    syncPrefs: SyncPrefs,
    @ApplicationScope scope: CoroutineScope,
) {
    private data class QueueCounts(
        val pending: Int = 0,
        val failed: Int = 0,
        val conflict: Int = 0,
    )

    private data class Signals(
        val online: Boolean,
        val cloudAvailable: Boolean,
        val syncing: Boolean,
    )

    private val initial = SyncStatusUi(SyncLabel.SYNCED)

    val status: StateFlow<SyncStatusUi> = run {
        val counts = combine(
            db.outboxDao().observePendingCount(),
            db.outboxDao().observeFailedCount(),
            db.outboxDao().observeConflictQueueCount(CloudSyncEngine.CONFLICT_MARK),
        ) { pending, failed, conflict ->
            QueueCounts(pending, failed, conflict)
        }

        val signals = combine(
            connectivityObserver.observe(),
            identity.cloudUid,
            engine.syncing,
        ) { online, cloudUid, syncing ->
            Signals(online, cloudUid != null, syncing)
        }

        val history = combine(
            syncPrefs.lastSyncAt,
            syncPrefs.lastError,
        ) { lastAt, lastError ->
            lastAt to lastError.takeIf { it.isNotBlank() }
        }

        combine(counts, signals, history) { c, s, h ->
            val label = when {
                !s.online -> SyncLabel.OFFLINE
                !s.cloudAvailable -> SyncLabel.LOCAL_ONLY
                s.syncing -> SyncLabel.SYNCING
                c.conflict > 0 -> SyncLabel.CONFLICT
                c.failed > 0 -> SyncLabel.FAILED
                c.pending > 0 -> SyncLabel.PENDING
                else -> SyncLabel.SYNCED
            }
            SyncStatusUi(
                label = label,
                pendingCount = c.pending,
                failedCount = c.failed,
                conflictCount = c.conflict,
                lastSyncAt = h.first,
                lastError = h.second,
                online = s.online,
                cloudAvailable = s.cloudAvailable,
            )
        }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), initial)
    }
}
