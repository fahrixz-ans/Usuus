package com.fantrative.transactionflow.ui.screens.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.backup.BackupManager
import com.fantrative.transactionflow.data.backup.BackupPreview
import com.fantrative.transactionflow.data.backup.RestoreMode
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.ui.components.ConfirmDialog
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.SectionTitle
import com.fantrative.transactionflow.ui.components.SecondaryButton
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.components.TFTextField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

private const val LOGIN_REQUIRED_MESSAGE = "Silakan login terlebih dahulu."

/** Nama berkas bawaan saat menyimpan backup (SAF CreateDocument). */
private const val BACKUP_FILE_NAME = "transactionflow-backup.tfbackup"

/** Panjang passphrase minimum (sesuai label kolom input). */
private const val MIN_PASSPHRASE_LENGTH = 8

/** Kondisi UI layar Backup & Restore. */
data class BackupUiState(
    val uid: String? = null,
    val creating: Boolean = false,
    val previewLoading: Boolean = false,
    val restoring: Boolean = false,
    val preview: BackupPreview? = null,
    val hasPendingFile: Boolean = false,
    val restoreMode: RestoreMode = RestoreMode.MERGE,
    val showPassphraseDialog: Boolean = false,
    val message: String? = null,
)

/**
 * ViewModel backup & restore: membuat berkas terenkripsi, menyimpan sementara
 * berkas hasil pilihan pengguna, pratinjau (tanpa menulis), lalu menerapkan
 * restore setelah konfirmasi. Passphrase hanya disimpan selama alur berlangsung.
 */
@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backupManager: BackupManager,
    currentUser: CurrentUser,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupUiState(uid = currentUser.uid))
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    /** Berkas sementara hasil pilihan pengguna (siap untuk restore). */
    private var pendingRestoreFile: File? = null

    /** Passphrase sementara untuk pratinjau & restore — dihapus setelah selesai. */
    private var pendingPassphrase: String? = null

    /** Buat backup terenkripsi; berkas dikembalikan ke pemanggil untuk disalin. */
    fun createBackup(passphrase: String, onResult: suspend (AppResult<File>) -> Unit) {
        val uid = _uiState.value.uid
        if (uid == null) {
            // Callback suspend tetap dapat dipanggil dari konteks non-suspend
            // melalui pembungkus coroutine terpisah.
            viewModelScope.launch { onResult(AppResult.Failure(LOGIN_REQUIRED_MESSAGE)) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(creating = true) }
            val result = backupManager.createBackup(uid, passphrase.toCharArray())
            _uiState.update { it.copy(creating = false) }
            onResult(result)
        }
    }

    /** Berkas dipilih lewat SAF: cache ke penyimpanan internal lalu minta passphrase. */
    fun onBackupFileSelected(bytes: ByteArray) {
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { backupManager.cacheForRestore(bytes) }
            pendingRestoreFile = file
            _uiState.update {
                it.copy(preview = null, hasPendingFile = true, showPassphraseDialog = true)
            }
        }
    }

    fun dismissPassphraseDialog() {
        _uiState.update { it.copy(showPassphraseDialog = false) }
    }

    /** Buka ulang dialog passphrase (mis. passphrase salah / dialog tertutup). */
    fun requestPassphraseAgain() {
        if (pendingRestoreFile == null) return
        _uiState.update { it.copy(showPassphraseDialog = true) }
    }

    /** Dekripsi untuk pratinjau — belum menulis apa pun ke cloud. */
    fun previewBackup(passphrase: String) {
        val file = pendingRestoreFile ?: return
        if (passphrase.isBlank()) return
        viewModelScope.launch {
            pendingPassphrase = passphrase
            _uiState.update { it.copy(showPassphraseDialog = false, previewLoading = true) }
            val result = withContext(Dispatchers.IO) {
                val bytes = file.readBytes()
                backupManager.previewBackup(bytes, passphrase.toCharArray())
            }
            result
                .onSuccess { preview ->
                    _uiState.update { it.copy(previewLoading = false, preview = preview) }
                }
                .onFailure { message ->
                    pendingPassphrase = null
                    _uiState.update {
                        it.copy(previewLoading = false, preview = null, message = message)
                    }
                }
        }
    }

    fun setRestoreMode(mode: RestoreMode) {
        _uiState.update { it.copy(restoreMode = mode) }
    }

    /** Terapkan restore sesuai mode terpilih (selalu setelah ConfirmDialog). */
    fun applyRestore() {
        val uid = _uiState.value.uid
        val file = pendingRestoreFile
        val passphrase = pendingPassphrase
        if (uid == null || file == null || passphrase == null) return
        viewModelScope.launch {
            _uiState.update { it.copy(restoring = true) }
            val mode = _uiState.value.restoreMode
            val result = backupManager.applyRestore(uid, file, passphrase.toCharArray(), mode)
            _uiState.update { it.copy(restoring = false) }
            result
                .onSuccess { count ->
                    pendingPassphrase = null
                    _uiState.update { it.copy(message = "Restore selesai: $count item") }
                }
                .onFailure { message ->
                    _uiState.update { it.copy(message = message) }
                }
        }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(message = message) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }
}

