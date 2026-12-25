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
import com.fantrative.transactionflow.domain.repository.UserRepository
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.components.TFTextField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/** Kondisi UI layar Profil. */
data class ProfileUiState(
    val uid: String? = null,
    val profile: UserProfile? = null,
    val loading: Boolean = true,
    val saving: Boolean = false,
    val message: String? = null,
)

/**
 * ViewModel profil lokal: data profil tersimpan di perangkat (dan
 * tersinkron ke cloud saat online). Tidak ada konsep akun/login.
 */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val userRepository: UserRepository,
    currentUser: CurrentUser,
) : ViewModel() {

    private val uid = currentUser.uid?.takeIf { it.isNotBlank() }

    private val _uiState = MutableStateFlow(ProfileUiState(uid = uid))
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val profileFlow = if (uid == null) {
                kotlinx.coroutines.flow.flowOf(null)
            } else {
                userRepository.observeProfile(uid)
            }
            profileFlow.collect { profile ->
                _uiState.update { it.copy(profile = profile, loading = false) }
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
 * Layar Profil: avatar (inisial/foto), nama yang dapat diedit, dan
 * tanggal mulai memakai aplikasi. Tanpa login — tidak ada email/UID/tombol
 * akun.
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
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        when {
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
                                text = initialsOf(profile.displayName),
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    TFCard(modifier = Modifier.fillMaxWidth()) {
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
                        if (profile.createdAt > 0L) {
                            val joinedDate = Instant.ofEpochMilli(profile.createdAt)
                                .atZone(ZoneId.systemDefault())
                                .toLocalDate()
                            Text(
                                text = "Mulai memakai aplikasi ${DateUtils.formatForDisplay(joinedDate)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

/** Inisial nama tampilan (dua huruf pertama). */
private fun initialsOf(displayName: String): String {
    val source = displayName.trim()
    val parts = source.split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}
