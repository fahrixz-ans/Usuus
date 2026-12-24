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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.domain.repository.AuthRepository
import com.fantrative.transactionflow.domain.repository.AuthState
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.SecondaryButton
import com.fantrative.transactionflow.ui.components.TFCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Status UI layar verifikasi email. */
data class VerifyEmailUiState(
    val email: String? = null,
    val sending: Boolean = false,
    val checking: Boolean = false,
    val info: String? = null,
    val error: String? = null,
)

@HiltViewModel
class VerifyEmailViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        VerifyEmailUiState(
            email = (authRepository.currentState as? AuthState.Authenticated)?.email,
        ),
    )
    val uiState: StateFlow<VerifyEmailUiState> = _uiState.asStateFlow()

    /** Dikirim ketika email sudah terverifikasi; layar lanjut ke HOME. */
    private val _verifiedEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val verifiedEvent: SharedFlow<Unit> = _verifiedEvent.asSharedFlow()

    init {
        // Email bisa datang setelah layar tampil; pantau aliran status auth.
        viewModelScope.launch {
            authRepository.authState.collect { authState ->
                if (authState is AuthState.Authenticated) {
                    _uiState.value = _uiState.value.copy(email = authState.email)
                }
            }
        }
    }

    fun resendEmail() {
        if (_uiState.value.sending) return
        _uiState.value = _uiState.value.copy(sending = true, error = null, info = null)
        viewModelScope.launch {
            when (val result = authRepository.sendEmailVerification()) {
                is AppResult.Success<*> -> _uiState.value = _uiState.value.copy(
                    sending = false,
                    info = "Email verifikasi telah dikirim.",
                )
                is AppResult.Failure -> _uiState.value = _uiState.value.copy(
                    sending = false,
                    error = result.message,
                )
            }
        }
    }

    fun checkVerified() {
        if (_uiState.value.checking) return
        _uiState.value = _uiState.value.copy(checking = true, error = null)
        viewModelScope.launch {
            when (val result = authRepository.reloadUser()) {
                is AppResult.Success<*> -> {
                    val auth = result.data
                    if (auth is AuthState.Authenticated && auth.emailVerified) {
                        _uiState.value = _uiState.value.copy(checking = false)
                        _verifiedEvent.emit(Unit)
                    } else {
                        _uiState.value = _uiState.value.copy(
                            checking = false,
                            error = "Email belum terverifikasi. " +
                                "Coba lagi setelah mengeklik tautan.",
                        )
                    }
                }
                is AppResult.Failure -> _uiState.value = _uiState.value.copy(
                    checking = false,
                    error = result.message,
                )
            }
        }
    }
}

/**
 * Layar verifikasi email: minta pengguna mengeklik tautan yang dikirim,
 * kirim ulang bila perlu, lalu periksa status verifikasi.
 */
@Composable
fun VerifyEmailScreen(
    navController: NavHostController,
    viewModel: VerifyEmailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Email terverifikasi → masuk ke aplikasi (HOME), bersihkan tumpukan login.
    LaunchedEffect(Unit) {
        viewModel.verifiedEvent.collect {
            navController.navigate(Routes.HOME) {
                popUpTo(Routes.LOGIN) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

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
            Spacer(Modifier.height(48.dp))
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(120.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Email,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(64.dp),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = "Verifikasi Email",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (state.email != null) {
                    "Kami mengirim tautan verifikasi ke ${state.email}"
                } else {
                    "Kami mengirim tautan verifikasi ke email Anda."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))

            TFCard(modifier = Modifier.fillMaxWidth()) {
                if (state.info != null) {
                    Text(
                        text = state.info.orEmpty(),
                        color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (state.error != null) {
                    Text(
                        text = state.error.orEmpty(),
                        color = MaterialTheme.colorScheme.tertiary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Box {
                    PrimaryButton(
                        text = "Kirim Ulang Email",
                        onClick = viewModel::resendEmail,
                        enabled = !state.sending && !state.checking,
                    )
                    if (state.sending) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
                Box {
                    SecondaryButton(
                        text = "Saya Sudah Verifikasi",
                        onClick = viewModel::checkVerified,
                        enabled = !state.sending && !state.checking,
                    )
                    if (state.checking) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            TextButton(onClick = { navController.popBackStack() }) {
                Text(
                    text = "Kembali ke Login",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
