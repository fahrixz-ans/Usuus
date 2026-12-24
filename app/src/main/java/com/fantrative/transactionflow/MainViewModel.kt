package com.fantrative.transactionflow

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.work.NotificationScheduler
import com.fantrative.transactionflow.domain.model.AppSettings
import com.fantrative.transactionflow.domain.model.UserProfile
import com.fantrative.transactionflow.domain.repository.AuthRepository
import com.fantrative.transactionflow.domain.repository.AuthState
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.UserRepository
import com.fantrative.transactionflow.security.AppLockManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MainUiState(
    val isLoading: Boolean = true,
    val firebaseConfigured: Boolean = true,
    val authState: AuthState = AuthState.Loading,
    val settings: AppSettings = AppSettings(),
    val locked: Boolean = false,
)

/**
 * ViewModel akar aplikasi: sesi login, pengaturan global, app lock,
 * penjadwalan notifikasi, dan inisialisasi data pengguna.
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val settingsRepository: SettingsRepository,
    private val userRepository: UserRepository,
    private val firebaseProvider: FirebaseProvider,
    private val appLockManager: AppLockManager,
    private val notificationScheduler: NotificationScheduler,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val authState: StateFlow<AuthState> = authRepository.authState
        .stateIn(viewModelScope, SharingStarted.Eagerly, AuthState.Loading)

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    init {
        viewModelScope.launch {
            authState.collect { state ->
                if (state is AuthState.Authenticated) {
                    appLockManager.currentUid = state.uid
                    onUserAuthenticated(state)
                } else if (state is AuthState.NotConfigured) {
                    _uiState.value = _uiState.value.copy(firebaseConfigured = false)
                }
                _uiState.value = _uiState.value.copy(authState = state, isLoading = false)
            }
        }
        viewModelScope.launch {
            settings.collect { s -> _uiState.value = _uiState.value.copy(settings = s) }
        }
        viewModelScope.launch {
            appLockManager.locked.collect { locked ->
                _uiState.value = _uiState.value.copy(locked = locked)
            }
        }
        appLockManager.onAppStarted()
    }

    private suspend fun onUserAuthenticated(state: AuthState.Authenticated) {
        // Sesi tamu tanpa email memakai nama default "Tamu".
        val fallbackName = when {
            state.isAnonymous -> "Tamu"
            state.email.isNotBlank() -> state.email.substringBefore('@')
            else -> "Tamu"
        }
        val profile = UserProfile(
            uid = state.uid,
            displayName = state.displayName.ifBlank { fallbackName },
            email = state.email,
            emailVerified = state.emailVerified,
            phoneNumber = state.phoneNumber,
            isAnonymous = state.isAnonymous,
            lastLoginAt = System.currentTimeMillis(),
        )
        val ensureResult = userRepository.ensureUserInitialized(profile)
        if (ensureResult is AppResult.Failure) {
            // Data awal gagal dibuat; pesan akan tampil lewat layar galat.
            _uiState.value = _uiState.value.copy(isLoading = false)
        }
        settingsRepository.pullCloudSettings(state.uid)
        notificationScheduler.scheduleAll()
    }

    fun onAppStarted() {
        appLockManager.onAppStarted()
    }

    fun onAppBackgrounded() {
        appLockManager.onAppBackground(_uiState.value.settings)
    }

    fun onUnlocked() {
        appLockManager.onUnlocked()
    }

    fun onUnlockFailed(reason: String) {
        appLockManager.onUnlockFailed(reason)
    }

    fun setOnboardingDone() {
        viewModelScope.launch { settingsRepository.setOnboardingDone() }
    }

    fun signOut() {
        viewModelScope.launch { authRepository.signOut() }
    }
}
