package com.fantrative.transactionflow.ui.screens.auth

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.InputValidator
import com.fantrative.transactionflow.domain.model.ThemeMode
import com.fantrative.transactionflow.domain.repository.AuthRepository
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Status UI layar lupa password. */
data class ForgotPasswordUiState(
    val email: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null,
)

@HiltViewModel
class ForgotPasswordViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ForgotPasswordUiState())
    val uiState: StateFlow<ForgotPasswordUiState> = _uiState.asStateFlow()

    /** Tema aktif (mengikuti pengaturan aplikasi). */
    val themeMode: StateFlow<ThemeMode> = settingsRepository.settings
        .map { it.themeMode }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    fun onEmailChange(value: String) {
        _uiState.update {
            it.copy(email = value, error = null, successMessage = null)
        }
    }

    fun sendResetLink() {
        val state = _uiState.value
        if (state.loading) return
        if (!InputValidator.isValidEmail(state.email)) {
            _uiState.update { it.copy(error = "Masukkan alamat email yang valid.") }
            return
        }
        _uiState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            when (val result = authRepository.sendPasswordReset(email = state.email.trim())) {
                is AppResult.Success<*> -> _uiState.update {
                    it.copy(
                        loading = false,
                        successMessage = "Tautan reset password telah dikirim " +
                            "ke email Anda.",
                    )
                }

                is AppResult.Failure -> _uiState.update {
                    it.copy(loading = false, error = result.message)
                }
            }
        }
    }
}

/**
 * Layar lupa kata sandi: kirim tautan reset ke email terdaftar.
 * Desain monokrom konsisten dengan Authentication Center.
 */
@Composable
fun ForgotPasswordScreen(
    navController: NavHostController,
    viewModel: ForgotPasswordViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val emailValid = InputValidator.isValidEmail(state.email)

    AuthMonoTheme(themeMode = themeMode) {
        AuthScreenScaffold {
            Row(modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Kembali ke login",
                    )
                }
            }
            Spacer(Modifier.height(4.dp))

            AuthTitle(
                title = "Lupa Kata Sandi?",
                description = "Masukkan email terdaftar Anda. Kami akan mengirim " +
                    "tautan untuk mengatur ulang kata sandi.",
            )
            Spacer(Modifier.height(20.dp))

            AuthTextField(
                label = "Email",
                value = state.email,
                onValueChange = viewModel::onEmailChange,
                leadingIcon = Icons.Filled.Email,
                keyboardType = KeyboardType.Email,
                isError = state.email.isNotBlank() && !emailValid,
                supportingText = if (state.email.isNotBlank() && !emailValid) {
                    "Format email tidak valid."
                } else {
                    null
                },
            )
            AuthErrorText(message = state.error)
            AuthInfoText(message = state.successMessage)
            Spacer(Modifier.height(12.dp))

            AuthPrimaryButton(
                text = "Kirim Link Pemulihan",
                onClick = viewModel::sendResetLink,
                enabled = emailValid && !state.loading,
                loading = state.loading,
            )
            Spacer(Modifier.height(10.dp))

            TextButton(onClick = { navController.popBackStack() }) {
                Text(
                    text = "Kembali ke Masuk",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            AuthFooter()
            Spacer(Modifier.height(12.dp))
        }
    }
}
