package com.fantrative.transactionflow.data.sync

import android.content.Context
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Identitas aplikasi TANPA login interaktif:
 * - [uid] = identitas lokal yang stabil per instalasi (tersimpan di
 *   SharedPreferences sehingga tidak berubah walau aplikasi dibuka ulang).
 * - [cloudUid] = UID Firebase (anonim otomatis / sesi lama) untuk mengisolasi
 *   data di Firestore. Bila null, aplikasi berjalan penuh secara lokal.
 *
 * CATATAN PENTING: identitas anonim Firebase tersimpan pada data aplikasi.
 * Bila data aplikasi dihapus atau aplikasi diinstal ulang, identitas anonim
 * tidak dapat dipulihkan — akses data cloud sebelumnya dapat hilang.
 */
@Singleton
class SyncIdentity @Inject constructor(
    @ApplicationContext context: Context,
    private val firebaseProvider: FirebaseProvider,
) {
    companion object {
        private const val PREFS = "tf_identity"
        private const val KEY_LOCAL_UID = "local_uid"
        private const val LOCAL_FALLBACK = "local-user"
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** UID lokal — selalu tersedia, tidak pernah bergantung jaringan/login. */
    val uid: String
        get() = prefs.getString(KEY_LOCAL_UID, null) ?: LOCAL_FALLBACK

    /** Dipanggil sekali dari Application.onCreate (sinkron, cepat). */
    fun initSync(): String {
        prefs.getString(KEY_LOCAL_UID, null)?.let { return it }
        val generated = "local-" + UUID.randomUUID().toString()
        prefs.edit().putString(KEY_LOCAL_UID, generated).commit()
        return generated
    }

    private val _cloudUid = MutableStateFlow<String?>(null)

    /** UID cloud aktif (null = mode lokal penuh). */
    val cloudUid: StateFlow<String?> = _cloudUid.asStateFlow()

    /** Cek sesi Firebase yang mungkin masih tersisa (pengguna lama). */
    fun refreshCloudUser() {
        val user = runCatching { firebaseProvider.auth?.currentUser }.getOrNull()
        _cloudUid.value = user?.uid
    }

    fun onCloudUser(uid: String?) {
        _cloudUid.value = uid?.takeIf { it.isNotBlank() }
    }
}
