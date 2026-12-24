package com.fantrative.transactionflow.domain.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface UserRepository {

    fun observeProfile(uid: String): Flow<UserProfile?>

    suspend fun getProfile(uid: String): AppResult<UserProfile?>

    /**
     * Menjamin data awal pengguna ada: profil, dua akun default
     * (Saldo & Cash, saldo awal Rp0), dan kategori bawaan.
     * Aman dipanggil berulang kali (idempotent).
     */
    suspend fun ensureUserInitialized(profile: UserProfile): AppResult<Unit>

    suspend fun updateProfile(uid: String, displayName: String?, photoUrl: String?): AppResult<Unit>

    suspend fun updateLastLogin(uid: String): AppResult<Unit>
}
