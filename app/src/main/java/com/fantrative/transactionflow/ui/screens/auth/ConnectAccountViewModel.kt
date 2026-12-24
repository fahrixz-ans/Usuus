package com.fantrative.transactionflow.ui.screens.auth

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.InputValidator
import com.fantrative.transactionflow.domain.auth.AuthProviderRegistry
import com.fantrative.transactionflow.domain.auth.ProviderAvailability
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

/** Status UI layar hubungkan akun (upgrade tamu → permanen). */
data class ConnectAccountUiState(
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val loading: Boolean = false,
    val googleLoading: Boolean = false,
    val appleLoading: Boolean = false,
    val error: String? = null,
    val info: String? = null,
    val submitted: Boolean = false,
    val emailError: String? = null,
    val passwordError: String? = null,
    val confirmError: String? = null,
    val providerAvailability: ProviderAvailability = AuthProviderRegistry.resolve(false),
)

/**
 * ViewModel linking: menghubungkan email/Google/Apple/nomor ke UID tamu
 * aktif. UID TIDAK berubah dan seluruh data transaksi tetap utuh.
 */
@HiltViewModel
class ConnectAccountViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val authRepository: AuthRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConnectAccountUiState())
    val uiState: StateFlow<ConnectAccountUiState> = _uiState.asStateFlow()

    /** Dikirim ketika linking berhasil; layar kembali ke asal. */
    private val _linkedEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val linkedEvent: SharedFlow<Unit> = _linkedEvent.asSharedFlow()

    val themeMode: StateFlow<ThemeMode> = settingsRepository.settings
        .map { it.themeMode }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, ThemeMode.SYSTEM)

    init {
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
                passwordError = when {
                    !it.submitted -> null
                    InputValidator.validatePassword(value) ==
                        InputValidator.PasswordValidation.TooShort ->
                        "Password minimal 8 karakter."

                    InputValidator.validatePassword(value) ==
                        InputValidator.PasswordValidation.MissingLetterOrDigit ->
                        "Password harus mengandung huruf dan angka."

                    else -> null
                },
            )
        }
    }

    fun onConfirmPasswordChange(value: String) {
        _uiState.update {
            it.copy(
                confirmPassword = value,
                confirmError = if (it.submitted && value != it.password) {
                    "Konfirmasi password tidak sama."
                } else {
                    null
                },
            )
        }
    }

    /** Hubungkan email + kata sandi ke akun tamu aktif. */
    fun linkEmail() {
        val state = _uiState.value
        if (state.loading) return
        _uiState.update { it.copy(submitted = true) }

        var valid = true
        if (!InputValidator.isValidEmail(state.email)) {
            _uiState.update { it.copy(emailError = "Format email tidak valid.") }
            valid = false
        }
        when (InputValidator.validatePassword(state.password)) {
            InputValidator.PasswordValidation.TooShort -> {
                _uiState.update { it.copy(passwordError = "Password minimal 8 karakter.") }
                valid = false
            }

            InputValidator.PasswordValidation.MissingLetterOrDigit -> {
                _uiState.update {
                    it.copy(passwordError = "Password harus mengandung huruf dan angka.")
                }
                valid = false
            }

            InputValidator.PasswordValidation.Valid -> Unit
        }
        if (state.confirmPassword != state.password) {
            _uiState.update { it.copy(confirmError = "Konfirmasi password tidak sama.") }
            valid = false
        }
        if (!valid) return

        _uiState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            when (val result = authRepository.linkEmailPassword(
                email = state.email.trim(),
                password = state.password,
            )) {
                is AppResult.Success<*> -> {
                    _uiState.update {
                        it.copy(
                            loading = false,
                            info = "Akun berhasil dihubungkan. UID dan seluruh " +
                                "data Anda tetap sama.",
                        )
                    }
                    _linkedEvent.emit(Unit)
                }

                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            loading = false,
                            // credential-already-in-use diterjemahkan repository.
                            error = result.message,
                        )
                    }
                }
            }
        }
    }

    /** Hubungkan akun Google (idToken dari Credential Manager). */
    fun linkGoogle(idToken: String) {
        if (_uiState.value.googleLoading) return
        _uiState.update { it.copy(googleLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = authRepository.linkGoogleIdToken(idToken)) {
                is AppResult.Success<*> -> {
                    _uiState.update {
                        it.copy(
                            googleLoading = false,
                            info = "Akun Google berhasil dihubungkan.",
                        )
                    }
                    _linkedEvent.emit(Unit)
                }

                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(googleLoading = false, error = result.message)
                    }
                }
            }
        }
    }

    /** Hubungkan akun Apple via OAuth (aktif setelah provider dikonfigurasi). */
    fun linkApple(activity: android.app.Activity) {
        if (_uiState.value.appleLoading) return
        _uiState.update { it.copy(appleLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = authRepository.linkApple(activity)) {
                is AppResult.Success<*> -> {
                    _uiState.update {
                        it.copy(appleLoading = false, info = "Akun Apple berhasil dihubungkan.")
                    }
                    _linkedEvent.emit(Unit)
                }

                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(appleLoading = false, error = result.message)
                    }
                }
            }
        }
    }

    fun setError(message: String?) {
        _uiState.update { it.copy(error = message) }
    }
}
