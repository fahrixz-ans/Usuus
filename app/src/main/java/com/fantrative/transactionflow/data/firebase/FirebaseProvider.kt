package com.fantrative.transactionflow.data.firebase

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Firebase belum dikonfigurasi (google-services.json tidak ada saat build).
 * Aplikasi menolak bekerja dengan data, bukan crash — pesan ini ditampilkan di UI.
 */
class FirebaseNotConfiguredException :
    IllegalStateException(
        "Firebase belum dikonfigurasi. Letakkan google-services.json asli dari " +
            "konsol Firebase Anda di folder app/, lalu build ulang. " +
            "Panduan lengkap ada di FIREBASE_SETUP.md."
    )

const val FIREBASE_NOT_CONFIGURED_MESSAGE =
    "Firebase belum dikonfigurasi. Letakkan google-services.json asli dari konsol " +
        "Firebase Anda di folder app/, lalu build ulang (lihat FIREBASE_SETUP.md)."

/**
 * Penyedia instance Firebase. Semua repository memanggil [requireAuth]/[requireDb];
 * bila konfigurasi belum ada, operasi mengembalikan galat yang ramah pengguna.
 */
@Singleton
class FirebaseProvider @Inject constructor() {

    val isConfigured: Boolean by lazy { auth != null && db != null }

    val auth: FirebaseAuth? by lazy {
        try {
            FirebaseAuth.getInstance()
        } catch (t: Throwable) {
            null
        }
    }

    val db: FirebaseFirestore? by lazy {
        try {
            FirebaseFirestore.getInstance().apply {
                // Cache offline persisten: baca offline + antrean tulis otomatis.
                firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder().build()
                    )
                    .build()
            }
        } catch (t: Throwable) {
            null
        }
    }

    fun requireAuth(): FirebaseAuth =
        auth ?: throw FirebaseNotConfiguredException()

    fun requireDb(): FirebaseFirestore =
        db ?: throw FirebaseNotConfiguredException()
}
