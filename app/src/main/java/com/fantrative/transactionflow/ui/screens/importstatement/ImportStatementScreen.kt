@file:OptIn(ExperimentalMaterial3Api::class)

package com.fantrative.transactionflow.ui.screens.importstatement

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.statement.ColumnMapping
import com.fantrative.transactionflow.domain.statement.ImportedStatementRow
import com.fantrative.transactionflow.domain.statement.RowParseStatus
import com.fantrative.transactionflow.domain.statement.StatementDirection
import com.fantrative.transactionflow.ui.components.AmountField
import com.fantrative.transactionflow.ui.components.DatePickerField
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.SecondaryButton
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.components.TFTextField
import com.fantrative.transactionflow.ui.components.SectionTitle
import com.fantrative.transactionflow.ui.theme.ExpenseRedLight
import com.fantrative.transactionflow.ui.theme.IncomeGreenLight
import com.fantrative.transactionflow.ui.theme.WarningAmber
import java.time.LocalDate

/**
 * Layar impor e-statement universal (addendum persyaratan B–H).
 *
 * Prinsip utama:
 * - Berhasil ekstraksi ≠ langsung masuk database: TABEL PRATINJAU dulu,
 *   pengguna memeriksa/mengubah/mencentang, baru "Impor Sekarang".
 * - Tersimpan dulu ke Room (offline-first), sinkronisasi Firestore otomatis
 *   saat online lewat antrean yang sudah ada.
 * - Semua pemrosesan LOKAL; tidak ada kredensial bank yang diminta.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportStatementScreen(
    navController: NavHostController,
    viewModel: ImportStatementViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var editRowIndex by remember { mutableStateOf(-1) }

    LaunchedEffect(state.error) {
        state.error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.onErrorShown()
        }
    }
    LaunchedEffect(state.info) {
        state.info?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.onInfoShown()
        }
    }

    // ---- Pemilih berkas dokumen (CSV / XLSX / PDF) ----
    val documentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val (name, size, mime) = queryFileInfo(uri, context)
            viewModel.onFilePicked(uri, name, mime, size)
        }
    }

    // ---- Pemilih foto dokumen untuk OCR ----
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            val (name, size, _) = queryFileInfo(uri, context)
            viewModel.onPhotoPicked(uri, name, size)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Impor E-Statement") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (state.stage) {
                ImportStage.IDLE -> IdleContent(
                    onPickDocument = {
                        documentPicker.launch(
                            arrayOf(
                                "text/csv",
                                "text/comma-separated-values",
                                "text/plain",
                                "application/csv",
                                "application/pdf",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "application/vnd.ms-excel",
                                "application/octet-stream",
                            ),
                        )
                    },
                    onPickPhoto = {
                        photoPicker.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly,
                            ),
                        )
                    },
                )

                ImportStage.ANALYZING -> CenterProgress("Memeriksa berkas & mengekstrak transaksi…")

                ImportStage.NEEDS_MAPPING -> ManualMappingContent(
                    headerRow = state.manualHeaderRow,
                    sampleRows = state.manualSampleRows,
                    onApply = viewModel::onManualMappingApplied,
                    onCancel = viewModel::reset,
                )

                ImportStage.PREVIEW -> PreviewContent(
                    state = state,
                    onToggle = viewModel::toggleRow,
                    onEdit = { editRowIndex = it },
                    onSelectAccount = viewModel::onSelectAccount,
                    onSelectCategory = viewModel::onSelectDefaultCategory,
                    onImport = viewModel::confirmImport,
                )

                ImportStage.IMPORTING -> CenterProgress(
                    "Menyimpan ${state.importedCount}/${state.importTotal} transaksi…",
                )

                ImportStage.DONE -> DoneContent(
                    count = state.importedCount,
                    onBack = { navController.popBackStack() },
                    onAgain = viewModel::reset,
                )
            }
        }
    }

    // ---- Dialog edit satu baris pratinjau ----
    if (editRowIndex >= 0 && editRowIndex < state.rows.size) {
        ImportRowEditDialog(
            row = state.rows[editRowIndex],
            categories = state.categories,
            onDismiss = { editRowIndex = -1 },
            onSave = { updated ->
                viewModel.updateRow(editRowIndex, updated)
                editRowIndex = -1
            },
        )
    }
}

// ------------------------------------------------------------------ helper

private fun queryFileInfo(
    uri: Uri,
    context: android.content.Context,
): Triple<String, Long, String?> {
    var name = "berkas"
    var size = 0L
    var mime: String? = null
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (cursor.moveToFirst()) {
            if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
        }
    }
    mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
    return Triple(name, size, mime)
}

// ------------------------------------------------------------------- idle

@Composable
private fun IdleContent(
    onPickDocument: () -> Unit,
    onPickPhoto: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            SectionTitle("Impor Riwayat Transaksi")
            Text(
                text = "Pilih berkas e-statement dari bank atau e-wallet: " +
                    "CSV, Excel (XLSX), atau PDF. Foto dokumen dibaca lewat OCR.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            TFCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Diproses sepenuhnya di perangkat Anda. Tidak ada data " +
                            "yang diunggah, dan aplikasi TIDAK PERNAH meminta username, " +
                            "password, PIN, atau OTP bank.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            PrimaryButton(
                text = "Pilih Berkas (CSV / XLSX / PDF)",
                onClick = onPickDocument,
            )
        }
        item {
            SecondaryButton(
                text = "Foto Dokumen (OCR)",
                onClick = onPickPhoto,
            )
        }
        item {
            TFCard {
                Text(
                    text = "Catatan jujur: tidak semua format PDF bisa dibaca otomatis. " +
                        "Dokumen terenkripsi/rusak akan ditolak dengan pesan jelas; " +
                        "format kolom tak dikenal akan ditanyakan pemetaannya.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CenterProgress(message: String) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// -------------------------------------------------------- pemetaan manual

/** Label peran untuk pemetaan kolom manual (urutan = kode peran). */
private val MAPPING_ROLE_LABELS = listOf(
    "— abaikan —", "Tanggal", "Waktu", "Keterangan", "Nominal",
    "Debit (keluar)", "Kredit (masuk)", "Jenis Mutasi", "No. Referensi",
    "ID Transaksi", "Mata Uang",
)

