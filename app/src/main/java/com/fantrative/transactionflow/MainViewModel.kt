package com.fantrative.transactionflow

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.data.sync.SyncIdentity
import com.fantrative.transactionflow.data.sync.SyncScheduler
import com.fantrative.transactionflow.data.sync.SyncStatusTracker
import com.fantrative.transactionflow.data.sync.SyncStatusUi
import com.fantrative.transactionflow.data.work.NotificationScheduler
import com.fantrative.transactionflow.domain.model.AppSettings
import com.fantrative.transactionflow.domain.model.UserProfile
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.UserRepository
import com.fantrative.transactionflow.security.AppLockManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MainUiState(
    val isLoading: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val locked: Boolean = false,
)

/**
 * ViewModel akar aplikasi TANPA LOGIN:
 * - Startup: muat pengaturan lokal → tampilkan Dashboard langsung.
 * - Inisialisasi data lokal (profil, akun default, kategori) di latar belakang.
 * - Penjadwalan notifikasi & sinkronisasi awal di latar belakang.
 * - Tidak pernah menunggu jaringan / Firestore untuk menampilkan UI.
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val userRepository: UserRepository,
    private val identity: SyncIdentity,
    private val appLockManager: AppLockManager,
    private val notificationScheduler: NotificationScheduler,
    private val syncScheduler: SyncScheduler,
    syncStatusTracker: SyncStatusTracker,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    /** Status koneksi + sinkronisasi untuk indikator Dashboard. */
    val syncStatus: StateFlow<SyncStatusUi> = syncStatusTracker.status

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    init {
        // Pengaturan lokal (DataStore) — cepat, tanpa jaringan.
        viewModelScope.launch {
            val first = settingsRepository.settings.first()
            _uiState.update { it.copy(settings = first, isLoading = false) }
        }
        viewModelScope.launch {
            settingsRepository.settings.collect { s ->
                _uiState.update { it.copy(settings = s) }
            }
        }
        viewModelScope.launch {
            appLockManager.locked.collect { locked ->
                _uiState.update { it.copy(locked = locked) }
            }
        }

        // Data awal lokal + penjadwalan — tidak memblokir tampilan.
        appLockManager.currentUid = identity.uid
        appLockManager.onAppStarted()
        viewModelScope.launch {
            runCatching {
                userRepository.ensureUserInitialized(
                    UserProfile(
                        uid = identity.uid,
                        displayName = "Tamu",
                        isAnonymous = true,
                    ),
                )
            }
            notificationScheduler.scheduleAll()
            syncScheduler.requestSync()
        }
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
}
