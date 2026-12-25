package com.fantrative.transactionflow.data.sync

import com.fantrative.transactionflow.data.local.SyncStatus

enum class DownloadDecision { APPLY_REMOTE, KEEP_LOCAL, MARK_CONFLICT }

/**
 * Aturan konflik data lokal vs cloud — sengaja TIDAK memakai last-write-wins
 * buta karena menyangkut data keuangan:
 *
 * 1. Baris lokal PENDING/SYNCING (perubahan pengguna yang belum terkirim ke
 *    cloud) → data lokal DIPERTAHANKAN. Perubahan pengguna yang belum
 *    tersimpan tidak boleh tertimpa data cloud.
 * 2. Baris lokal SYNCED dan cloud lebih baru (updatedAt lebih besar) →
 *    terapkan data cloud (perubahan sah dari sesi/perangkat lain).
 * 3. Baris lokal SYNCED dan cloud lebih tua/sama → abaikan cloud.
 * 4. Baris lokal FAILED (unggah sebelumnya gagal) dan cloud LEBIH BARU dari
 *    data lokal → ini konflik dua arah yang nyata: tandai CONFLICT agar
 *    diperiksa pengguna; data lokal tetap dipakai sampai diputuskan.
 */
object ConflictPolicy {

    fun decide(
        localSyncStatus: String,
        localUpdatedAt: Long,
        remoteUpdatedAt: Long,
    ): DownloadDecision = when (localSyncStatus) {
        SyncStatus.PENDING, SyncStatus.SYNCING -> DownloadDecision.KEEP_LOCAL
        SyncStatus.CONFLICT -> DownloadDecision.KEEP_LOCAL
        SyncStatus.FAILED ->
            if (remoteUpdatedAt > localUpdatedAt) DownloadDecision.MARK_CONFLICT
            else DownloadDecision.KEEP_LOCAL
        SyncStatus.SYNCED ->
            if (remoteUpdatedAt > localUpdatedAt) DownloadDecision.APPLY_REMOTE
            else DownloadDecision.KEEP_LOCAL
        else -> DownloadDecision.KEEP_LOCAL
    }
}
