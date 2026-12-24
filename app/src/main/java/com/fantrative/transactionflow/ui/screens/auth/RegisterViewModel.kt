package com.fantrative.transactionflow.ui.screens.auth

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.InputValidator
import com.fantrative.transactionflow.domain.auth.AuthProviderRegistry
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

/** Status UI layar pendaftaran. */
data class RegisterUiState(
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null,
    val submitted: Boolean = false,
    val nameError: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val confirmError: String? = null,
)

@HiltViewModel
class RegisterViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val authRepository: AuthRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    /** Dikirim ketika pendaftaran berhasil; layar menampilkan info lalu navigasi. */
    private val _successEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val successEvent: SharedFlow<Unit> = _successEvent.asSharedFlow()

    val themeMode: StateFlow<ThemeMode> = settingsRepository.settings
        .map { it.themeMode }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, ThemeMode.SYSTEM)

    fun onNameChange(value: String) {
        _uiState.update {
            it.copy(
                name = value,
                error = null,
                nameError = if (it.submitted && !InputValidator.isValidName(value)) {
                    "Nama lengkap wajib diisi (maks. 60 karakter)."
                } else {
                    null
                },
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
                passwordError = passwordErrorFor(value, it.submitted),
                confirmError = if (it.confirmPassword.isNotEmpty() &&
                    it.confirmPassword != value
                ) {
                    "Konfirmasi password tidak sama."
                } else {
                    null
                },
            )
        }
    }

    fun onConfirmPasswordChange(value: String) {
        _uiState.update {
            it.copy(
                confirmPassword = value,
                error = null,
                confirmError = if (it.submitted && value != it.password) {
                    "Konfirmasi password tidak sama."
                } else {
                    null
                },
            )
        }
    }

    private fun passwordErrorFor(password: String, submitted: Boolean): String? {
        if (!submitted) return null
        return when (InputValidator.validatePassword(password)) {
            InputValidator.PasswordValidation.TooShort ->
                "Password minimal 8 karakter."

            InputValidator.PasswordValidation.MissingLetterOrDigit ->
                "Password harus mengandung huruf dan angka."

            InputValidator.PasswordValidation.Valid -> null
        }
    }

    fun setError(message: String?) {
        _uiState.update { it.copy(error = message) }
    }

    fun signUp() {
        val state = _uiState.value
        if (state.loading) return
        _uiState.update { it.copy(submitted = true) }

        var valid = true
        if (!InputValidator.isValidName(state.name)) {
            _uiState.update { it.copy(nameError = "Nama lengkap wajib diisi (maks. 60 karakter).") }
            valid = false
        }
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
                _uiState.update { it.copy(passwordError = "Password harus mengandung huruf dan angka.") }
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
            val result = authRepository.signUp(
                name = state.name.trim(),
                email = state.email.trim(),
                password = state.password,
            )
            when (result) {
                is AppResult.Success<*> -> {
                    _uiState.update {
                        it.copy(
                            loading = false,
                            successMessage = "Akun dibuat! Cek email untuk verifikasi.",
                        )
                    }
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
}
