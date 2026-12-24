package com.fantrative.transactionflow.domain.model

data class UserProfile(
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val emailVerified: Boolean = false,
    val createdAt: Long = 0L,
    val lastLoginAt: Long = 0L,
)
