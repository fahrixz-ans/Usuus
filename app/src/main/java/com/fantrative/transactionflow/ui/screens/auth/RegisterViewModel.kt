package com.fantrative.transactionflow.ui.screens.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.InputValidator
import com.fantrative.transactionflow.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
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
)

@HiltViewModel
class RegisterViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    /** Dikirim ketika pendaftaran berhasil; layar menampilkan info lalu navigasi. */
    private val _successEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val successEvent: SharedFlow<Unit> = _successEvent.asSharedFlow()

    fun onNameChange(value: String) {
        _uiState.value = _uiState.value.copy(name = value, error = null)
    }

    fun onEmailChange(value: String) {
        _uiState.value = _uiState.value.copy(email = value, error = null)
    }

    fun onPasswordChange(value: String) {
        _uiState.value = _uiState.value.copy(password = value, error = null)
    }

    fun onConfirmPasswordChange(value: String) {
        _uiState.value = _uiState.value.copy(confirmPassword = value, error = null)
    }

    fun setError(message: String?) {
        _uiState.value = _uiState.value.copy(error = message)
    }

    fun signUp() {
        val state = _uiState.value
        if (state.loading) return
        if (!InputValidator.isValidName(state.name)) {
            _uiState.value = state.copy(error = "Nama lengkap wajib diisi (maks. 60 karakter).")
            return
        }
        if (!InputValidator.isValidEmail(state.email)) {
            _uiState.value = state.copy(error = "Format email tidak valid.")
            return
        }
        when (InputValidator.validatePassword(state.password)) {
            InputValidator.PasswordValidation.TooShort -> {
                _uiState.value = state.copy(error = "Password minimal 8 karakter.")
                return
            }
            InputValidator.PasswordValidation.MissingLetterOrDigit -> {
                _uiState.value = state.copy(error = "Password harus mengandung huruf dan angka.")
                return
            }
            InputValidator.PasswordValidation.Valid -> Unit
        }
        if (state.confirmPassword != state.password) {
            _uiState.value = state.copy(error = "Konfirmasi password tidak sama.")
            return
        }
        _uiState.value = state.copy(loading = true, error = null)
        viewModelScope.launch {
            val result = authRepository.signUp(
                email = state.email.trim(),
                password = state.password,
            )
            when (result) {
                is AppResult.Success<*> -> {
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        successMessage = "Akun dibuat! Cek email untuk verifikasi.",
                    )
                    _successEvent.emit(Unit)
                }
                is AppResult.Failure -> {
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        error = result.message,
                    )
                }
            }
        }
    }
}
