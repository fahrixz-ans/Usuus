package com.fantrative.transactionflow.ui.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.InputValidator
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.components.TFTextField
import kotlinx.coroutines.launch

/**
 * Layar masuk: form email/password + login Google via Credential Manager.
 * Saat login sukses, [onLoginSuccess] dipanggil (dipantau dari successEvent).
 */
@Composable
fun LoginScreen(
    navController: NavHostController,
    onLoginSuccess: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activityContext = LocalContext.current
    val scope = rememberCoroutineScope()

    // Login sukses (email atau Google) → lanjut ke aplikasi.
    LaunchedEffect(Unit) {
        viewModel.successEvent.collect { onLoginSuccess() }
    }

    val formValid = InputValidator.isValidEmail(state.email) && state.password.isNotBlank()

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
            Spacer(Modifier.height(32.dp))
            Icon(
                imageVector = Icons.Filled.SwapHoriz,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Transaction Flow",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(24.dp))

            TFCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Masuk",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                TFTextField(
                    label = "Email",
                    value = state.email,
                    onValueChange = viewModel::onEmailChange,
                    keyboardType = KeyboardType.Email,
                )
                TFTextField(
                    label = "Password",
                    value = state.password,
                    onValueChange = viewModel::onPasswordChange,
                    keyboardType = KeyboardType.Password,
                    visualTransformation = PasswordVisualTransformation(),
                )
                if (state.error != null) {
                    Text(
                        text = state.error.orEmpty(),
                        color = MaterialTheme.colorScheme.tertiary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Box {
                    PrimaryButton(
                        text = "Masuk",
                        onClick = viewModel::signIn,
                        enabled = formValid && !state.loading && !state.googleLoading,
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
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !state.loading && !state.googleLoading) {
                                scope.launch {
                                    viewModel.setGoogleLoading(true)
                                    val context = activityContext
                                    val clientId = runCatching {
                                        val id = context.resources.getIdentifier(
                                            "default_web_client_id",
                                            "string",
                                            context.packageName,
                                        )
                                        if (id != 0) context.getString(id) else null
                                    }.getOrNull()
                                    if (clientId == null) {
                                        viewModel.setGoogleLoading(false)
                                        viewModel.setError(
                                            "Login Google belum dikonfigurasi. " +
                                                "Lihat FIREBASE_SETUP.md."
                                        )
                                        return@launch
                                    }
                                    try {
                                        val credentialManager =
                                            androidx.credentials.CredentialManager.create(context)
                                        val googleIdOption = com.google.android.libraries.identity
                                            .googleid.GetGoogleIdOption.Builder()
                                            .setServerClientId(clientId)
                                            .setFilterByAuthorizedAccounts(false)
                                            .build()
                                        val request = androidx.credentials
                                            .GetCredentialRequest.Builder()
                                            .addCredentialOption(googleIdOption)
                                            .build()
                                        val result = credentialManager.getCredential(context, request)
                                        val credential = result.credential
                                        if (credential is androidx.credentials.CustomCredential &&
                                            credential.type == com.google.android.libraries
                                                .identity.googleid.GoogleIdTokenCredential
                                                .TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                                        ) {
                                            val googleCredential = com.google.android.libraries
                                                .identity.googleid.GoogleIdTokenCredential
                                                .createFrom(credential.data)
                                            viewModel.signInWithGoogle(googleCredential.idToken)
                                        } else {
                                            viewModel.setGoogleLoading(false)
                                        }
                                    } catch (e: androidx.credentials.exceptions.GetCredentialCancellationException) {
                                        viewModel.setGoogleLoading(
                                            false
                                        ) // pengguna membatalkan — bukan error
                                    } catch (e: Exception) {
                                        viewModel.setGoogleLoading(false)
                                        viewModel.setError("Login Google gagal. Silakan coba lagi.")
                                    }
                                }
                            }
                            .padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Masuk dengan Google",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (state.googleLoading) {
                            Spacer(Modifier.width(10.dp))
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                        }
                    }
                }
            }

            TextButton(onClick = { navController.navigate(Routes.FORGOT_PASSWORD) }) {
                Text(
                    text = "Lupa password?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { navController.navigate(Routes.REGISTER) }) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ) {
                            append("Belum punya akun? ")
                        }
                        withStyle(
                            SpanStyle(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        ) {
                            append("Daftar")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
