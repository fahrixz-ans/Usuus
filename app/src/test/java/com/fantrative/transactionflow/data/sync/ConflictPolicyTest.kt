package com.fantrative.transactionflow.data.sync

import com.fantrative.transactionflow.data.local.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Aturan konflik data lokal vs cloud. Prinsip yang diuji:
 * - Perubahan lokal yang belum terkirim (PENDING/SYNCING) tidak boleh
 *   tertimpa data cloud dalam kondisi apa pun.
 * - Data cloud yang lebih baru hanya diterapkan bila salinan lokal sudah
 *   tersinkron (SYNCED).
 * - Konflik dua arah nyata (FAILED + cloud lebih baru) ditandai untuk
 *   diperiksa pengguna — bukan last-write-wins buta.
 */
class ConflictPolicyTest {

    // ------------------------- PENDING / SYNCING: lokal menang ----------------

    @Test
    fun `local pending selalu dipertahankan walau cloud lebih baru`() {
        val decision = ConflictPolicy.decide(
            localSyncStatus = SyncStatus.PENDING,
            localUpdatedAt = 100L,
            remoteUpdatedAt = 999L,
        )
        assertEquals(DownloadDecision.KEEP_LOCAL, decision)
    }

    @Test
    fun `local syncing dipertahankan`() {
        val decision = ConflictPolicy.decide(
            localSyncStatus = SyncStatus.SYNCING,
            localUpdatedAt = 100L,
            remoteUpdatedAt = 999L,
        )
        assertEquals(DownloadDecision.KEEP_LOCAL, decision)
    }

    // ------------------------- SYNCED: cloud lebih baru diterapkan ------------

    @Test
    fun `synced dan cloud lebih baru menerapkan data cloud`() {
        val decision = ConflictPolicy.decide(
            localSyncStatus = SyncStatus.SYNCED,
            localUpdatedAt = 100L,
            remoteUpdatedAt = 200L,
        )
        assertEquals(DownloadDecision.APPLY_REMOTE, decision)
    }

    @Test
    fun `synced dan cloud lebih tua tetap lokal`() {
        val decision = ConflictPolicy.decide(
            localSyncStatus = SyncStatus.SYNCED,
            localUpdatedAt = 200L,
            remoteUpdatedAt = 100L,
        )
        assertEquals(DownloadDecision.KEEP_LOCAL, decision)
    }

    @Test
    fun `synced dan timestamp sama tetap lokal (tidak ada perubahan)`() {
        val decision = ConflictPolicy.decide(
            localSyncStatus = SyncStatus.SYNCED,
            localUpdatedAt = 150L,
            remoteUpdatedAt = 150L,
        )
        assertEquals(DownloadDecision.KEEP_LOCAL, decision)
    }

    // ------------------------- FAILED: konflik dua arah ------------------------

    @Test
    fun `failed dan cloud lebih baru ditandai konflik untuk pemeriksaan`() {
        val decision = ConflictPolicy.decide(
            localSyncStatus = SyncStatus.FAILED,
            localUpdatedAt = 100L,
            remoteUpdatedAt = 200L,
        )
        assertEquals(DownloadDecision.MARK_CONFLICT, decision)
    }

    @Test
    fun `failed dan cloud lebih tua tetap lokal`() {
        val decision = ConflictPolicy.decide(
            localSyncStatus = SyncStatus.FAILED,
            localUpdatedAt = 200L,
            remoteUpdatedAt = 100L,
        )
        assertEquals(DownloadDecision.KEEP_LOCAL, decision)
    }

    // ------------------------- Keadaan lain -----------------------------------

    @Test
    fun `status tidak dikenal dipertahankan lokal (aman)`() {
        val decision = ConflictPolicy.decide(
            localSyncStatus = "WEIRD",
            localUpdatedAt = 1L,
            remoteUpdatedAt = 999L,
        )
        assertEquals(DownloadDecision.KEEP_LOCAL, decision)
    }

    @Test
    fun `conflict yang sudah ditandai tetap menunggu keputusan pengguna`() {
        val decision = ConflictPolicy.decide(
            localSyncStatus = SyncStatus.CONFLICT,
            localUpdatedAt = 100L,
            remoteUpdatedAt = 999L,
        )
        assertEquals(DownloadDecision.KEEP_LOCAL, decision)
    }
}
