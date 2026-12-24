package com.fantrative.transactionflow.ui.screens.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.AppSettings
import com.fantrative.transactionflow.domain.model.AuditEvent
import com.fantrative.transactionflow.domain.model.AuditLogEntry
import com.fantrative.transactionflow.domain.repository.AuditLogRepository
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.security.BiometricHelper
import com.fantrative.transactionflow.security.PinManager
import com.fantrative.transactionflow.ui.components.ConfirmDialog
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.SectionTitle
import com.fantrative.transactionflow.ui.components.SecondaryButton
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.components.TFTextField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

private const val LOGIN_REQUIRED_MESSAGE = "Silakan login terlebih dahulu."

/** PIN harus 4-6 angka. */
private val PIN_PATTERN = Regex("^\\d{4,6}$")

/** Nama event audit log dalam Bahasa Indonesia. */
private fun auditEventLabel(event: AuditEvent): String = when (event) {
    AuditEvent.LOGIN_SUCCESS -> "Login berhasil"
    AuditEvent.LOGIN_FAILED -> "Login gagal"
    AuditEvent.LOGOUT -> "Keluar akun"
    AuditEvent.PASSWORD_RESET_REQUESTED -> "Reset password diminta"
    AuditEvent.EMAIL_VERIFICATION_SENT -> "Email verifikasi dikirim"
    AuditEvent.GUEST_SESSION_STARTED -> "Sesi tamu dimulai"
    AuditEvent.GUEST_UPGRADED -> "Akun tamu dihubungkan"
    AuditEvent.PROVIDER_LINKED -> "Metode login dihubungkan"
    AuditEvent.PROVIDER_UNLINKED -> "Metode login dilepas"
    AuditEvent.PHONE_OTP_SENT -> "Kode OTP dikirim"
    AuditEvent.PASSWORD_CHANGED -> "Kata sandi diubah"
    AuditEvent.ACCOUNT_DELETED -> "Akun dihapus"
    AuditEvent.PIN_ENABLED -> "PIN diaktifkan"
    AuditEvent.PIN_CHANGED -> "PIN diubah"
    AuditEvent.PIN_DISABLED -> "PIN dimatikan"
    AuditEvent.BIOMETRIC_ENABLED -> "Biometrik aktif"
    AuditEvent.BIOMETRIC_DISABLED -> "Biometrik dimatikan"
    AuditEvent.AUTO_LOCK_CHANGED -> "Auto-lock diubah"
    AuditEvent.BACKUP_CREATED -> "Backup dibuat"
    AuditEvent.BACKUP_RESTORED -> "Backup direstore"
    AuditEvent.BACKUP_FAILED -> "Backup gagal"
    AuditEvent.TRANSACTION_CREATED -> "Transaksi dibuat"
    AuditEvent.TRANSACTION_UPDATED -> "Transaksi diubah"
    AuditEvent.TRANSACTION_DELETED -> "Transaksi dihapus"
    AuditEvent.TRANSFER_CREATED -> "Transfer dibuat"
    AuditEvent.ACCOUNT_CREATED -> "Akun dibuat"
    AuditEvent.ACCOUNT_UPDATED -> "Akun diubah"
    AuditEvent.ACCOUNT_DEACTIVATED -> "Akun dinonaktifkan"
    AuditEvent.DATA_EXPORTED -> "Data diekspor"
    AuditEvent.APP_LOCK_OPENED -> "Kunci aplikasi terbuka"
    AuditEvent.APP_LOCK_FAILED -> "Percobaan buka kunci gagal"
    AuditEvent.RESTORE_REJECTED -> "Restore ditolak"
}

/** Kondisi UI layar Keamanan. */
data class SecurityUiState(
    val uid: String? = null,
    val settings: AppSettings = AppSettings(),
    val isPinSet: Boolean = false,
    val auditLog: List<AuditLogEntry> = emptyList(),
)

