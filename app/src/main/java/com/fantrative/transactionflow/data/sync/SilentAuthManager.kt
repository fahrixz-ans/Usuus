package com.fantrative.transactionflow.data.sync

import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Autentikasi anonim OTOMATIS dan TERSEMBUNYI — tanpa halaman login, tanpa
 * tombol, tanpa interaksi pengguna. Dipakai hanya untuk mengisolasi data
 * Firestore per instalasi. Bila Anonymous Auth belum diaktifkan di Firebase
 * Console (atau jaringan gagal), aplikasi tetap berfungsi penuh secara lokal.
 */
@Singleton
class SilentAuthManager @Inject constructor(
    private val firebaseProvider: FirebaseProvider,
    private val identity: SyncIdentity,
) {
    /**
     * Memastikan ada sesi Firebase aktif:
     * 1. Bila ada sesi lama (mis. pengguna versi sebelumnya pernah login),
     *    sesi itu DIPERTAHANKAN agar data cloud lama tetap terakses.
     * 2. Bila belum ada, coba signInAnonymously senyap.
     * 3. Gagal apa pun → mode lokal penuh (tidak crash, tanpa UI).
     */
    suspend fun ensureSignedIn() {
        val auth = firebaseProvider.auth ?: run {
            identity.onCloudUser(null)
            return
        }
        val current = runCatching { auth.currentUser }.getOrNull()
        if (current != null) {
            identity.onCloudUser(current.uid)
            return
        }
        runCatching { auth.signInAnonymously().await() }
            .onSuccess { identity.onCloudUser(it?.user?.uid) }
            .onFailure { identity.onCloudUser(null) }
    }
}
