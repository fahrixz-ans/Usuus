package com.fantrative.transactionflow.ui.screens.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.InputValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Status UI layar masuk. */
data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val googleLoading: Boolean = false,
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val authRepository: com.fantrative.transactionflow.domain.repository.AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    /** Dikirim satu kali ketika login sukses (email atau Google). */
    private val _successEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val successEvent: SharedFlow<Unit> = _successEvent.asSharedFlow()

    fun onEmailChange(value: String) {
        _uiState.value = _uiState.value.copy(email = value, error = null)
    }

    fun onPasswordChange(value: String) {
        _uiState.value = _uiState.value.copy(password = value, error = null)
    }

    /** Galat umum (mis. dari proses login Google) untuk ditampilkan di layar. */
    fun setError(message: String?) {
        _uiState.value = _uiState.value.copy(error = message)
    }

    /** Penanda status proses login Google (Credential Manager). */
    fun setGoogleLoading(loading: Boolean) {
        _uiState.value = _uiState.value.copy(googleLoading = loading)
    }

    fun signIn() {
        val state = _uiState.value
        if (state.loading || state.googleLoading) return
        if (!InputValidator.isValidEmail(state.email)) {
            _uiState.value = state.copy(error = "Format email tidak valid.")
            return
        }
        if (state.password.isBlank()) {
            _uiState.value = state.copy(error = "Password tidak boleh kosong.")
            return
        }
        _uiState.value = state.copy(loading = true, error = null)
        viewModelScope.launch {
            val result = authRepository.signIn(
                email = state.email.trim(),
                password = state.password,
            )
            when (result) {
                is AppResult.Success<*> -> {
                    _uiState.value = _uiState.value.copy(loading = false)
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

    fun signInWithGoogle(idToken: String) {
        if (_uiState.value.googleLoading) return
        setGoogleLoading(true)
        viewModelScope.launch {
            val result = authRepository.signInWithGoogle(idToken)
            when (result) {
                is AppResult.Success<*> -> {
                    _uiState.value = _uiState.value.copy(googleLoading = false)
                    _successEvent.emit(Unit)
                }
                is AppResult.Failure -> {
                    _uiState.value = _uiState.value.copy(
                        googleLoading = false,
                        error = result.message,
                    )
                }
            }
        }
    }
}
