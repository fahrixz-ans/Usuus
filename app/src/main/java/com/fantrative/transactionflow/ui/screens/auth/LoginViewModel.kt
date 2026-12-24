package com.fantrative.transactionflow.ui.screens.auth

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.InputValidator
import com.fantrative.transactionflow.domain.auth.AuthProviderRegistry
import com.fantrative.transactionflow.domain.auth.ProviderAvailability
import com.fantrative.transactionflow.domain.model.AppSettings
import com.fantrative.transactionflow.domain.model.ThemeMode
import com.fantrative.transactionflow.domain.repository.AuthRepository
import com.fantrative.transactionflow.domain.repository.SettingsRepository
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
import javax.inject.Inject

/** Status UI layar masuk. */
data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    /** Galat per-kolom (tampil setelah percobaan kirim pertama). */
    val emailError: String? = null,
    val passwordError: String? = null,
    val submitted: Boolean = false,
    val googleLoading: Boolean = false,
    val guestLoading: Boolean = false,
    val providerAvailability: ProviderAvailability = AuthProviderRegistry.resolve(
        googleWebClientIdConfigured = false
    ),
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val authRepository: AuthRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    /** Dikirim satu kali ketika login sukses (email/Google/tamu). */
    private val _successEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val successEvent: SharedFlow<Unit> = _successEvent.asSharedFlow()

    /** Tema aktif (mengikuti pengaturan aplikasi). */
    val themeMode: StateFlow<ThemeMode> = settingsRepository.settings
        .map { it.themeMode }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, ThemeMode.SYSTEM)

    init {
        // Ketersediaan Google bergantung resource google-services.json (runtime).
        _uiState.update {
            it.copy(
                providerAvailability = AuthProviderRegistry.resolve(
                    googleWebClientIdConfigured = hasGoogleWebClientId(appContext)
                )
            )
        }
    }

    fun onEmailChange(value: String) {
        _uiState.update {
            it.copy(
                email = value,
                error = null,
                emailError = if (it.submitted && !InputValidator.isValidEmail(value)) {
                    "Format email tidak valid."
                } else {
                    null
                },
            )
        }
    }

    fun onPasswordChange(value: String) {
        _uiState.update {
            it.copy(
                password = value,
                error = null,
                passwordError = if (it.submitted && value.isBlank()) {
                    "Kata sandi tidak boleh kosong."
                } else {
                    null
                },
            )
        }
    }

    /** Galat umum (mis. dari proses login Google) untuk ditampilkan di layar. */
    fun setError(message: String?) {
        _uiState.update { it.copy(error = message) }
    }

    /** Penanda status proses login Google (Credential Manager). */
    fun setGoogleLoading(loading: Boolean) {
        _uiState.update { it.copy(googleLoading = loading) }
    }

    /** Siklus tema: Sistem → Terang → Gelap (tersimpan di pengaturan). */
    fun cycleTheme() {
        viewModelScope.launch {
            settingsRepository.updateSettings { settings: AppSettings ->
                settings.copy(
                    themeMode = when (settings.themeMode) {
                        ThemeMode.SYSTEM -> ThemeMode.LIGHT
                        ThemeMode.LIGHT -> ThemeMode.DARK
                        ThemeMode.DARK -> ThemeMode.SYSTEM
                    }
                )
            }
        }
    }

    fun signIn() {
        val state = _uiState.value
        if (state.loading || state.googleLoading || state.guestLoading) return
        val emailValid = InputValidator.isValidEmail(state.email)
        val passwordValid = state.password.isNotBlank()
        _uiState.update { it.copy(submitted = true) }
        if (!emailValid) {
            _uiState.update { it.copy(emailError = "Format email tidak valid.") }
            return
        }
        if (!passwordValid) {
            _uiState.update { it.copy(passwordError = "Kata sandi tidak boleh kosong.") }
            return
        }
        _uiState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val result = authRepository.signIn(
                email = state.email.trim(),
                password = state.password,
            )
            when (result) {
                is AppResult.Success<*> -> {
                    _uiState.update { it.copy(loading = false) }
                    _successEvent.emit(Unit)
                }

                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(loading = false, error = result.message)
                    }
                }
            }
        }
    }

    fun signInWithGoogle(idToken: String) {
        if (_uiState.value.googleLoading) return
        setGoogleLoading(true)
        viewModelScope.launch {
            val result = authRepository.signInWithGoogle(idToken)
            when (result) {
                is AppResult.Success<*> -> {
                    _uiState.update { it.copy(googleLoading = false) }
                    _successEvent.emit(Unit)
                }

                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(googleLoading = false, error = result.message)
                    }
                }
            }
        }
    }

    /** Login Apple via OAuth Firebase (tombol hanya tampil bila provider aktif). */
    fun signInWithApple(activity: android.app.Activity) {
        if (!_uiState.value.providerAvailability.apple) return
        _uiState.update { it.copy(googleLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = authRepository.signInWithApple(activity)) {
                is AppResult.Success<*> -> {
                    _uiState.update { it.copy(googleLoading = false) }
                    _successEvent.emit(Unit)
                }

                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(googleLoading = false, error = result.message)
                    }
                }
            }
        }
    }

    /** Masuk sebagai tamu — dipanggil setelah pengguna mengonfirmasi popup. */
    fun signInAsGuest() {
        if (_uiState.value.guestLoading) return
        if (!_uiState.value.providerAvailability.anonymous) {
            setError("Mode tamu belum diaktifkan di Firebase Console.")
            return
        }
        _uiState.update { it.copy(guestLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = authRepository.signInAnonymously()) {
                is AppResult.Success<*> -> {
                    _uiState.update { it.copy(guestLoading = false) }
                    _successEvent.emit(Unit)
                }

                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(guestLoading = false, error = result.message)
                    }
                }
            }
        }
    }
}
