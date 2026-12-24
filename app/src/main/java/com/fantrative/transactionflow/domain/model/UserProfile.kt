package com.fantrative.transactionflow.domain.model

data class UserProfile(
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val emailVerified: Boolean = false,
    /** Nomor telepon E.164 (kosong bila belum terhubung). */
    val phoneNumber: String = "",
    /** True untuk sesi tamu (anonymous) yang belum dihubungkan. */
    val isAnonymous: Boolean = false,
    val createdAt: Long = 0L,
    val lastLoginAt: Long = 0L,
)