/**
 * Layar Backup & Restore:
 * - Buat backup terenkripsi (AES-256-GCM) lalu simpan lewat SAF;
 * - Restore: pilih berkas → passphrase → pratinjau → pilih mode
 *   (gabungkan/ganti) → konfirmasi → terapkan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(navController: NavHostController) {
    val viewModel: BackupViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var passphrase by remember { mutableStateOf("") }
    var passphraseRepeat by remember { mutableStateOf("") }
    var restorePassphraseInput by remember { mutableStateOf("") }
    var showRestoreConfirm by remember { mutableStateOf(false) }

    val message = uiState.message
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeMessage()
        }
    }

    // Launcher "simpan backup": pengguna memilih lokasi, hasil backup disalin ke URI.
    val createFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            viewModel.createBackup(passphrase) { result ->
                result
                    .onSuccess { file ->
                        val written = withContext(Dispatchers.IO) {
                            runCatching {
                                context.contentResolver.openOutputStream(uri)?.use { out ->
                                    out.write(file.readBytes())
                                } != null
                            }.getOrDefault(false)
                        }
                        if (written) {
                            passphrase = ""
                            passphraseRepeat = ""
                            viewModel.showMessage("Backup berhasil dibuat")
                        } else {
                            viewModel.showMessage("Gagal menulis berkas backup.")
                        }
                    }
                    .onFailure { viewModel.showMessage(it) }
            }
        }
    }

    // Launcher "pilih berkas backup": baca bytes lalu minta passphrase untuk pratinjau.
    val openFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                viewModel.showMessage("Berkas backup tidak dapat dibaca.")
            } else {
                viewModel.onBackupFileSelected(bytes)
            }
        }
    }

    val passphraseValid = passphrase.length >= MIN_PASSPHRASE_LENGTH
    val repeatValid = passphraseRepeat.length >= MIN_PASSPHRASE_LENGTH &&
        passphraseRepeat == passphrase
    val createEnabled = passphraseValid && repeatValid

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Backup & Restore") },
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // ------------------------------------------------ Buat Backup
                SectionTitle("Buat Backup")
                TFCard {
                    Text(
                        text = "Seluruh data dienkripsi dengan passphrase sebelum disimpan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TFTextField(
                        label = "Passphrase (min. 8 karakter)",
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        keyboardType = KeyboardType.Password,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = passphrase.isNotEmpty() && !passphraseValid,
                        supportingText = if (passphrase.isNotEmpty() && !passphraseValid) {
                            "Minimal 8 karakter."
                        } else {
                            null
                        },
                    )
                    TFTextField(
                        label = "Ulangi Passphrase",
                        value = passphraseRepeat,
                        onValueChange = { passphraseRepeat = it },
                        keyboardType = KeyboardType.Password,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = passphraseRepeat.isNotEmpty() && !repeatValid,
                        supportingText = if (passphraseRepeat.isNotEmpty() && !repeatValid) {
                            "Passphrase belum sama."
                        } else {
                            null
                        },
                    )
                    if (uiState.creating) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp))
                            Text(
                                text = "Membuat backup…",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    SecondaryButton(
                        text = "Simpan Backup Lokal",
                        enabled = createEnabled && !uiState.creating,
                        onClick = { createFileLauncher.launch(BACKUP_FILE_NAME) },
                    )
                }

                // ------------------------------------------------ Restore
                SectionTitle("Restore")
                TFCard {
                    SecondaryButton(
                        text = "Pilih Berkas Backup",
                        onClick = { openFileLauncher.launch(arrayOf("*/*")) },
                    )
                    if (uiState.previewLoading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp))
                            Text(
                                text = "Membaca & mendekripsi berkas…",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    // Berkas sudah dipilih tapi belum ada pratinjau (passphrase salah
                    // atau dialog tertutup) — izinkan mencoba passphrase lagi.
                    if (uiState.hasPendingFile &&
                        uiState.preview == null &&
                        !uiState.previewLoading &&
                        !uiState.showPassphraseDialog
                    ) {
                        SecondaryButton(
                            text = "Masukkan Ulang Passphrase",
                            onClick = viewModel::requestPassphraseAgain,
                        )
                    }
                    uiState.preview?.let { preview ->
                        BackupPreviewCard(preview = preview)
                        Text(
                            text = "Mode restore",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = uiState.restoreMode == RestoreMode.MERGE,
                                onClick = { viewModel.setRestoreMode(RestoreMode.MERGE) },
                                label = { Text("Gabungkan (aman)") },
                            )
                            FilterChip(
                                selected = uiState.restoreMode == RestoreMode.REPLACE,
                                onClick = { viewModel.setRestoreMode(RestoreMode.REPLACE) },
                                label = { Text("Ganti Semua Data") },
                            )
                        }
                        Text(
                            text = if (uiState.restoreMode == RestoreMode.MERGE) {
                                "Data yang sudah ada dilewati — tidak ada duplikat."
                            } else {
                                "Seluruh data lama dihapus lalu ditulis ulang dari backup."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (uiState.restoring) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Menerapkan restore…",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        PrimaryButton(
                            text = "Terapkan Restore",
                            enabled = !uiState.restoring,
                            onClick = { showRestoreConfirm = true },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // Dialog passphrase (sebelum pratinjau maupun restore).
    if (uiState.showPassphraseDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissPassphraseDialog,
            title = { Text("Passphrase Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Masukkan passphrase yang dipakai saat backup dibuat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TFTextField(
                        label = "Passphrase",
                        value = restorePassphraseInput,
                        onValueChange = { restorePassphraseInput = it },
                        keyboardType = KeyboardType.Password,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val input = restorePassphraseInput
                        restorePassphraseInput = ""
                        viewModel.previewBackup(input)
                    },
                    enabled = restorePassphraseInput.isNotBlank(),
                ) { Text("Pratinjau") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPassphraseDialog) { Text("Batal") }
            },
        )
    }

    // Konfirmasi akhir sebelum menulis data.
    if (showRestoreConfirm) {
        ConfirmDialog(
            title = "Terapkan Restore?",
            message = "Pastikan kamu memahami data yang akan ditulis.",
            confirmLabel = "Terapkan",
            dismissLabel = "Batal",
            onConfirm = {
                showRestoreConfirm = false
                viewModel.applyRestore()
            },
            onDismiss = { showRestoreConfirm = false },
        )
    }
}

/** Kartu pratinjau berkas backup: tanggal, jumlah item, email, dan masalah (merah). */
@Composable
private fun BackupPreviewCard(preview: BackupPreview) {
    val createdDate = Instant.ofEpochMilli(preview.createdAtEpochMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
    val errorColor = MaterialTheme.colorScheme.error
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Dibuat: ${DateUtils.formatForDisplay(createdDate)}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = "Total item: ${preview.itemCount}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "Email: ${preview.email.ifBlank { "—" }}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = "Akun ${preview.accountCount} • Transaksi ${preview.transactionCount} • " +
                "Kategori ${preview.categoryCount} • Anggaran ${preview.budgetCount} • " +
                "Target ${preview.savingsGoalCount} • Utang ${preview.debtCount} • " +
                "Piutang ${preview.receivableCount} • Tagihan ${preview.billCount} • " +
                "Langganan ${preview.subscriptionCount} • Berulang ${preview.recurringCount}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (preview.issues.isNotEmpty()) {
            Text(
                text = "Masalah terdeteksi:",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = errorColor,
            )
            preview.issues.forEach { issue ->
                Text(
                    text = "• $issue",
                    style = MaterialTheme.typography.bodySmall,
                    color = errorColor,
                )
            }
        }
    }
}