/**
 * ViewModel Keamanan: PIN aplikasi (buat/ubah/hapus), biometrik, auto-lock,
 * PIN tindakan sensitif, dan riwayat aktivitas (audit log terbaru).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SecurityViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val pinManager: PinManager,
    private val auditLogRepository: AuditLogRepository,
    private val biometricHelper: BiometricHelper,
    currentUser: CurrentUser,
) : ViewModel() {

    private val uid = MutableStateFlow(currentUser.uid?.takeIf { it.isNotBlank() })

    /** Pesan singkat untuk snackbar (tindakan PIN, dsb.). */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<SecurityUiState> = combine(
        settingsRepository.settings,
        pinManager.isPinSet,
        uid.flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else auditLogRepository.observeRecent(id, limit = 50L)
        },
    ) { settings, isPinSet, auditLog ->
        SecurityUiState(
            uid = uid.value,
            settings = settings,
            isPinSet = isPinSet,
            auditLog = auditLog,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SecurityUiState(uid = uid.value),
    )

    /** Apakah perangkat dapat memakai biometrik (sidik jari/wajah). */
    fun canUseBiometric(): Boolean = biometricHelper.canUseBiometric()

    /** Buat PIN pertama kali + aktifkan kunci aplikasi. */
    fun createPin(pin: String) {
        if (!PIN_PATTERN.matches(pin)) return
        viewModelScope.launch {
            runCatching { pinManager.setPin(pin) }
                .onSuccess {
                    settingsRepository.updateSettings { it.copy(pinEnabled = true) }
                    logEvent(AuditEvent.PIN_ENABLED, "PIN aplikasi diaktifkan.")
                    showMessage("PIN berhasil dibuat")
                }
                .onFailure { showMessage(it.message ?: "PIN gagal disimpan.") }
        }
    }

    /** Verifikasi PIN lama (langkah pertama sebelum mengubah PIN). */
    fun verifyCurrentPin(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(pinManager.verifyPin(pin)) }
    }

    /** Ubah PIN (sudah melewati verifikasi PIN lama). */
    fun changePin(newPin: String) {
        if (!PIN_PATTERN.matches(newPin)) return
        viewModelScope.launch {
            runCatching { pinManager.setPin(newPin) }
                .onSuccess {
                    settingsRepository.updateSettings { it.copy(pinEnabled = true) }
                    logEvent(AuditEvent.PIN_CHANGED, "PIN aplikasi diubah.")
                    showMessage("PIN berhasil diubah")
                }
                .onFailure { showMessage(it.message ?: "PIN gagal disimpan.") }
        }
    }

    /** Hapus PIN + matikan biometrik (kunci aplikasi tidak lagi aktif). */
    fun removePin() {
        viewModelScope.launch {
            pinManager.clearPin()
            settingsRepository.updateSettings {
                it.copy(pinEnabled = false, biometricEnabled = false)
            }
            logEvent(AuditEvent.PIN_DISABLED, "PIN aplikasi dimatikan.")
            showMessage("PIN berhasil dihapus")
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(biometricEnabled = enabled) }
            logEvent(
                if (enabled) AuditEvent.BIOMETRIC_ENABLED else AuditEvent.BIOMETRIC_DISABLED,
                if (enabled) "Biometrik diaktifkan." else "Biometrik dimatikan.",
            )
        }
    }

    fun setAutoLockMinutes(minutes: Int) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(autoLockMinutes = minutes) }
            logEvent(
                AuditEvent.AUTO_LOCK_CHANGED,
                if (minutes == 0) {
                    "Auto-lock dimatikan."
                } else {
                    "Auto-lock diubah menjadi $minutes menit."
                },
            )
        }
    }

    fun setSensitivePinEnabled(enabled: Boolean) {
        viewModelScope.launch {
            pinManager.setSensitivePinEnabled(enabled)
            settingsRepository.updateSettings { it.copy(pinForSensitiveActions = enabled) }
        }
    }

    fun showMessage(message: String) {
        _message.value = message
    }

    fun consumeMessage() {
        _message.value = null
    }

    private fun logEvent(event: AuditEvent, message: String) {
        val id = uid.value ?: return
        viewModelScope.launch { auditLogRepository.log(id, event, message) }
    }
}

