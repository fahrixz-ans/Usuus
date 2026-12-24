package com.fantrative.transactionflow.data.repository

import android.content.Context
import com.fantrative.transactionflow.R
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.data.firebase.FIREBASE_NOT_CONFIGURED_MESSAGE
import com.fantrative.transactionflow.data.firebase.FirebaseNotConfiguredException
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.domain.model.AuditEvent
import com.fantrative.transactionflow.domain.repository.AuditLogRepository
import com.fantrative.transactionflow.domain.repository.AuthRepository
import com.fantrative.transactionflow.domain.repository.AuthState
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firebase: FirebaseProvider,
    private val auditLog: AuditLogRepository,
) : AuthRepository {

    override val authState: Flow<AuthState> = callbackFlow {
        val auth = firebase.auth
        if (auth == null) {
            trySend(AuthState.NotConfigured)
            awaitClose { }
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { instance ->
            val user = instance.currentUser
            trySend(
                user?.toAuthenticated() ?: AuthState.NotAuthenticated
            )
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    override val currentState: AuthState
        get() {
            val user = firebase.auth?.currentUser ?: return AuthState.NotAuthenticated
            return user.toAuthenticated()
        }

    override fun currentUid(): String? = firebase.auth?.currentUser?.uid

    private fun FirebaseUser.toAuthenticated() = AuthState.Authenticated(
        uid = uid,
        email = email ?: "",
        displayName = displayName ?: "",
        emailVerified = isEmailVerified,
    )

    override suspend fun signInWithGoogle(idToken: String): AppResult<AuthState.Authenticated> =
        authCall { 
            val auth = firebase.requireAuth()
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            auth.signInWithCredential(credential).await()
            val user = auth.currentUser ?: error("Pengguna tidak ditemukan setelah login Google.")
            auditLog.log(user.uid, AuditEvent.LOGIN_SUCCESS, "Login Google berhasil (${user.email}).")
            user.toAuthenticated()
        }

    override suspend fun signUp(email: String, password: String): AppResult<Unit> = authCall {
        val auth = firebase.requireAuth()
        val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
        val user = result.user ?: error("Registrasi gagal.")
        // Email verifikasi langsung dikirim setelah registrasi.
        runCatching { user.sendEmailVerification().await() }
        auditLog.log(user.uid, AuditEvent.LOGIN_SUCCESS, "Registrasi akun baru (${user.email}).")
        Unit
    }

    override suspend fun signIn(email: String, password: String): AppResult<AuthState.Authenticated> =
        authCall {
            val auth = firebase.requireAuth()
            auth.signInWithEmailAndPassword(email.trim(), password).await()
            val user = auth.currentUser ?: error("Login gagal.")
            auditLog.log(user.uid, AuditEvent.LOGIN_SUCCESS, "Login email berhasil (${user.email}).")
            user.toAuthenticated()
        }

    override suspend fun sendEmailVerification(): AppResult<Unit> = authCall {
        val user = firebase.requireAuth().currentUser
            ?: throw FirebaseAuthInvalidUserException("no-user", "Belum login.")
        user.sendEmailVerification().await()
        auditLog.log(
            user.uid,
            AuditEvent.EMAIL_VERIFICATION_SENT,
            "Email verifikasi dikirim ke ${user.email}."
        )
        Unit
    }

    override suspend fun sendPasswordReset(email: String): AppResult<Unit> = authCall {
        val auth = firebase.requireAuth()
        auth.sendPasswordResetEmail(email.trim()).await()
        Unit
    }

    override suspend fun reloadUser(): AppResult<AuthState> = authCall {
        val user = firebase.requireAuth().currentUser
            ?: throw FirebaseAuthInvalidUserException("no-user", "Belum login.")
        user.reload().await()
        user.toAuthenticated()
    }

    override suspend fun signOut() {
        val uid = currentUid()
        if (uid != null) {
            auditLog.log(uid, AuditEvent.LOGOUT, "Pengguna keluar dari akun.")
        }
        firebase.auth?.signOut()
    }

    /** Menjalankan operasi auth dengan penerjemahan galat ke Bahasa Indonesia. */
    private suspend fun <T> authCall(block: suspend () -> T): AppResult<T> = try {
        AppResult.Success(block())
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        AppResult.Failure(mapAuthError(t), t)
    }

    private fun mapAuthError(t: Throwable): String = when (t) {
        is FirebaseNotConfiguredException -> FIREBASE_NOT_CONFIGURED_MESSAGE
        is CancellationException -> context.getString(R.string.auth_error_unknown)
        is FirebaseAuthInvalidUserException -> when {
            t.errorCode.contains("EMAIL_NOT_FOUND", true) ||
                t.errorCode.contains("USER_NOT_FOUND", true) ||
                t.errorCode.contains("user-not-found", true) ->
                context.getString(R.string.auth_error_user_not_found)
            else -> context.getString(R.string.auth_error_unknown)
        }
        is FirebaseAuthInvalidCredentialsException -> when {
            t.errorCode.contains("INVALID_EMAIL", true) ||
                t.errorCode.contains("invalid-email", true) ->
                context.getString(R.string.auth_error_invalid_email)
            t.errorCode.contains("MALFORMED_EMAIL", true) ->
                context.getString(R.string.auth_error_invalid_email)
            else -> context.getString(R.string.auth_error_wrong_password)
        }
        is FirebaseAuthUserCollisionException -> when {
            t.errorCode.contains("EMAIL_ALREADY_IN_USE", true) ||
                t.errorCode.contains("email-already-in-use", true) ->
                context.getString(R.string.auth_error_email_in_use)
            t.errorCode.contains("WEAK_PASSWORD", true) ||
                t.errorCode.contains("weak-password", true) ->
                context.getString(R.string.auth_error_weak_password)
            else -> context.getString(R.string.auth_error_unknown)
        }
        is FirebaseAuthException -> when {
            t.errorCode.contains("TOO_MANY_REQUESTS", true) ||
                t.errorCode.contains("too-many-requests", true) ->
                context.getString(R.string.auth_error_too_many_attempts)
            t.errorCode.contains("NETWORK", true) ->
                context.getString(R.string.auth_error_network)
            t.errorCode.contains("OPERATION_NOT_ALLOWED", true) ->
                "Metode login belum diaktifkan di Firebase Console. " +
                    "Aktifkan Email/Password di Authentication > Sign-in method."
            else -> context.getString(R.string.auth_error_unknown)
        }
        else -> when {
            t.message?.contains("network", true) == true ->
                context.getString(R.string.auth_error_network)
            else -> context.getString(R.string.auth_error_unknown)
        }
    }
}
