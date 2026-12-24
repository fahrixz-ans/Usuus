package com.fantrative.transactionflow.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.UserProfile
import com.fantrative.transactionflow.domain.repository.AuthRepository
import com.fantrative.transactionflow.domain.repository.AuthState
import com.fantrative.transactionflow.domain.repository.UserRepository
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.SectionTitle
import com.fantrative.transactionflow.ui.components.StatusChip
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.components.TFTextField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

private const val LOGIN_REQUIRED_MESSAGE = "Silakan login terlebih dahulu."

/** Kondisi UI layar Profil. */
data class ProfileUiState(
    val uid: String? = null,
    val profile: UserProfile? = null,
    val loading: Boolean = true,
    val saving: Boolean = false,
    val message: String? = null,
    /** Sesi tamu aktif (untuk chip MODE TAMU). */
    val isGuest: Boolean = false,
    val phoneNumber: String = "",
)

/**
 * ViewModel profil: data pengguna realtime (nama, email, verifikasi, foto)
 * dan penyimpanan perubahan nama tampilan.
 */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val authRepository: AuthRepository,
    currentUser: CurrentUser,
) : ViewModel() {

    private val uid = currentUser.uid?.takeIf { it.isNotBlank() }

    private val _uiState = MutableStateFlow(ProfileUiState(uid = uid))
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val profileFlow = if (uid == null) {
                flowOf(null)
            } else {
                userRepository.observeProfile(uid)
            }
            profileFlow.collect { profile ->
                _uiState.update { it.copy(profile = profile, loading = false) }
            }
        }
        // Status tamu & nomor telepon realtime dari Firebase Auth.
        viewModelScope.launch {
            authRepository.authState.collect { authState ->
                if (authState is AuthState.Authenticated) {
                    _uiState.update {
                        it.copy(
                            isGuest = authState.isAnonymous,
                            phoneNumber = authState.phoneNumber,
                        )
                    }
                }
            }
        }
    }

    /** Simpan nama tampilan baru (photoUrl tidak diubah). */
    fun saveDisplayName(name: String) {
        val currentUid = uid ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(saving = true) }
            val result: AppResult<Unit> =
                userRepository.updateProfile(currentUid, trimmed, null)
            result
                .onSuccess {
                    _uiState.update {
                        it.copy(saving = false, message = "Nama berhasil disimpan")
                    }
                }
                .onFailure { message ->
                    _uiState.update { it.copy(saving = false, message = message) }
                }
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }
}

/**
 * Layar Profil: avatar (inisial/foto), nama yang dapat diedit, email +
 * status verifikasi, tanggal bergabung, dan info ID pengguna.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(navController: NavHostController) {
    val viewModel: ProfileViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val message = uiState.message
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Profil Saya") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                // Inset status bar sudah dikonsumsi scaffold utama.
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        when {
            uiState.uid == null -> {
                ErrorState(
                    message = LOGIN_REQUIRED_MESSAGE,
                    modifier = Modifier.padding(innerPadding),
                )
            }

            uiState.loading && uiState.profile == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            else -> {
                val profile = uiState.profile ?: UserProfile(uid = uiState.uid.orEmpty())
                var nameInput by remember(profile.displayName) {
                    mutableStateOf(profile.displayName)
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(8.dp))

                    // Avatar besar: foto (bila ada) atau inisial dalam lingkaran.
                    if (profile.photoUrl.isNotBlank()) {
                        AsyncImage(
                            model = profile.photoUrl,
                            contentDescription = "Foto profil",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(96.dp)
                                .clip(CircleShape),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = initialsOf(profile.displayName, profile.email),
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    // Nama, email + status verifikasi, tanggal bergabung.
                    TFCard(modifier = Modifier.fillMaxWidth()) {
                        if (uiState.isGuest) {
                            StatusChip(label = "MODE TAMU", positive = false)
                        }
                        TFTextField(
                            label = "Nama",
                            value = nameInput,
                            onValueChange = { nameInput = it },
                        )
                        if (uiState.saving) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Menyimpan…",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        PrimaryButton(
                            text = "Simpan Nama",
                            enabled = nameInput.isNotBlank() && !uiState.saving &&
                                nameInput.trim() != profile.displayName,
                            onClick = { viewModel.saveDisplayName(nameInput) },
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = profile.email.ifBlank { "—" },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (profile.emailVerified) {
                                StatusChip(label = "Terverifikasi", positive = true)
                            } else {
                                StatusChip(label = "Belum Verifikasi", positive = false)
                            }
                        }
                        if (profile.createdAt > 0L) {
                            val joinedDate = Instant.ofEpochMilli(profile.createdAt)
                                .atZone(ZoneId.systemDefault())
                                .toLocalDate()
                            Text(
                                text = "Bergabung ${DateUtils.formatForDisplay(joinedDate)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    // Info akun: ID pengguna + pintasan Pusat Autentikasi.
                    SectionTitle("Info Akun", modifier = Modifier.fillMaxWidth())
                    TFCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "ID Pengguna",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = uiState.uid.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (uiState.phoneNumber.isNotBlank()) {
                            Text(
                                text = "Nomor: ${uiState.phoneNumber}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        PrimaryButton(
                            text = "Buka Pusat Autentikasi",
                            onClick = {
                                navController.navigate(Routes.AUTH_CENTER) {
                                    launchSingleTop = true
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

/** Inisial nama tampilan (dua huruf pertama) atau email bila nama kosong. */
private fun initialsOf(displayName: String, email: String): String {
    val source = displayName.trim().ifBlank { email.substringBefore("@") }
    val parts = source.split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}
