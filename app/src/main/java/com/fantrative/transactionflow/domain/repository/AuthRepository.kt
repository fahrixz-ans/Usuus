package com.fantrative.transactionflow.domain.repository

import android.app.Activity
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
        /** True bila sesi tamu (Firebase Anonymous). */
        val isAnonymous: Boolean = false,
        /** Nomor telepon E.164 ("" bila tidak ada). */
        val phoneNumber: String = "",
        /** Daftar ID penyedia yang terhubung (mis. password, phone, google.com). */
        val linkedProviders: List<String> = emptyList(),
    ) : AuthState
}

/** Peristiwa aliran verifikasi nomor telepon (OTP). */
sealed interface PhoneAuthEvent {
    /** Kode terkirim; pengguna memasukkan OTP pada layar verifikasi. */
    data class CodeSent(val verificationId: String) : PhoneAuthEvent

    /** Verifikasi otomatis berhasil (SMS terbaca sistem) tanpa input manual. */
    data class AutoVerified(val state: AuthState.Authenticated) : PhoneAuthEvent

    /** Gagal mengirim / memverifikasi (pesan sudah ramah pengguna). */
    data class Failed(val message: String) : PhoneAuthEvent
}

/**
 * Operasi autentikasi Firebase: Email/Password, Phone OTP, Google, Apple,
 * dan mode tamu (anonymous) termasuk account linking & pengelolaan akun.
 */
interface AuthRepository {

    /** Aliran status login; bertahan selama aplikasi hidup. */
    val authState: Flow<AuthState>

    val currentState: AuthState

    fun currentUid(): String?

    // ------------------------------ email / password ----------------------

    suspend fun signIn(email: String, password: String): AppResult<AuthState.Authenticated>

    /** Mendaftar akun baru; [name] tersimpan sebagai displayName Firebase. */
    suspend fun signUp(
        name: String,
        email: String,
        password: String,
    ): AppResult<Unit>

    suspend fun sendEmailVerification(): AppResult<Unit>

    suspend fun sendPasswordReset(email: String): AppResult<Unit>

    // ------------------------------ nomor telepon (OTP) -------------------

    /**
     * Memulai verifikasi nomor (format E.164). Hasil dikirim lewat [onEvent].
     * Bila [linkMode] true, credential otomatis dihubungkan ke akun aktif
     * (mode tamu) alih-alih membuat sesi login baru.
     * Firebase menangani reCAPTCHA, anti-abuse, dan SMS otomatis.
     */
    fun startPhoneVerification(
        activity: Activity,
        e164: String,
        linkMode: Boolean = false,
        onEvent: (PhoneAuthEvent) -> Unit,
    )

    /** Menukarkan kode OTP (dari [PhoneAuthEvent.CodeSent]) menjadi sesi login. */
    suspend fun verifyOtpAndSignIn(
        verificationId: String,
        code: String,
    ): AppResult<AuthState.Authenticated>

    // ------------------------------ Google & Apple ------------------------

    suspend fun signInWithGoogle(idToken: String): AppResult<AuthState.Authenticated>

    /** Login Apple via OAuth resmi (aktif setelah AuthProviders.APPLE_AUTH_ENABLED). */
    suspend fun signInWithApple(activity: Activity): AppResult<AuthState.Authenticated>

    // ------------------------------ mode tamu -----------------------------

    /** Sesi anonim: UID Firebase dibuat, data tersimpan normal per UID. */
    suspend fun signInAnonymously(): AppResult<AuthState.Authenticated>

    // ------------------------------ account linking -----------------------

    /**
     * Menghubungkan email + kata sandi ke akun yang sedang aktif (mis. tamu).
     * UID TIDAK berubah dan seluruh data tetap utuh.
     */
    suspend fun linkEmailPassword(
        email: String,
        password: String,
    ): AppResult<AuthState.Authenticated>

    suspend fun linkGoogleIdToken(idToken: String): AppResult<AuthState.Authenticated>

    suspend fun linkApple(activity: Activity): AppResult<AuthState.Authenticated>

    /** Menghubungkan nomor telepon (sudah lolos verifikasi OTP) ke akun aktif. */
    suspend fun verifyOtpAndLink(
        verificationId: String,
        code: String,
    ): AppResult<AuthState.Authenticated>

    /**
     * Melepas satu penyedia. Ditolak bila itu satu-satunya cara masuk —
     * UI wajib memeriksa dulu (lihat [Authenticated.linkedProviders]).
     */
    suspend fun unlinkProvider(providerId: String): AppResult<AuthState.Authenticated>

    // ------------------------------ pengelolaan akun ----------------------

    /**
     * Ubah kata sandi: butuh autentikasi ulang dengan kata sandi saat ini.
     */
    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): AppResult<Unit>

    /** Autentikasi ulang dengan Google (untuk tindakan sensitif). */
    suspend fun reauthenticateGoogle(idToken: String): AppResult<Unit>

    /** Muat ulang profil pengguna (mis. setelah mengeklik tautan verifikasi email). */
    suspend fun reloadUser(): AppResult<AuthState>

    /**
     * Menghapus akun permanen: menghapus seluruh data Firestore milik UID,
     * lalu menghapus pengguna Firebase. Butuh sesi login yang baru (recent);
     * bila Firebase menolak, kembalikan galat agar UI meminta login ulang.
     */
    suspend fun deleteAccount(): AppResult<Unit>

    suspend fun signOut()
}