/**
 * Layar Keamanan: PIN aplikasi, biometrik, auto-lock, PIN tindakan sensitif,
 * dan riwayat aktivitas (audit log) pada seksi terakhir daftar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityScreen(navController: NavHostController) {
    val viewModel: SecurityViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val canUseBiometric = remember { viewModel.canUseBiometric() }

    var showCreatePinDialog by remember { mutableStateOf(false) }
    var showVerifyPinDialog by remember { mutableStateOf(false) }
    var showNewPinDialog by remember { mutableStateOf(false) }
    var showRemovePinDialog by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message!!)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Keamanan") },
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
        if (uiState.uid == null) {
            ErrorState(
                message = LOGIN_REQUIRED_MESSAGE,
                modifier = Modifier.padding(innerPadding),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // ---------------------------------------------- PIN aplikasi
                item(key = "pin") {
                    SectionTitle("PIN Aplikasi")
                    TFCard {
                        if (!uiState.isPinSet) {
                            Text(
                                text = "Lindungi aplikasi dengan PIN 4-6 angka.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            SecondaryButton(
                                text = "Buat PIN",
                                onClick = { showCreatePinDialog = true },
                            )
                        } else {
                            Text(
                                text = "PIN aktif — aplikasi terkunci saat dibuka.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            SecondaryButton(
                                text = "Ubah PIN",
                                onClick = { showVerifyPinDialog = true },
                            )
                            SecondaryButton(
                                text = "Hapus PIN",
                                onClick = { showRemovePinDialog = true },
                            )
                        }
                    }
                }

                // ---------------------------------------------- Biometrik
                item(key = "biometric") {
                    SectionTitle("Biometrik")
                    TFCard {
                        SwitchRow(
                            title = "Biometrik",
                            subtitle = "Buka aplikasi dengan sidik jari/wajah",
                            checked = uiState.settings.biometricEnabled,
                            enabled = canUseBiometric && uiState.settings.pinEnabled,
                            onCheckedChange = viewModel::setBiometricEnabled,
                        )
                        if (!canUseBiometric) {
                            Text(
                                text = "Biometrik tidak tersedia di perangkat ini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else if (!uiState.settings.pinEnabled) {
                            Text(
                                text = "Buat PIN terlebih dahulu untuk memakai biometrik.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // ---------------------------------------------- Auto-lock
                item(key = "autolock") {
                    SectionTitle("Auto-Lock")
                    TFCard {
                        Text(
                            text = "Kunci otomatis bila aplikasi dibiarkan terbuka.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AutoLockChip("Nonaktif", 0, uiState.settings.autoLockMinutes, viewModel::setAutoLockMinutes)
                            AutoLockChip("1 menit", 1, uiState.settings.autoLockMinutes, viewModel::setAutoLockMinutes)
                            AutoLockChip("5 menit", 5, uiState.settings.autoLockMinutes, viewModel::setAutoLockMinutes)
                            AutoLockChip("15 menit", 15, uiState.settings.autoLockMinutes, viewModel::setAutoLockMinutes)
                        }
                    }
                }

                // ---------------------------------------------- PIN sensitif
                item(key = "sensitive") {
                    SectionTitle("PIN Tindakan Sensitif")
                    TFCard {
                        SwitchRow(
                            title = "PIN Tindakan Sensitif",
                            subtitle = "Minta PIN sebelum hapus/restore data",
                            checked = uiState.settings.pinForSensitiveActions,
                            enabled = uiState.isPinSet,
                            onCheckedChange = viewModel::setSensitivePinEnabled,
                        )
                    }
                }

                // ------------------------------ Riwayat aktivitas (terakhir)
                item(key = "audit_header") {
                    SectionTitle("Riwayat Aktivitas (Audit Log)")
                }
                if (uiState.auditLog.isEmpty()) {
                    item(key = "audit_empty") {
                        EmptyState(
                            title = "Belum ada aktivitas",
                            subtitle = "Aktivitas keamanan seperti login, PIN, dan backup akan tercatat di sini.",
                        )
                    }
                } else {
                    items(
                        uiState.auditLog,
                        key = { entry -> entry.id.ifBlank { "${entry.event.name}-${entry.createdAt}" } },
                    ) { entry ->
                        AuditLogItem(entry = entry)
                    }
                }
            }
        }
    }

    // --------------------------------------------------------- Dialog PIN
    if (showCreatePinDialog) {
        PinFormDialog(
            title = "Buat PIN",
            confirmLabel = "Buat",
            onDismiss = { showCreatePinDialog = false },
            onConfirm = { pin ->
                showCreatePinDialog = false
                viewModel.createPin(pin)
            },
        )
    }
    if (showVerifyPinDialog) {
        VerifyPinDialog(
            onDismiss = { showVerifyPinDialog = false },
            onVerified = {
                showVerifyPinDialog = false
                showNewPinDialog = true
            },
            onVerify = viewModel::verifyCurrentPin,
        )
    }
    if (showNewPinDialog) {
        PinFormDialog(
            title = "PIN Baru",
            confirmLabel = "Simpan",
            onDismiss = { showNewPinDialog = false },
            onConfirm = { pin ->
                showNewPinDialog = false
                viewModel.changePin(pin)
            },
        )
    }
    if (showRemovePinDialog) {
        ConfirmDialog(
            title = "Hapus PIN?",
            message = "PIN akan dihapus dan biometrik dimatikan. Aplikasi tidak lagi terkunci saat dibuka.",
            confirmLabel = "Hapus",
            dismissLabel = "Batal",
            onConfirm = {
                showRemovePinDialog = false
                viewModel.removePin()
            },
            onDismiss = { showRemovePinDialog = false },
        )
    }
}

/** Baris pengaturan dengan switch + teks bantuan opsional. */
@Composable
private fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/** Chip pilihan durasi auto-lock. */
@Composable
private fun AutoLockChip(
    label: String,
    minutes: Int,
    currentMinutes: Int,
    onSelect: (Int) -> Unit,
) {
    FilterChip(
        selected = currentMinutes == minutes,
        onClick = { onSelect(minutes) },
        label = { Text(label) },
    )
}

