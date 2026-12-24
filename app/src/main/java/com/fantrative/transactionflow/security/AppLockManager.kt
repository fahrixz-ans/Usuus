package com.fantrative.transactionflow.security

import com.fantrative.transactionflow.domain.model.AppSettings
import com.fantrative.transactionflow.domain.repository.AuditLogRepository
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pengelola kunci aplikasi (app lock):
 * - Layar kunci muncul saat PIN/biometrik aktif dan sesi berakhir
 *   (aplikasi baru dibuka atau auto-lock kehabisan waktu);
 * - Riwayat percobaan membuka aplikasi dicatat ke audit log.
 */
@Singleton
class AppLockManager @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val auditLogRepository: AuditLogRepository,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _locked = MutableStateFlow(true)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private var lastUnlockAt: Long = 0L

    /** Dipanggil saat MainActivity dimulai (process start / from recents). */
    fun onAppStarted() {
        scope.launch {
            val settings: AppSettings = settingsRepository.settings.first()
            _locked.value = settings.pinEnabled || settings.biometricEnabled
            if (_locked.value) {
                auditLog("APP_LOCK_OPENED", "Layar kunci ditampilkan.")
            }
        }
    }

    /** Dipanggil saat pengguna berhasil membuka kunci (PIN/biometrik). */
    fun onUnlocked() {
        lastUnlockAt = System.currentTimeMillis()
        _locked.value = false
        scope.launch {
            auditLog("APP_LOCK_OPENED", "Aplikasi berhasil dibuka.")
        }
    }

    /** Dipanggil saat percobaan kunci gagal. */
    fun onUnlockFailed(reason: String) {
        scope.launch {
            auditLog("APP_LOCK_FAILED", "Percobaan membuka aplikasi gagal: $reason")
        }
    }

    /** Dipanggil saat aplikasi masuk background (onStop). */
    fun onAppBackground(settings: AppSettings, now: Long = System.currentTimeMillis()) {
        // Auto-lock: kunci bila sudah melewati batas waktu sejak buka kunci.
        if (settings.autoLockMinutes > 0 &&
            now >= lastUnlockAt + settings.autoLockMinutes * 60_000L
        ) {
            if (settings.pinEnabled || settings.biometricEnabled) {
                _locked.value = true
            }
        }
    }

    private suspend fun auditLog(event: String, message: String) {
        // Audit log membutuhkan UID; dilewati bila belum login.
        runCatching {
            val uid = currentUid ?: return@runCatching
            auditLogRepository.log(
                uid,
                com.fantrative.transactionflow.domain.model.AuditEvent.valueOf(event),
                message,
            )
        }
    }

    // Diinjeksikan lewat setter untuk menghindari dependensi melingkar
    // (AuthRepository -> AuditLogRepository sudah ada; di sini cukup UID terakhir).
    @Volatile
    var currentUid: String? = null
}
