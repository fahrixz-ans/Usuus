package com.fantrative.transactionflow.ui.screens.auth

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.core.InputValidator
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.auth.AuthProviderRegistry
import com.fantrative.transactionflow.domain.auth.AuthProviders
import com.fantrative.transactionflow.domain.auth.ProviderAvailability
import com.fantrative.transactionflow.domain.model.ThemeMode
import com.fantrative.transactionflow.domain.model.UserProfile
import com.fantrative.transactionflow.domain.repository.AuthRepository
import com.fantrative.transactionflow.domain.repository.AuthState
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/** Ringkasan satu baris penyedia pada Authentication Center. */
data class ProviderRow(
    val id: String,
    val label: String,
    /** Terhubung / belum terhubung / tidak tersedia. */
    val connected: Boolean,
    val available: Boolean,
)

/** Status UI Authentication Center. */
data class AuthCenterUiState(
    val loading: Boolean = true,
    val uid: String? = null,
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val phoneNumber: String = "",
    val emailVerified: Boolean = false,
    val isAnonymous: Boolean = false,
    val joinedAtMillis: Long = 0L,
    val linkedProviders: List<String> = emptyList(),
    val providers: List<ProviderRow> = emptyList(),
    val availability: ProviderAvailability = AuthProviderRegistry.resolve(false),
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
)

/**
 * ViewModel pusat autentikasi: info akun, status penyedia (connect/unlink),
 * ubah kata sandi, kirim ulang verifikasi, dan penghapusan akun.
 */
@HiltViewModel
class AuthCenterViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    currentUser: CurrentUser,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthCenterUiState(uid = currentUser.uid))
    val uiState: StateFlow<AuthCenterUiState> = _uiState.asStateFlow()

    /** Dikirim setelah akun berhasil dihapus (UI kembali ke login). */
    private val _accountDeletedEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val accountDeletedEvent: SharedFlow<Unit> = _accountDeletedEvent.asSharedFlow()

    val themeMode: StateFlow<ThemeMode> = settingsRepository.settings
        .map { it.themeMode }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, ThemeMode.SYSTEM)

    init {
        // Pantau status auth (provider terhubung berubah saat linking/unlink).
        viewModelScope.launch {
            authRepository.authState.collect { authState ->
                if (authState is AuthState.Authenticated) {
                    val availability = AuthProviderRegistry.resolve(
                        googleWebClientIdConfigured = hasGoogleWebClientId(appContext)
                    )
                    val linked = authState.linkedProviders
                    _uiState.update {
                        it.copy(
                            uid = authState.uid,
                            email = authState.email,
                            emailVerified = authState.emailVerified,
                            isAnonymous = authState.isAnonymous,
                            phoneNumber = authState.phoneNumber,
                            linkedProviders = linked,
                            availability = availability,
                            loading = false,
                            providers = providerRows(linked, availability),
                        )
                    }
                }
            }
        }
        // Profil Firestore (nama, foto, tanggal bergabung).
        viewModelScope.launch {
            val uid = currentUser.uid?.takeIf { it.isNotBlank() } ?: return@launch
            userRepository.observeProfile(uid).collect { profile ->
                if (profile != null) {
                    _uiState.update {
                        it.copy(
                            displayName = profile.displayName,
                            photoUrl = profile.photoUrl,
                            joinedAtMillis = profile.createdAt,
                        )
                    }
                }
            }
        }
    }

    private fun providerRows(
        linked: List<String>,
        availability: ProviderAvailability,
    ): List<ProviderRow> = listOf(
        ProviderRow(
            AuthProviders.PASSWORD,
            "Email & Kata Sandi",
            linked.contains(AuthProviders.PASSWORD),
            availability.emailPassword,
        ),
        ProviderRow(
            AuthProviders.PHONE,
            "Nomor Telepon",
            linked.contains(AuthProviders.PHONE),
            availability.phone,
        ),
        ProviderRow(
            AuthProviders.GOOGLE,
            "Google",
            linked.contains(AuthProviders.GOOGLE),
            availability.google,
        ),
        ProviderRow(
            AuthProviders.APPLE,
            "Apple",
            linked.contains(AuthProviders.APPLE),
            availability.apple,
        ),
    )

    fun consumeMessage() {
        _uiState.update { it.copy(message = null, error = null) }
    }

    /** Kirim ulang email verifikasi. */
    fun resendVerification() {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            when (val result = authRepository.sendEmailVerification()) {
                is AppResult.Success<*> ->
                    _uiState.update {
                        it.copy(busy = false, message = "Email verifikasi telah dikirim.")
                    }

                is AppResult.Failure ->
                    _uiState.update { it.copy(busy = false, error = result.message) }
            }
        }
    }

    /**
     * Ubah kata sandi (autentikasi ulang dengan sandi lama dilakukan repository).
     */
    fun changePassword(currentPassword: String, newPassword: String) {
        if (_uiState.value.busy) return
        when (InputValidator.validatePassword(newPassword)) {
            InputValidator.PasswordValidation.TooShort -> {
                _uiState.update { it.copy(error = "Kata sandi baru minimal 8 karakter.") }
                return
            }

            InputValidator.PasswordValidation.MissingLetterOrDigit -> {
                _uiState.update {
                    it.copy(error = "Kata sandi baru harus mengandung huruf dan angka.")
                }
                return
            }

            InputValidator.PasswordValidation.Valid -> Unit
        }
        if (currentPassword.isBlank()) {
            _uiState.update { it.copy(error = "Masukkan kata sandi saat ini.") }
            return
        }
        _uiState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = authRepository.changePassword(currentPassword, newPassword)) {
                is AppResult.Success<*> ->
                    _uiState.update {
                        it.copy(busy = false, message = "Kata sandi berhasil diubah.")
                    }

                is AppResult.Failure ->
                    _uiState.update { it.copy(busy = false, error = result.message) }
            }
        }
    }

    /**
     * Melepas penyedia. Menolak bila itu satu-satunya cara masuk akun.
     */
    fun unlinkProvider(providerId: String) {
        val state = _uiState.value
        if (state.busy) return
        if (state.linkedProviders.size <= 1) {
            _uiState.update {
                it.copy(
                    error = "Tidak bisa melepas satu-satunya metode login. " +
                        "Hubungkan metode lain terlebih dahulu."
                )
            }
            return
        }
        _uiState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = authRepository.unlinkProvider(providerId)) {
                is AppResult.Success<*> ->
                    _uiState.update {
                        it.copy(busy = false, message = "Metode login dilepas.")
                    }

                is AppResult.Failure ->
                    _uiState.update { it.copy(busy = false, error = result.message) }
            }
        }
    }

    /**
     * Hapus akun permanen: seluruh data Firestore + identitas Firebase.
     * Butuh sesi login yang baru (recent) — repository memetakan galatnya.
     */
    fun deleteAccount() {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = authRepository.deleteAccount()) {
                is AppResult.Success<*> -> {
                    _uiState.update { it.copy(busy = false) }
                    _accountDeletedEvent.emit(Unit)
                }

                is AppResult.Failure ->
                    _uiState.update { it.copy(busy = false, error = result.message) }
            }
        }
    }

    /** Tanggal bergabung terformat (atau null bila belum ada). */
    fun formattedJoinedDate(): String? {
        val millis = _uiState.value.joinedAtMillis
        if (millis <= 0L) return null
        return try {
            val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
            DateUtils.formatForDisplay(date)
        } catch (t: Throwable) {
            null
        }
    }
}
