package com.fantrative.transactionflow.data.firebase

import com.fantrative.transactionflow.data.sync.SyncIdentity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Akses UID identitas pengguna. Tanpa login interaktif, UID selalu tersedia
 * (identitas lokal stabil per instalasi) sehingga aplikasi tidak pernah
 * menolak penggunaan dengan pesan "silakan login".
 */
@Singleton
class CurrentUser @Inject constructor(
    private val identity: SyncIdentity,
) {
    val uid: String? get() = identity.uid.takeIf { it.isNotBlank() }
}
