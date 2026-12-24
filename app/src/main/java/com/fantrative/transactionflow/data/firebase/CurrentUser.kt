package com.fantrative.transactionflow.data.firebase

import javax.inject.Inject
import javax.inject.Singleton

/** Akses singkat UID pengguna yang sedang login (null bila belum login). */
@Singleton
class CurrentUser @Inject constructor(
    private val firebaseProvider: FirebaseProvider,
) {
    val uid: String?
        get() = firebaseProvider.auth?.currentUser?.uid
}
