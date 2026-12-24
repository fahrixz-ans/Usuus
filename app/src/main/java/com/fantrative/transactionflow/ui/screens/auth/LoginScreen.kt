package com.fantrative.transactionflow.ui.screens.auth

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.domain.auth.AuthProviders
import com.fantrative.transactionflow.navigation.Routes
import kotlinx.coroutines.launch

/**
 * Layar masuk — pusat autentikasi dengan lima metode:
 * Email/Kata Sandi (utama), Nomor Telepon (OTP), Google, Apple, dan Tamu.
 * Desain monokrom fintech, mengikuti tema aplikasi.
 */
@Composable
fun LoginScreen(
    navController: NavHostController,
    onLoginSuccess: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val activityContext = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var showGuestDialog by remember { mutableStateOf(false) }

    // Login sukses (email/Google/tamu) → lanjut ke aplikasi.
    LaunchedEffect(Unit) {
        viewModel.successEvent.collect { onLoginSuccess() }
    }

    // Tombol aktif selama kedua kolom terisi (pesan validasi tampil saat kirim).
    val anyBusy = state.loading || state.googleLoading || state.guestLoading
    val formFilled = state.email.isNotBlank() && state.password.isNotBlank()

    AuthMonoTheme(themeMode = themeMode) {
        AuthScreenScaffold {
            AuthHeader(
                themeMode = themeMode,
                onToggleTheme = viewModel::cycleTheme,
            )
            Spacer(Modifier.height(28.dp))

            AuthTitle(
                title = "Selamat Datang",
                description = "Masuk ke akunmu untuk mengelola keuangan.",
            )
            Spacer(Modifier.height(20.dp))

            // ------------------------------ form utama ----------------------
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
                label = "Password",
                value = state.password,
                onValueChange = viewModel::onPasswordChange,
                isError = state.passwordError != null,
                supportingText = state.passwordError,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { navController.navigate(Routes.FORGOT_PASSWORD) }) {
                    Text(
                        text = "Lupa kata sandi?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            AuthErrorText(message = state.error)
            Spacer(Modifier.height(4.dp))

            AuthPrimaryButton(
                text = "Masuk",
                onClick = viewModel::signIn,
                enabled = formFilled && !anyBusy,
                loading = state.loading,
            )

            // ------------------------------ metode alternatif ---------------
            val availability = state.providerAvailability
            if (availability.anyAlternative) {
                Spacer(Modifier.height(16.dp))
                AuthDivider()
                Spacer(Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (availability.phone) {
                        AuthAlternativeButton(
                            text = "Lanjutkan dengan Nomor Telepon",
                            onClick = { navController.navigate(Routes.phoneAuth()) },
                            enabled = !anyBusy,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhoneIphone,
                                contentDescription = null,
                            )
                        }
                    }
                    if (availability.google) {
                        GoogleAuthButton(
                            enabled = !anyBusy,
                            loading = state.googleLoading,
                            onError = viewModel::setError,
                            onIdToken = { token ->
                                viewModel.setGoogleLoading(true)
                                viewModel.signInWithGoogle(token)
                            },
                        )
                    }
                    if (availability.apple) {
                        AuthAlternativeButton(
                            text = "Lanjutkan dengan Apple",
                            onClick = {
                                val activity =
                                    activityContext as? Activity
                                        ?: return@AuthAlternativeButton
                                viewModel.signInWithApple(activity)
                            },
                            enabled = !anyBusy,
                        ) {
                            AppleGlyph()
                        }
                    }
                    if (availability.anonymous) {
                        AuthAlternativeButton(
                            text = "Lanjutkan sebagai Tamu",
                            onClick = { showGuestDialog = true },
                            enabled = !anyBusy,
                            loading = state.guestLoading,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = null,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            AuthBottomLink(
                prompt = "Belum punya akun?",
                actionLabel = "Daftar sekarang",
                onClick = { navController.navigate(Routes.REGISTER) },
            )
            Spacer(Modifier.height(12.dp))
            AuthFooter()
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showGuestDialog) {
        GuestConfirmDialog(
            onConfirm = {
                showGuestDialog = false
                viewModel.signInAsGuest()
            },
            onDismiss = { showGuestDialog = false },
        )
    }
}

/**
 * Tombol Google dengan Credential Manager (Google Identity Services).
 * Client ID dibaca dari resource default_web_client_id; bila belum ada,
 * tombol ini tidak ditampilkan (ketersediaan dicek lewat provider registry).
 */
@Composable
private fun GoogleAuthButton(
    enabled: Boolean,
    loading: Boolean,
    onError: (String?) -> Unit,
    onIdToken: (String) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // Scope untuk memanggil Credential Manager dari dalam onClick.
    val scope = rememberCoroutineScope()
    AuthAlternativeButton(
        text = "Lanjutkan dengan Google",
        onClick = {
            val activity = context as? Activity
            if (activity == null) {
                onError("Login Google hanya bisa dari layar aplikasi.")
                return@AuthAlternativeButton
            }
            val clientId = runCatching {
                val id = context.resources.getIdentifier(
                    "default_web_client_id",
                    "string",
                    context.packageName,
                )
                if (id != 0) context.getString(id) else null
            }.getOrNull()
            if (clientId == null) {
                onError(
                    "Login Google belum dikonfigurasi. " +
                        "Lihat FIREBASE_SETUP.md."
                )
                return@AuthAlternativeButton
            }
            val credentialManager =
                androidx.credentials.CredentialManager.create(activity)
            val googleIdOption =
                com.google.android.libraries.identity.googleid
                    .GetGoogleIdOption.Builder()
                    .setServerClientId(clientId)
                    .setFilterByAuthorizedAccounts(false)
                    .build()
            val request = androidx.credentials.GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            scope.launch {
                try {
                    val result =
                        credentialManager.getCredential(activity, request)
                    val credential = result.credential
                    if (credential is androidx.credentials.CustomCredential &&
                        credential.type ==
                        com.google.android.libraries.identity.googleid
                            .GoogleIdTokenCredential
                            .TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                    ) {
                        val googleCredential =
                            com.google.android.libraries.identity.googleid
                                .GoogleIdTokenCredential.createFrom(credential.data)
                        onIdToken(googleCredential.idToken)
                    }
                } catch (e: androidx.credentials.exceptions.GetCredentialCancellationException) {
                    // Pengguna membatalkan — bukan galat.
                } catch (e: Exception) {
                    onError("Login Google gagal. Silakan coba lagi.")
                }
            }
        },
        enabled = enabled,
        loading = loading,
    ) {
        BrandGlyph(letter = "G")
    }
}
