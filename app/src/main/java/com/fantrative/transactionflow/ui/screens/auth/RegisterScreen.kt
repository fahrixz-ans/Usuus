package com.fantrative.transactionflow.ui.screens.auth

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.InputValidator
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.components.TFTextField
import kotlinx.coroutines.delay

/**
 * Layar pendaftaran: nama lengkap, email, password + konfirmasi.
 * Setelah sukses, info "Akun dibuat!" tampil sebentar lalu pengguna
 * diarahkan ke layar verifikasi email lewat [onRegisterSuccess].
 */
@Composable
fun RegisterScreen(
    navController: NavHostController,
    onRegisterSuccess: () -> Unit,
    viewModel: RegisterViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.successEvent.collect {
            // Beri waktu membaca info sukses sebelum berpindah ke layar verifikasi.
            delay(1500)
            onRegisterSuccess()
        }
    }

    val emailValid = InputValidator.isValidEmail(state.email)
    val passwordValid = InputValidator.validatePassword(state.password) ==
        InputValidator.PasswordValidation.Valid
    val confirmValid = state.confirmPassword.isNotEmpty() &&
        state.confirmPassword == state.password
    val formValid = InputValidator.isValidName(state.name) &&
        emailValid && passwordValid && confirmValid

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Text(
                text = "Daftar",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Buat akun agar data keuanganmu tersimpan aman di cloud.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))

            TFCard(modifier = Modifier.fillMaxWidth()) {
                TFTextField(
                    label = "Nama Lengkap",
                    value = state.name,
                    onValueChange = viewModel::onNameChange,
                    isError = state.name.isNotBlank() && !InputValidator.isValidName(state.name),
                )
                TFTextField(
                    label = "Email",
                    value = state.email,
                    onValueChange = viewModel::onEmailChange,
                    keyboardType = KeyboardType.Email,
                    isError = state.email.isNotBlank() && !emailValid,
                )
                TFTextField(
                    label = "Password",
                    value = state.password,
                    onValueChange = viewModel::onPasswordChange,
                    keyboardType = KeyboardType.Password,
                    visualTransformation = PasswordVisualTransformation(),
                    supportingText = "Minimal 8 karakter dengan huruf dan angka",
                    isError = state.password.isNotBlank() && !passwordValid,
                )
                TFTextField(
                    label = "Konfirmasi Password",
                    value = state.confirmPassword,
                    onValueChange = viewModel::onConfirmPasswordChange,
                    keyboardType = KeyboardType.Password,
                    visualTransformation = PasswordVisualTransformation(),
                    supportingText = if (state.confirmPassword.isNotBlank() && !confirmValid) {
                        "Konfirmasi password belum sama"
                    } else {
                        null
                    },
                    isError = state.confirmPassword.isNotBlank() && !confirmValid,
                )
                if (state.error != null) {
                    Text(
                        text = state.error.orEmpty(),
                        color = MaterialTheme.colorScheme.tertiary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (state.successMessage != null) {
                    Text(
                        text = state.successMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Box {
                    PrimaryButton(
                        text = "Daftar",
                        onClick = viewModel::signUp,
                        enabled = formValid && !state.loading,
                    )
                    if (state.loading) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }

            TextButton(onClick = { navController.popBackStack() }) {
                Text(
                    text = "Sudah punya akun? Masuk",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
