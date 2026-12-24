package com.fantrative.transactionflow.data.repository

import android.app.Activity
import android.content.Context
import com.fantrative.transactionflow.R
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.data.firebase.FIREBASE_NOT_CONFIGURED_MESSAGE
import com.fantrative.transactionflow.data.firebase.FirebaseNotConfiguredException
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.domain.auth.AuthProviders
import com.fantrative.transactionflow.domain.model.AuditEvent
import com.fantrative.transactionflow.domain.repository.AuditLogRepository
import com.fantrative.transactionflow.domain.repository.AuthRepository
import com.fantrative.transactionflow.domain.repository.AuthState
import com.fantrative.transactionflow.domain.repository.PhoneAuthEvent
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.WriteBatch
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firebase: FirebaseProvider,
    private val auditLog: AuditLogRepository,
) : AuthRepository {

    /** Scope khusus callback Firebase (callback datang dari thread utama). */
    private val callbackScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        isAnonymous = isAnonymous,
        phoneNumber = phoneNumber ?: "",
        linkedProviders = providerData.map { it.providerId }
            .filter { it != AuthProviders.FIREBASE },
    )

    // ------------------------------ email / password ----------------------

    override suspend fun signIn(
        email: String,
        password: String,
    ): AppResult<AuthState.Authenticated> = authCall {
        val auth = firebase.requireAuth()
        auth.signInWithEmailAndPassword(email.trim(), password).await()
        val user = auth.currentUser ?: error("Login gagal.")
        auditLog.log(user.uid, AuditEvent.LOGIN_SUCCESS, "Login email berhasil (${user.email}).")
        user.toAuthenticated()
    }

    override suspend fun signUp(
        name: String,
        email: String,
        password: String,
    ): AppResult<Unit> = authCall {
        val auth = firebase.requireAuth()
        val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
        val user = result.user ?: error("Registrasi gagal.")
        // Simpan nama lengkap sebagai displayName Firebase + profil publik.
        val profileUpdates = com.google.firebase.auth.userProfileChangeRequest {
            displayName = name.trim()
        }
        runCatching { user.updateProfile(profileUpdates).await() }
        // Email verifikasi langsung dikirim setelah registrasi.
        runCatching { user.sendEmailVerification().await() }
        auditLog.log(user.uid, AuditEvent.LOGIN_SUCCESS, "Registrasi akun baru (${user.email}).")
        Unit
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
        auditLog.log(
            auth.uid ?: "-",
            AuditEvent.PASSWORD_RESET_REQUESTED,
            "Permintaan reset password untuk $email."
        )
        auth.sendPasswordResetEmail(email.trim()).await()
        Unit
    }

    // ------------------------------ nomor telepon (OTP) -------------------

    override fun startPhoneVerification(
        activity: Activity,
        e164: String,
        linkMode: Boolean,
        onEvent: (PhoneAuthEvent) -> Unit,
    ) {
        val auth = firebase.auth
        if (auth == null) {
            onEvent(PhoneAuthEvent.Failed(FIREBASE_NOT_CONFIGURED_MESSAGE))
            return
        }
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                // SMS terbaca otomatis sistem — langsung tukarkan credential
                // tanpa memblokir thread utama.
                callbackScope.launch {
                    try {
                        if (linkMode) {
                            linkCredentialInternal(credential)
                        } else {
                            auth.signInWithCredential(credential).await()
                        }
                        val user = auth.currentUser
                        if (user == null) {
                            onEvent(
                                PhoneAuthEvent.Failed(
                                    context.getString(R.string.auth_error_otp_send_failed)
                                )
                            )
                        } else {
                            if (!linkMode) {
                                auditLog.log(
                                    user.uid,
                                    AuditEvent.LOGIN_SUCCESS,
                                    "Login nomor telepon berhasil (${user.phoneNumber})."
                                )
                            }
                            onEvent(PhoneAuthEvent.AutoVerified(user.toAuthenticated()))
                        }
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        onEvent(PhoneAuthEvent.Failed(mapAuthError(t)))
                    }
                }
            }

            override fun onVerificationFailed(exception: com.google.firebase.FirebaseException) {
                onEvent(PhoneAuthEvent.Failed(mapAuthError(exception)))
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken,
            ) {
                val uid = auth.currentUser?.uid
                if (uid != null) {
                    callbackScope.launch {
                        auditLog.log(
                            uid,
                            AuditEvent.PHONE_OTP_SENT,
                            "Kode OTP dikirim ke $e164."
                        )
                    }
                }
                onEvent(PhoneAuthEvent.CodeSent(verificationId))
            }
        }
        PhoneAuthProvider.getInstance(auth).verifyPhoneNumber(
            e164,
            60L,
            TimeUnit.SECONDS,
            activity,
            callbacks,
        )
    }

    override suspend fun verifyOtpAndSignIn(
        verificationId: String,
        code: String,
    ): AppResult<AuthState.Authenticated> = authCall {
        val auth = firebase.requireAuth()
        val credential = PhoneAuthProvider.getCredential(verificationId, code)
        auth.signInWithCredential(credential).await()
        val user = auth.currentUser ?: error("Login nomor telepon gagal.")
        auditLog.log(
            user.uid,
            AuditEvent.LOGIN_SUCCESS,
            "Login nomor telepon berhasil (${user.phoneNumber})."
        )
        user.toAuthenticated()
    }

    // ------------------------------ Google & Apple ------------------------

    override suspend fun signInWithGoogle(
        idToken: String,
    ): AppResult<AuthState.Authenticated> = authCall {
        val auth = firebase.requireAuth()
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        auth.signInWithCredential(credential).await()
        val user = auth.currentUser ?: error("Pengguna tidak ditemukan setelah login Google.")
        auditLog.log(user.uid, AuditEvent.LOGIN_SUCCESS, "Login Google berhasil (${user.email}).")
        user.toAuthenticated()
    }

    override suspend fun signInWithApple(
        activity: Activity,
    ): AppResult<AuthState.Authenticated> = authCall {
        val auth = firebase.requireAuth()
        val provider = appleProvider()
        val result = auth.startActivityForSignInWithProvider(activity, provider).await()
        val user = result.user ?: error("Login Apple gagal.")
        auditLog.log(user.uid, AuditEvent.LOGIN_SUCCESS, "Login Apple berhasil (${user.email}).")
        user.toAuthenticated()
    }

    // ------------------------------ mode tamu -----------------------------

    override suspend fun signInAnonymously(): AppResult<AuthState.Authenticated> = authCall {
        val auth = firebase.requireAuth()
        val result = auth.signInAnonymously().await()
        val user = result.user ?: error("Sesi tamu gagal dibuat.")
        auditLog.log(
            user.uid,
            AuditEvent.GUEST_SESSION_STARTED,
            "Sesi tamu (anonymous) dimulai."
        )
        user.toAuthenticated()
    }

    // ------------------------------ account linking -----------------------

    override suspend fun linkEmailPassword(
        email: String,
        password: String,
    ): AppResult<AuthState.Authenticated> = authCall {
        val credential = EmailAuthProvider.getCredential(email.trim(), password)
        linkCredentialInternal(credential)
    }

    override suspend fun linkGoogleIdToken(
        idToken: String,
    ): AppResult<AuthState.Authenticated> = authCall {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        linkCredentialInternal(credential)
    }

    override suspend fun linkApple(
        activity: Activity,
    ): AppResult<AuthState.Authenticated> = authCall {
        val user = firebase.requireAuth().currentUser
            ?: throw FirebaseAuthInvalidUserException("no-user", "Belum login.")
        val provider = appleProvider()
        val result = user.startActivityForLinkWithProvider(activity, provider).await()
        val linkedUser = result.user ?: user
        auditLog.log(
            linkedUser.uid,
            AuditEvent.PROVIDER_LINKED,
            "Metode Apple terhubung ke akun."
        )
        linkedUser.toAuthenticated()
    }

    override suspend fun verifyOtpAndLink(
        verificationId: String,
        code: String,
    ): AppResult<AuthState.Authenticated> = authCall {
        val credential = PhoneAuthProvider.getCredential(verificationId, code)
        linkCredentialInternal(credential)
    }

    override suspend fun unlinkProvider(
        providerId: String,
    ): AppResult<AuthState.Authenticated> = authCall {
        val user = firebase.requireAuth().currentUser
            ?: throw FirebaseAuthInvalidUserException("no-user", "Belum login.")
        user.unlink(providerId).await()
        val updated = firebase.requireAuth().currentUser
            ?: throw FirebaseAuthInvalidUserException("no-user", "Pengguna hilang setelah unlink.")
        auditLog.log(
            updated.uid,
            AuditEvent.PROVIDER_UNLINKED,
            "Metode $providerId dilepas dari akun."
        )
        updated.toAuthenticated()
    }

    /** Inti linking: UID tidak berubah, data tetap utuh. */
    private suspend fun linkCredentialInternal(
        credential: com.google.firebase.auth.AuthCredential,
    ): AuthState.Authenticated {
        val user = firebase.requireAuth().currentUser
            ?: throw FirebaseAuthInvalidUserException("no-user", "Belum login.")
        user.linkWithCredential(credential).await()
        val updated = firebase.requireAuth().currentUser ?: user
        val providerLabel = updated.providerData.mapNotNull { it.providerId }
            .filter { it != AuthProviders.FIREBASE }
            .joinToString(", ")
        auditLog.log(
            updated.uid,
            AuditEvent.GUEST_UPGRADED,
            "Akun tamu dihubungkan menjadi permanen (metode: $providerLabel)."
        )
        return updated.toAuthenticated()
    }

    // ------------------------------ pengelolaan akun ----------------------

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): AppResult<Unit> = authCall {
        val auth = firebase.requireAuth()
        val user = auth.currentUser
            ?: throw FirebaseAuthInvalidUserException("no-user", "Belum login.")
        val email = user.email
            ?: throw FirebaseAuthInvalidCredentialsException(
                "no-email",
                "Akun ini tidak memakai email/kata sandi."
            )
        // Autentikasi ulang wajib sebelum updatePassword.
        val reauth = EmailAuthProvider.getCredential(email, currentPassword)
        user.reauthenticate(reauth).await()
        user.updatePassword(newPassword).await()
        auditLog.log(user.uid, AuditEvent.PASSWORD_CHANGED, "Kata sandi berhasil diubah.")
        Unit
    }

    override suspend fun reauthenticateGoogle(idToken: String): AppResult<Unit> = authCall {
        val auth = firebase.requireAuth()
        val user = auth.currentUser
            ?: throw FirebaseAuthInvalidUserException("no-user", "Belum login.")
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        user.reauthenticate(credential).await()
        Unit
    }

    override suspend fun reloadUser(): AppResult<AuthState> = authCall {
        val user = firebase.requireAuth().currentUser
            ?: throw FirebaseAuthInvalidUserException("no-user", "Belum login.")
        user.reload().await()
        user.toAuthenticated()
    }

    override suspend fun deleteAccount(): AppResult<Unit> = authCall {
        val auth = firebase.requireAuth()
        val user = auth.currentUser
            ?: throw FirebaseAuthInvalidUserException("no-user", "Belum login.")
        // 1. Audit dulu (dokumen audit ikut terhapus di langkah 2).
        auditLog.log(
            user.uid,
            AuditEvent.ACCOUNT_DELETED,
            "Penghapusan akun dimulai oleh pemilik akun."
        )
        // 2. Hapus seluruh data Firestore milik UID (termasuk dokumen anak).
        wipeFirestoreData(user.uid)
        // 3. Hapus identitas Firebase (butuh sesi login yang baru/recent).
        user.delete().await()
        Unit
    }

    override suspend fun signOut() {
        val uid = currentUid()
        if (uid != null) {
            auditLog.log(uid, AuditEvent.LOGOUT, "Pengguna keluar dari akun.")
        }
        firebase.auth?.signOut()
    }

    // ------------------------------ hapus data Firestore ------------------

    /**
     * Menghapus semua koleksi users/{uid}/... yang dikenal aplikasi.
     * Android SDK tidak bisa mendaftar subkoleksi secara dinamis, maka
     * struktur diambil dari FirestorePaths (satu-satunya sumber kebenaran).
     */
    private suspend fun wipeFirestoreData(uid: String) {
        val db = firebase.db ?: return
        val base = FirestorePaths.userDoc(uid)
        val topCollections = listOf(
            FirestorePaths.accounts(uid),
            FirestorePaths.transactions(uid),
            FirestorePaths.categories(uid),
            FirestorePaths.budgets(uid),
            FirestorePaths.savingsGoals(uid),
            FirestorePaths.debts(uid),
            FirestorePaths.receivables(uid),
            FirestorePaths.bills(uid),
            FirestorePaths.subscriptions(uid),
            FirestorePaths.recurringTransactions(uid),
            FirestorePaths.transfers(uid),
            FirestorePaths.auditLogs(uid),
            FirestorePaths.backupsMetadata(uid),
            FirestorePaths.settingsDoc(uid),
            FirestorePaths.notificationSettingsDoc(uid),
        )
        for (path in topCollections) {
            val docs = db.document(path).parent.get().await().documents
            for (doc in docs) {
                // Subkoleksi bersarang: kontribusi & pembayaran.
                when {
                    path.contains("/savings_goals") ->
                        deleteCollection(db, "${doc.reference.path}/contributions")

                    path.contains("/debts") ->
                        deleteCollection(db, "${doc.reference.path}/payments")

                    path.contains("/receivables") ->
                        deleteCollection(db, "${doc.reference.path}/payments")
                }
                doc.reference.delete().await()
            }
        }
        db.document(base).delete().await()
    }

    private suspend fun deleteCollection(
        db: com.google.firebase.firestore.FirebaseFirestore,
        collectionPath: String,
    ) {
        val docs = db.collection(collectionPath).get().await().documents
        var batch: WriteBatch = db.batch()
        var ops = 0
        for (doc in docs) {
            batch.delete(doc.reference)
            ops++
            if (ops >= 450) {
                batch.commit().await()
                batch = db.batch()
                ops = 0
            }
        }
        if (ops > 0) batch.commit().await()
    }

    // ------------------------------ helper Apple --------------------------

    private fun appleProvider(): OAuthProvider =
        OAuthProvider.newBuilder(AuthProviders.APPLE)
            .setScopes(listOf("email", "name"))
            .build()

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
            t.errorCode.contains("USER_DISABLED", true) ||
                t.errorCode.contains("user-disabled", true) ->
                context.getString(R.string.auth_error_user_disabled)
            else -> context.getString(R.string.auth_error_user_not_found)
        }
        is FirebaseAuthInvalidCredentialsException -> when {
            t.errorCode.contains("INVALID_EMAIL", true) ||
                t.errorCode.contains("MALFORMED_EMAIL", true) ||
                t.errorCode.contains("invalid-email", true) ->
                context.getString(R.string.auth_error_invalid_email)
            t.errorCode.contains("INVALID_PHONE_NUMBER", true) ||
                t.errorCode.contains("invalid-phone-number", true) ->
                context.getString(R.string.auth_error_invalid_phone)
            t.errorCode.contains("INVALID_VERIFICATION_CODE", true) ||
                t.errorCode.contains("invalid-verification-code", true) ->
                context.getString(R.string.auth_error_invalid_code)
            t.errorCode.contains("SESSION_EXPIRED", true) ||
                t.errorCode.contains("session-expired", true) ->
                context.getString(R.string.auth_error_session_expired)
            else -> context.getString(R.string.auth_error_wrong_password)
        }
        is FirebaseAuthUserCollisionException -> when {
            t.errorCode.contains("EMAIL_ALREADY_IN_USE", true) ||
                t.errorCode.contains("email-already-in-use", true) ->
                context.getString(R.string.auth_error_email_in_use)
            t.errorCode.contains("CREDENTIAL_ALREADY_IN_USE", true) ||
                t.errorCode.contains("credential-already-in-use", true) ->
                context.getString(R.string.auth_error_credential_in_use)
            t.errorCode.contains("WEAK_PASSWORD", true) ||
                t.errorCode.contains("weak-password", true) ->
                context.getString(R.string.auth_error_weak_password)
            else -> context.getString(R.string.auth_error_unknown)
        }
        is FirebaseAuthRecentLoginRequiredException ->
            context.getString(R.string.auth_error_reauth_required)
        is FirebaseAuthException -> when {
            t.errorCode.contains("TOO_MANY_REQUESTS", true) ||
                t.errorCode.contains("too-many-requests", true) ->
                context.getString(R.string.auth_error_too_many_attempts)
            t.errorCode.contains("NETWORK", true) ->
                context.getString(R.string.auth_error_network)
            t.errorCode.contains("OPERATION_NOT_ALLOWED", true) ||
                t.errorCode.contains("operation-not-allowed", true) ->
                "Metode login belum diaktifkan di Firebase Console " +
                    "(Authentication → Sign-in method)."
            t.errorCode.contains("PROVIDER_ALREADY_LINKED", true) ||
                t.errorCode.contains("provider-already-linked", true) ->
                context.getString(R.string.auth_error_provider_already_linked)
            t.errorCode.contains("NO_SUCH_PROVIDER", true) ||
                t.errorCode.contains("no-such-provider", true) ->
                context.getString(R.string.auth_error_no_such_provider)
            t.errorCode.contains("INVALID_PHONE_NUMBER", true) ||
                t.errorCode.contains("invalid-phone-number", true) ->
                context.getString(R.string.auth_error_invalid_phone)
            t.errorCode.contains("INVALID_VERIFICATION_CODE", true) ||
                t.errorCode.contains("invalid-verification-code", true) ->
                context.getString(R.string.auth_error_invalid_code)
            t.errorCode.contains("SESSION_EXPIRED", true) ||
                t.errorCode.contains("session-expired", true) ->
                context.getString(R.string.auth_error_session_expired)
            else -> context.getString(R.string.auth_error_unknown)
        }
        else -> when {
            t.message?.contains("network", true) == true ->
                context.getString(R.string.auth_error_network)
            else -> context.getString(R.string.auth_error_unknown)
        }
    }
}