/** Satu baris riwayat audit: nama event, pesan, dan tanggal. */
@Composable
private fun AuditLogItem(entry: AuditLogEntry) {
    TFCard {
        Text(
            text = auditEventLabel(entry.event),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
        )
        if (entry.message.isNotBlank()) {
            Text(
                text = entry.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val date = Instant.ofEpochMilli(entry.createdAt)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
        Text(
            text = DateUtils.formatForDisplay(date),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Dialog dua kolom PIN (buat/ubah) dengan validasi 4-6 angka. */
@Composable
private fun PinFormDialog(
    title: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var pinRepeat by remember { mutableStateOf("") }
    val pinValid = PIN_PATTERN.matches(pin)
    val repeatValid = pinRepeat.isNotEmpty() && pinRepeat == pin

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TFTextField(
                    label = "PIN (4-6 angka)",
                    value = pin,
                    onValueChange = { value ->
                        if (value.length <= 6 && value.all(Char::isDigit)) pin = value
                    },
                    keyboardType = KeyboardType.NumberPassword,
                    visualTransformation = PasswordVisualTransformation(),
                    isError = pin.isNotEmpty() && !pinValid,
                    supportingText = if (pin.isNotEmpty() && !pinValid) {
                        "PIN harus 4-6 angka."
                    } else {
                        null
                    },
                )
                TFTextField(
                    label = "Ulangi PIN",
                    value = pinRepeat,
                    onValueChange = { value ->
                        if (value.length <= 6 && value.all(Char::isDigit)) pinRepeat = value
                    },
                    keyboardType = KeyboardType.NumberPassword,
                    visualTransformation = PasswordVisualTransformation(),
                    isError = pinRepeat.isNotEmpty() && !repeatValid,
                    supportingText = if (pinRepeat.isNotEmpty() && !repeatValid) {
                        "PIN tidak sama."
                    } else {
                        null
                    },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (pinValid && repeatValid) onConfirm(pin) },
                enabled = pinValid && repeatValid,
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

/** Dialog verifikasi PIN lama sebelum mengubah PIN. */
@Composable
private fun VerifyPinDialog(
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
    onVerify: (String, (Boolean) -> Unit) -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Masukkan PIN Saat Ini") },
        text = {
            TFTextField(
                label = "PIN saat ini",
                value = pin,
                onValueChange = { value ->
                    if (value.length <= 6 && value.all(Char::isDigit)) {
                        pin = value
                        error = false
                    }
                },
                keyboardType = KeyboardType.NumberPassword,
                visualTransformation = PasswordVisualTransformation(),
                isError = error,
                supportingText = if (error) "PIN salah. Coba lagi." else null,
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onVerify(pin) { ok ->
                        if (ok) onVerified() else {
                            error = true
                            pin = ""
                        }
                    }
                },
                enabled = pin.length >= 4,
            ) { Text("Lanjut") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