private fun buildMappingFromAssignments(assign: List<Int>): ColumnMapping {
    fun col(role: Int): Int = assign.indexOfFirst { it == role }.takeIf { it >= 0 } ?: -1
    return ColumnMapping(
        date = col(1), time = col(2), description = col(3), amount = col(4),
        debit = col(5), credit = col(6), type = col(7), reference = col(8),
        externalId = col(9), currency = col(10),
    )
}

@Composable
private fun ManualMappingContent(
    headerRow: List<String>,
    sampleRows: List<List<String>>,
    onApply: (ColumnMapping) -> Unit,
    onCancel: () -> Unit,
) {
    val columns = headerRow.ifEmpty { List(10) { "Kolom ${it + 1}" } }
    // Pemetaan peran tiap kolom (indeks kolom → kode peran). LOKAL & reactive.
    val assignments = remember(columns) { mutableStateOf(List(columns.size) { 0 }) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTitle("Petakan Kolom Dokumen")
        Text(
            text = "Format kolom belum dikenali otomatis. Tentukan kolom mana yang berisi apa.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (sampleRows.isNotEmpty()) {
            Text(
                "Contoh isi baris: " + sampleRows.first().joinToString(" | "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(columns) { idx, header ->
                MappingRow(
                    headerLabel = header.ifBlank { "Kolom ${idx + 1}" },
                    sampleValue = sampleRows.firstOrNull()?.getOrNull(idx).orEmpty(),
                    labels = MAPPING_ROLE_LABELS,
                    selectedRole = assignments.value[idx],
                    onRoleChange = { role ->
                        assignments.value = assignments.value.toMutableList().also { it[idx] = role }
                    },
                )
            }
        }
        Text(
            text = "Minimal: kolom Tanggal + (Nominal ATAU pasangan Debit & Kredit).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val mapping = buildMappingFromAssignments(assignments.value)
        PrimaryButton(
            text = "Gunakan Pemetaan Ini",
            onClick = { onApply(mapping) },
            enabled = mapping.isMinimal(),
        )
        SecondaryButton(text = "Batal", onClick = onCancel)
    }
}

@Composable
private fun MappingRow(
    headerLabel: String,
    sampleValue: String,
    labels: List<String>,
    selectedRole: Int,
    onRoleChange: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(headerLabel, style = MaterialTheme.typography.bodyMedium)
            if (sampleValue.isNotBlank()) {
                Text(
                    sampleValue,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.fillMaxWidth(0.5f),
        ) {
            OutlinedTextField(
                value = labels[selectedRole],
                onValueChange = {},
                readOnly = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                modifier = Modifier.menuAnchor(),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                labels.forEachIndexed { idx, label ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            onRoleChange(idx)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- preview

@Composable
private fun PreviewContent(
    state: ImportUiState,
    onToggle: (Int) -> Unit,
    onEdit: (Int) -> Unit,
    onSelectAccount: (Account) -> Unit,
    onSelectCategory: (Category) -> Unit,
    onImport: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // ---- info berkas ----
        item {
            val analysis = state.analysis
            if (analysis != null) {
                TFCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(
                                analysis.fileName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                            Text(
                                text = buildString {
                                    append(when (analysis.fileType) {
                                        com.fantrative.transactionflow.domain.statement.StatementFileType.CSV -> "CSV"
                                        com.fantrative.transactionflow.domain.statement.StatementFileType.XLSX -> "XLSX"
                                        com.fantrative.transactionflow.domain.statement.StatementFileType.PDF_DIGITAL -> "PDF digital"
                                        com.fantrative.transactionflow.domain.statement.StatementFileType.PDF_SCAN -> "PDF pindaian"
                                        com.fantrative.transactionflow.domain.statement.StatementFileType.IMAGE -> "Foto (OCR)"
                                    })
                                    append(" · ${"%.1f".format(analysis.fileSizeBytes / 1024.0 / 1024.0)} MB")
                                    if (analysis.providerHint.isNotBlank()) {
                                        append(" · mungkin: ${analysis.providerHint}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // ---- statistik ----
        item {
            TFCard {
                SectionTitle("Hasil Deteksi")
                Text(
                    text = "Ditemukan: ${state.stats.totalFound}  ·  Baru: ${state.stats.newCount}  ·  " +
                        "Duplikat: ${state.stats.duplicateCount}  ·  Perlu dicek: ${state.stats.needsReviewCount}  ·  " +
                        "Gagal: ${state.stats.failedCount}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "Duplikat & baris perlu dicek otomatis TIDAK dicentang — " +
                        "periksa lalu centang bila memang ingin diimpor.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // ---- akun & kategori ----
        item {
            SectionTitle("Tujuan Impor")
            AccountDropdown(state = state, onSelectAccount = onSelectAccount)
            if (state.accounts.isEmpty()) {
                Text(
                    "Belum ada akun — buat akun dulu di Manajemen Akun.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            CategoryDropdown(state = state, onSelectCategory = onSelectCategory)
        }

        // ---- daftar baris ----
        item { SectionTitle("Pratinjau Transaksi (ketuk untuk mengubah)") }

        if (state.rows.isEmpty()) {
            item {
                Text(
                    "Tidak ada baris transaksi yang terdeteksi.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        itemsIndexed(state.rows, key = { _, row -> row.sourceRowIndex }) { idx, row ->
            PreviewRowItem(
                row = row,
                onToggle = { onToggle(idx) },
                onClick = { onEdit(idx) },
            )
        }

        item {
            PrimaryButton(
                text = "Impor Sekarang (${state.rows.count { it.include }})",
                onClick = onImport,
                enabled = state.canImport,
            )
            if (!state.canImport) {
                Text(
                    "Pilih akun & kategori, dan centang minimal satu baris.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SecondaryButton(
                text = "Batal",
                onClick = { },
            )
        }
    }
}

@Composable
private fun PreviewRowItem(
    row: ImportedStatementRow,
    onToggle: () -> Unit,
    onClick: () -> Unit,
) {
    TFCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(checked = row.include, onCheckedChange = { onToggle() })
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.description.ifBlank { "(tanpa keterangan)" },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                )
                Text(
                    text = buildString {
                        append(row.date?.let { DateUtils.formatForDisplay(it) } ?: "tanggal ?")
                        if (row.time != null) append(" ${row.time}")
                        if (row.referenceNumber.isNotBlank()) append(" · ref ${row.referenceNumber}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (row.statusReason.isNotBlank()) {
                    Text(
                        text = row.statusReason,
                        style = MaterialTheme.typography.bodySmall,
                        color = WarningAmber,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = row.amount?.let { CurrencyUtils.formatRupiah(it) } ?: "Rp?",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val dirLabel = when (row.direction) {
                    StatementDirection.IN -> "Masuk"
                    StatementDirection.OUT -> "Keluar"
                    StatementDirection.UNKNOWN -> "?"
                }
                val dirColor = when (row.direction) {
                    StatementDirection.IN -> IncomeGreenLight
                    StatementDirection.OUT -> ExpenseRedLight
                    StatementDirection.UNKNOWN -> WarningAmber
                }
                Text(text = dirLabel, style = MaterialTheme.typography.labelMedium, color = dirColor)
                if (row.duplicateOfId != null) {
                    Text(
                        text = "duplikat",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountDropdown(
    state: ImportUiState,
    onSelectAccount: (Account) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = state.selectedAccountName.ifBlank { "Pilih akun" },
            onValueChange = {},
            readOnly = true,
            label = { Text("Akun tujuan") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            state.accounts.forEach { account ->
                DropdownMenuItem(
                    text = { Text(account.name) },
                    onClick = {
                        onSelectAccount(account)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun CategoryDropdown(
    state: ImportUiState,
    onSelectCategory: (Category) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = state.defaultCategoryName.ifBlank { "Pilih kategori" },
            onValueChange = {},
            readOnly = true,
            label = { Text("Kategori bawaan hasil impor") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            state.categories.forEach { category ->
                DropdownMenuItem(
                    text = { Text("${category.name} (${category.type.name.lowercase()})") },
                    onClick = {
                        onSelectCategory(category)
                        expanded = false
                    },
                )
            }
        }
    }
}

// ------------------------------------------------------- dialog edit baris

@Composable
private fun ImportRowEditDialog(
    row: ImportedStatementRow,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (ImportedStatementRow) -> Unit,
) {
    var amountText by remember { mutableStateOf(row.amount?.toString().orEmpty()) }
    var direction by remember { mutableStateOf(row.direction) }
    var date by remember { mutableStateOf(row.date ?: LocalDate.now()) }
    var description by remember { mutableStateOf(row.description) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Perbaiki Baris") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = direction == StatementDirection.IN,
                        onClick = { direction = StatementDirection.IN },
                        label = { Text("Pemasukan") },
                    )
                    FilterChip(
                        selected = direction == StatementDirection.OUT,
                        onClick = { direction = StatementDirection.OUT },
                        label = { Text("Pengeluaran") },
                    )
                }
                AmountField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = "Nominal (Rp)",
                    isError = amountText.toLongOrNull() == null,
                )
                DatePickerField(
                    label = "Tanggal transaksi",
                    value = date,
                    onValueChange = { date = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                TFTextField(
                    label = "Keterangan",
                    value = description,
                    onValueChange = { description = it },
                    singleLine = false,
                )
                if (row.duplicateOfId != null) {
                    Text(
                        text = "Baris ini terdeteksi duplikat dari transaksi yang sudah ada. " +
                            "Centang hanya bila Anda yakin ingin menambahkannya.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val amount = amountText.toLongOrNull()
                    if (amount != null && amount > 0) {
                        onSave(
                            row.copy(
                                amount = amount,
                                direction = direction,
                                date = date,
                                description = description.trim(),
                                include = true,
                            ),
                        )
                    }
                },
                enabled = (amountText.toLongOrNull() ?: 0L) > 0L &&
                    direction != StatementDirection.UNKNOWN,
            ) { Text("Simpan Baris") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

// ------------------------------------------------------------------- done

@Composable
private fun DoneContent(
    count: Int,
    onBack: () -> Unit,
    onAgain: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = IncomeGreenLight,
            modifier = Modifier.size(72.dp),
        )
        Text(
            text = "$count transaksi tersimpan",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(vertical = 12.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = " Tersimpan lokal & masuk antrean sinkronisasi otomatis",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        PrimaryButton(
            text = "Selesai",
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp),
        )
        SecondaryButton(
            text = "Impor Berkas Lain",
            onClick = onAgain,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
