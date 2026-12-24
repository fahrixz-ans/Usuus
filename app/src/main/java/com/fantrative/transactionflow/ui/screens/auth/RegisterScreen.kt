package com.fantrative.transactionflow.ui.screens.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.navigation.Routes
import kotlinx.coroutines.delay

/**
 * Layar pendaftaran: nama, email, kata sandi + konfirmasi, indikator
 * kekuatan kata sandi, dan metode alternatif (telepon & Google).
 */
@Composable
fun RegisterScreen(
    navController: NavHostController,
    onRegisterSuccess: () -> Unit,
    viewModel: RegisterViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.successEvent.collect {
            // Beri waktu pesan sukses terlihat sebelum pindah layar.
            delay(1200)
            onRegisterSuccess()
        }
    }

    val anyBusy = state.loading
    val formFilled = state.name.isNotBlank() && state.email.isNotBlank() &&
        state.password.isNotBlank() && state.confirmPassword.isNotBlank()

    AuthMonoTheme(themeMode = themeMode) {
        AuthScreenScaffold {
            // Tombol kembali ke login.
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
                title = "Buat Akun",
                description = "Mulai perjalanan keuangan yang lebih teratur.",
            )
            Spacer(Modifier.height(20.dp))

            AuthTextField(
                label = "Nama Lengkap",
                value = state.name,
                onValueChange = viewModel::onNameChange,
                leadingIcon = Icons.Filled.Person,
                isError = state.nameError != null,
                supportingText = state.nameError,
            )
            Spacer(Modifier.height(4.dp))
            AuthTextField(
                label = "Email",
                value = state.email,
                onValueChange = viewModel::onEmailChange,
                leadingIcon = Icons.Filled.Email,
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Email,
                isError = state.emailError != null,
                supportingText = state.emailError,
            )
            Spacer(Modifier.height(4.dp))
            AuthPasswordField(
                label = "Kata Sandi",
                value = state.password,
                onValueChange = viewModel::onPasswordChange,
                isError = state.passwordError != null,
                supportingText = state.passwordError,
            )
            Spacer(Modifier.height(8.dp))
            PasswordStrengthBar(password = state.password)
            Spacer(Modifier.height(4.dp))
            AuthPasswordField(
                label = "Konfirmasi Kata Sandi",
                value = state.confirmPassword,
                onValueChange = viewModel::onConfirmPasswordChange,
                isError = state.confirmError != null,
                supportingText = state.confirmError,
            )

            AuthErrorText(message = state.error)
            Spacer(Modifier.height(8.dp))

            AuthPrimaryButton(
                text = "Buat Akun",
                onClick = viewModel::signUp,
                enabled = formFilled && !anyBusy,
                loading = state.loading,
            )
            AuthInfoText(message = state.successMessage)

            Spacer(Modifier.height(16.dp))
            AuthDivider(label = "atau daftar dengan")
            Spacer(Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AuthAlternativeButton(
                    text = "Daftar dengan Nomor Telepon",
                    onClick = { navController.navigate(Routes.phoneAuth()) },
                    enabled = !anyBusy,
                ) {
                    Icon(Icons.Filled.PhoneIphone, contentDescription = null)
                }
                Text(
                    text = "Nomor telepon baru otomatis membuat akun baru; " +
                        "nomor yang sudah terdaftar masuk ke akun yang sama.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(20.dp))
            AuthBottomLink(
                prompt = "Sudah punya akun?",
                actionLabel = "Masuk",
                onClick = { navController.popBackStack() },
            )
            Spacer(Modifier.height(12.dp))
            AuthFooter()
            Spacer(Modifier.height(12.dp))
        }
    }
}
