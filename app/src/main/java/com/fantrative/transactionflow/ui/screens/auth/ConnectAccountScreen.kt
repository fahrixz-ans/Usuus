package com.fantrative.transactionflow.ui.screens.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.navigation.Routes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Layar "Hubungkan Akun Sekarang": upgrade akun tamu menjadi permanen
 * dengan linking Firebase — UID dan seluruh data tetap utuh.
 */
@Composable
fun ConnectAccountScreen(
    navController: NavHostController,
    viewModel: ConnectAccountViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val activityContext = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.linkedEvent.collect {
            delay(1200)
            navController.popBackStack()
        }
    }

    val anyBusy = state.loading || state.googleLoading || state.appleLoading
    val formFilled = state.email.isNotBlank() &&
        state.password.isNotBlank() &&
        state.confirmPassword.isNotBlank()

    AuthMonoTheme(themeMode = themeMode) {
        AuthScreenScaffold {
            Row(modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Kembali",
                    )
                }
            }
            Spacer(Modifier.height(4.dp))

            AuthTitle(
                title = "Hubungkan Akun Sekarang",
                description = "Ubah sesi tamu menjadi akun permanen. " +
                    "Seluruh data transaksi Anda tetap tersimpan dengan ID yang sama.",
            )
            Spacer(Modifier.height(16.dp))

            // Info keterbatasan mode tamu.
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Data tamu hanya bisa dipulihkan bila perangkat " +
                            "hilang setelah akun permanen dihubungkan. " +
                            "Hubungkan sekarang agar data tersimpan aman di cloud.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))

            // ------------------------------ email / sandi ------------------
            AuthTextField(
                label = "Email",
                value = state.email,
                onValueChange = viewModel::onEmailChange,
                leadingIcon = Icons.Filled.Email,
                keyboardType = KeyboardType.Email,
                isError = state.emailError != null,
                supportingText = state.emailError,
            )
            Spacer(Modifier.height(4.dp))
            AuthPasswordField(
                label = "Kata Sandi Baru",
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
                text = "Hubungkan Email & Sandi",
                onClick = viewModel::linkEmail,
                enabled = formFilled && !anyBusy,
                loading = state.loading,
            )

            AnimatedVisibility(
                visible = state.info != null,
                enter = expandVertically() + fadeIn(),
            ) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    AuthInfoText(message = state.info)
                }
            }

            // ------------------------------ metode lain --------------------
            val availability = state.providerAvailability
            Spacer(Modifier.height(16.dp))
            AuthDivider(label = "atau hubungkan dengan")
            Spacer(Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (availability.phone) {
                    AuthAlternativeButton(
                        text = "Hubungkan Nomor Telepon",
                        onClick = {
                            navController.navigate(Routes.phoneAuth(linkMode = true))
                        },
                        enabled = !anyBusy,
                    ) {
                        Icon(Icons.Filled.PhoneIphone, contentDescription = null)
                    }
                }
                if (availability.google) {
                    ConnectGoogleButton(
                        enabled = !anyBusy,
                        loading = state.googleLoading,
                        viewModel = viewModel,
                    )
                }
                if (availability.apple) {
                    AuthAlternativeButton(
                        text = "Hubungkan Apple",
                        onClick = {
                            val activity = activityContext as? android.app.Activity
                                ?: return@AuthAlternativeButton
                            viewModel.linkApple(activity)
                        },
                        enabled = !anyBusy,
                    ) {
                        AppleGlyph()
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "Jika email/nomor sudah dipakai akun lain, linking akan " +
                    "ditolak demi keamanan — silakan masuk dengan akun tersebut.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** Tombol Google untuk linking (Credential Manager). */
@Composable
private fun ConnectGoogleButton(
    enabled: Boolean,
    loading: Boolean,
    viewModel: ConnectAccountViewModel,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    AuthAlternativeButton(
        text = "Hubungkan Google",
        onClick = {
            val activity = context as? android.app.Activity
            if (activity == null) {
                viewModel.setError("Login Google hanya bisa dari layar aplikasi.")
                return@AuthAlternativeButton
            }
            val clientId = runCatching {
                val id = context.resources.getIdentifier(
                    "default_web_client_id",
                    "string",
                    context.packageName,
                )
                if (id != 0) context.getString(id) else null
            }.getOrNull() ?: run {
                viewModel.setError("Login Google belum dikonfigurasi. Lihat FIREBASE_SETUP.md.")
                return@AuthAlternativeButton
            }
            val credentialManager =
                androidx.credentials.CredentialManager.create(activity)
            val googleIdOption =
                com.google.android.libraries.identity.googleid.GetGoogleIdOption.Builder()
                    .setServerClientId(clientId)
                    .setFilterByAuthorizedAccounts(false)
                    .build()
            val request = androidx.credentials.GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            scope.launch {
                try {
                    val result = credentialManager.getCredential(activity, request)
                    val credential = result.credential
                    if (credential is androidx.credentials.CustomCredential &&
                        credential.type ==
                        com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
                            .TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                    ) {
                        val googleCredential =
                            com.google.android.libraries.identity.googleid
                                .GoogleIdTokenCredential.createFrom(credential.data)
                        viewModel.linkGoogle(googleCredential.idToken)
                    }
                } catch (e: androidx.credentials.exceptions.GetCredentialCancellationException) {
                    // dibatalkan pengguna
                } catch (e: Exception) {
                    viewModel.setError("Login Google gagal. Silakan coba lagi.")
                }
            }
        },
        enabled = enabled,
        loading = loading,
    ) {
        BrandGlyph(letter = "G")
    }
}
