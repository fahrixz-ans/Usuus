package com.fantrative.transactionflow.domain.repository

import com.fantrative.transactionflow.core.AppResult
import kotlinx.coroutines.flow.Flow

/** Status sesi autentikasi. */
sealed interface AuthState {
    /** google-services.json belum tersedia: Firebase nonaktif. */
    data object NotConfigured : AuthState
    data object NotAuthenticated : AuthState
    data object Loading : AuthState
    data class Authenticated(
        val uid: String,
        val email: String,
        val displayName: String,
        val emailVerified: Boolean,
    ) : AuthState
}

/** Operasi autentikasi Firebase (Google + Email/Password). */
interface AuthRepository {

    /** Aliran status login; bertahan selama aplikasi hidup. */
    val authState: Flow<AuthState>

    val currentState: AuthState

    fun currentUid(): String?

    suspend fun signInWithGoogle(idToken: String): AppResult<AuthState.Authenticated>

    suspend fun signUp(email: String, password: String): AppResult<Unit>

    suspend fun signIn(email: String, password: String): AppResult<AuthState.Authenticated>

    suspend fun sendEmailVerification(): AppResult<Unit>

    suspend fun sendPasswordReset(email: String): AppResult<Unit>

    /** Muat ulang profil pengguna (mis. setelah mengeklik tautan verifikasi email). */
    suspend fun reloadUser(): AppResult<AuthState>

    suspend fun signOut()
}
