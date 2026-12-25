package com.fantrative.transactionflow.ui.screens.transaction

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.fantrative.transactionflow.core.AmountInput
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.ocr.OcrDraft
import com.fantrative.transactionflow.ui.components.AmountField
import com.fantrative.transactionflow.ui.components.CategoryChip
import com.fantrative.transactionflow.ui.components.ConfirmDialog
import com.fantrative.transactionflow.ui.components.DatePickerField
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.SecondaryButton
import com.fantrative.transactionflow.ui.components.SectionTitle
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.components.TFTextField
import com.fantrative.transactionflow.ui.components.TimePickerField
import com.fantrative.transactionflow.ui.theme.ExpenseRedLight
import com.fantrative.transactionflow.ui.theme.IncomeGreenLight
import com.fantrative.transactionflow.ui.theme.WarningAmber
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Dimensi maksimum gambar struk yang dipindai OCR (menjaga memori). */
private const val OCR_MAX_DIMENSION = 1600

/**
 * Layar catat transaksi baru / ubah transaksi. Mendukung input manual, input
 * suara, pindai struk (OCR), lampiran foto, pembagian pengeluaran, saran
 * kategori pintar, dan deteksi duplikat.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionScreen(
    navController: NavHostController,
    editId: String,
) {
    val viewModel: AddTransactionViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showSplitDialog by remember { mutableStateOf(false) }

    // Error snackbar
    LaunchedEffect(state.error) {
        state.error?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onErrorShown()
        }
    }

    // Tersimpan -> kembali ke layar sebelumnya.
    LaunchedEffect(state.saved) {
        if (state.saved) navController.popBackStack()
    }

    // Lepaskan recognizer suara saat layar ditinggalkan.
    DisposableEffect(Unit) {
        onDispose { viewModel.destroyVoice() }
    }

    // ---- Lampiran: photo picker -> salin ke penyimpanan internal ----
    val pickAttachmentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                try {
                    val fileName = viewModel.attachmentManager.import(uri)
                    viewModel.addAttachment(fileName)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    snackbarHostState.showSnackbar("Gagal mengimpor lampiran.")
                }
            }
        }
    }

    // ---- OCR struk: photo picker -> decode (maks 1600px) -> kenali ----
    val pickOcrLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    decodeScaledBitmap(context, uri, OCR_MAX_DIMENSION)
                }
                if (bitmap == null) {
                    snackbarHostState.showSnackbar("Gambar tidak dapat dibaca.")
                } else {
                    viewModel.recognizeOcr(bitmap)
                }
            }
        }
    }

    // ---- Suara: minta izin mikrofon lalu mulai mendengarkan ----
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startVoiceInput()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Izin mikrofon diperlukan untuk input suara.")
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.editMode) "Ubah Transaksi" else "Catat Transaksi") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (state.loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val parsedAmount = CurrencyUtils.parseAmount(state.amountText)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // imePadding: kolom tetap tergulir & terlihat saat keyboard terbuka.
                .imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ------------------------------------------------ jenis transaksi
            item {
                val tabIndex = if (state.type == TransactionType.INCOME) 1 else 0
                TabRow(selectedTabIndex = tabIndex) {
                    Tab(
                        selected = state.type == TransactionType.EXPENSE,
                        onClick = { viewModel.onTypeChange(TransactionType.EXPENSE) },
                        text = { Text("Pengeluaran") },
                        selectedContentColor = ExpenseRedLight,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Tab(
                        selected = state.type == TransactionType.INCOME,
                        onClick = { viewModel.onTypeChange(TransactionType.INCOME) },
                        text = { Text("Pemasukan") },
                        selectedContentColor = IncomeGreenLight,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // ------------------------------------------------------------ nominal
            // Input manual SELALU bisa dipakai: state field lokal, saring digit,
            // pemisah ribuan langsung tampil, tanpa nilai negatif/desimal.
            item {
                AmountField(
                    value = state.amountText,
                    onValueChange = viewModel::onAmountChange,
                    isError = parsedAmount == null && state.amountText.isNotBlank(),
                    supportingText = when {
                        parsedAmount != null -> CurrencyUtils.formatRupiah(parsedAmount)
                        state.amountText.isNotBlank() -> "Nominal belum valid — harus angka lebih dari 0."
                        else -> "Ketik nominal dengan keyboard angka."
                    },
                )
            }

            // ------------------------------------------ pembagian pengeluaran
            if (state.type == TransactionType.EXPENSE) {
                item {
                    val splitTotal = state.splits.sumOf { it.amount }
                    val totalAmount = parsedAmount ?: 0L
                    val splitMismatch = state.splits.isNotEmpty() && splitTotal != totalAmount
                    SectionTitle("Pembagian Pengeluaran")
                    TFCard {
                        if (state.splits.isEmpty()) {
                            Text(
                                text = "Pecah nominal ini ke beberapa kategori sekaligus (opsional).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            state.splits.forEachIndexed { index, split ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = split.categoryName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = CurrencyUtils.formatRupiah(split.amount),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    IconButton(onClick = { viewModel.removeSplit(index) }) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Hapus bagian",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = "Total bagian: ${CurrencyUtils.formatRupiah(splitTotal)} " +
                                "dari ${CurrencyUtils.formatRupiah(totalAmount)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (splitMismatch) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = if (splitMismatch) {
                                FontWeight.SemiBold
                            } else {
                                FontWeight.Normal
                            },
                        )
                        SecondaryButton(
                            text = "Bagi ke Beberapa Kategori",
                            onClick = { showSplitDialog = true },
                        )
                    }
                }
            }

            // ------------------------------------------------------------ kategori
            item {
                if (state.categories.isEmpty()) {
                    Text(
                        text = "Belum ada kategori aktif untuk jenis transaksi ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.categories, key = { it.id }) { category ->
                            CategoryChip(
                                name = category.name,
                                colorHex = category.colorHex,
                                selected = category.id == state.selectedCategoryId,
                                onClick = { viewModel.onCategorySelect(category) },
                            )
                        }
                    }
                }
            }

            // --------------------------------------------------------------- nama
            item {
                val isIncome = state.type == TransactionType.INCOME
                TFTextField(
                    label = if (isIncome) "Sumber Pemasukan *" else "Tujuan Pengeluaran *",
                    value = state.name,
                    onValueChange = viewModel::onNameChange,
                    supportingText = when {
                        state.name.isBlank() -> if (isIncome) {
                            "Wajib diisi, contoh: Kantor, Klien"
                        } else {
                            "Wajib diisi, contoh: Kantin, Toko Buku"
                        }
                        else -> null
                    },
                    isError = state.name.isBlank() && state.nameTouched,
                )
            }

            // --------------------------------------------------------------- akun
            item {
                AccountDropdownField(
                    label = "Akun",
                    accounts = state.accounts,
                    selectedName = state.selectedAccountName,
                    onSelect = viewModel::onAccountSelect,
                )
            }

            // ----------------------------------------------------- tanggal & jam
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DatePickerField(
                        label = "Tanggal",
                        value = state.date,
                        onValueChange = viewModel::onDateChange,
                        modifier = Modifier.weight(1f),
                    )
                    TimePickerField(
                        label = "Waktu",
                        value = state.time,
                        onValueChange = viewModel::onTimeChange,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // ------------------------------------------------------------- catatan
            item {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    TFTextField(
                        label = "Catatan (opsional)",
                        value = state.note,
                        onValueChange = viewModel::onNoteChange,
                        singleLine = false,
                    )
                    TFTextField(
                        label = "Tag (pisahkan koma)",
                        value = state.tagsText,
                        onValueChange = viewModel::onTagsChange,
                        supportingText = "Contoh: rutin, kantor",
                    )
                }
            }

            // -------------------------------------------------------- saran pintar
            state.smartRuleSuggestion?.let { suggestion ->
                item {
                    Surface(
                        onClick = {
                            state.categories
                                .firstOrNull { it.name == suggestion }
                                ?.let(viewModel::onCategorySelect)
                        },
                        shape = CircleShape,
                        color = WarningAmber.copy(alpha = 0.15f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = WarningAmber,
                            )
                            Text(
                                text = "Saran: $suggestion",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }

            // ------------------------------------------------------------ lampiran
            item {
                SectionTitle("Lampiran")
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item {
                        Surface(
                            onClick = {
                                pickAttachmentLauncher.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly,
                                    ),
                                )
                            },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Column(
                                modifier = Modifier
                                    .size(width = 108.dp, height = 96.dp)
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoCamera,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "Foto/Struk",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    items(state.attachments, key = { it }) { fileName ->
                        AttachmentThumb(
                            uri = viewModel.attachmentManager.resolveUri(fileName),
                            onRemove = { viewModel.removeAttachment(fileName) },
                        )
                    }
                }
            }

            // -------------------------------------------------------- input cepat
            item {
                SectionTitle("Input Cepat")
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = "Input suara",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = "Suara",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = {
                            pickOcrLauncher.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly,
                                ),
                            )
                        }) {
                            Icon(
                                imageVector = Icons.Filled.DocumentScanner,
                                contentDescription = "OCR struk",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = "OCR",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // --------------------------------- hint suara saat mendengarkan
            if (state.voiceHint != null && state.voiceDraft == null) {
                item {
                    Text(
                        text = if (state.voiceHint.isNullOrBlank()) {
                            "Mendengarkan…"
                        } else {
                            "Mendengarkan: ${state.voiceHint}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // -------------------------------------- kartu konfirmasi draf suara
            state.voiceDraft?.let { draft ->
                item {
                    TFCard {
                        val typeLabel = when (draft.type ?: state.type) {
                            TransactionType.INCOME -> "Pemasukan"
                            else -> "Pengeluaran"
                        }
                        val amountLabel = draft.amount
                            ?.let { CurrencyUtils.formatRupiah(it) }
                            ?: "-"
                        Text(
                            text = "Apakah maksudmu: $typeLabel " +
                                "${draft.name.ifBlank { "-" }} $amountLabel?",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SecondaryButton(
                                text = "Batal",
                                onClick = viewModel::dismissVoice,
                                modifier = Modifier.weight(1f),
                            )
                            PrimaryButton(
                                text = "Gunakan",
                                onClick = { viewModel.applyVoiceDraft(draft, applyDate = true) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // ------------------------------------------------------ reimbursement
            if (state.type == TransactionType.EXPENSE) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Tandai sebagai reimbursement (menunggu penggantian)",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = state.reimbursement,
                            onCheckedChange = viewModel::onReimbursementChange,
                        )
                    }
                }
            }

            // -------------------------------------------------------------- simpan
            item {
                val canSave = !state.saving &&
                    parsedAmount != null &&
                    parsedAmount > 0 &&
                    state.selectedAccountId.isNotBlank() &&
                    state.selectedCategoryId.isNotBlank()
                PrimaryButton(
                    text = if (state.saving) "Menyimpan…" else "Simpan",
                    onClick = { viewModel.save() },
                    enabled = canSave,
                )
            }
        }
    }

    // -------------------------------------------- dialog pembagian pengeluaran
    if (showSplitDialog) {
        val available = state.categories.filter {
            it.id !in state.splits.map { split -> split.categoryId }
        }
        SplitDialog(
            availableCategories = available,
            onDismiss = { showSplitDialog = false },
            onAdd = { category, amount ->
                viewModel.addSplit(category, amount)
                showSplitDialog = false
            },
        )
    }

    // ---------------------------------------------- dialog peringatan duplikat
    state.duplicateWarning?.let { duplicate ->
        ConfirmDialog(
            title = "Kemungkinan Transaksi Duplikat",
            message = "Mirip dengan: ${duplicate.name.ifBlank { duplicate.categoryName }} " +
                "${CurrencyUtils.formatRupiah(duplicate.amount)} pada " +
                "${DateUtils.formatForDisplay(duplicate.date)}. Tetap simpan?",
            confirmLabel = "Tetap Simpan",
            dismissLabel = "Batal",
            onConfirm = {
                viewModel.save(force = true)
                viewModel.dismissDuplicate()
            },
            onDismiss = viewModel::dismissDuplicate,
        )
    }

    // ------------------------------------------------ dialog konfirmasi OCR
    state.ocrDraft?.let { draft ->
        OcrDraftDialog(
            draft = draft,
            onApply = { amount -> viewModel.applyOcrDraft(amount) },
            onDismiss = viewModel::dismissOcr,
        )
    }
}

/** Thumbnail lampiran 64dp dengan tombol hapus (x). */
@Composable
private fun AttachmentThumb(
    uri: Uri?,
    onRemove: () -> Unit,
) {
    Box(modifier = Modifier.size(64.dp)) {
        if (uri != null) {
            AsyncImage(
                model = uri,
                contentDescription = "Lampiran transaksi",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(MaterialTheme.shapes.medium),
            )
        } else {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(64.dp),
            ) {}
        }
        Surface(
            onClick = onRemove,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(20.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Hapus lampiran",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(3.dp),
            )
        }
    }
}

/** Dialog tambah bagian pembagian: dropdown kategori + nominal + tombol Tambah. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SplitDialog(
    availableCategories: List<Category>,
    onDismiss: () -> Unit,
    onAdd: (Category, Long) -> Unit,
) {
    var selectedCategoryId by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }

    val parsed = CurrencyUtils.parseAmount(amountText)
    val selectedCategory = availableCategories.firstOrNull { it.id == selectedCategoryId }
    val valid = selectedCategory != null && parsed != null && parsed > 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bagi ke Beberapa Kategori") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Jumlah seluruh bagian harus sama dengan nominal transaksi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (availableCategories.isEmpty()) {
                    Text(
                        text = "Tidak ada kategori lain yang tersedia.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    // Dropdown kategori
                    var expanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = it },
                    ) {
                        OutlinedTextField(
                            value = selectedCategory?.name ?: "Pilih kategori",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Kategori") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                            },
                            isError = selectedCategory == null && amountText.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            shape = MaterialTheme.shapes.medium,
                        )
                        ExposedDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                        ) {
                            availableCategories.forEach { category ->
                                DropdownMenuItem(
                                    text = { Text(category.name) },
                                    onClick = {
                                        selectedCategoryId = category.id
                                        expanded = false
                                    },
                                )
                            }
                        }
                    }
                }
                TFTextField(
                    label = "Nominal Bagian (Rp)",
                    value = amountText,
                    onValueChange = { amountText = AmountInput.filter(it) },
                    keyboardType = KeyboardType.Number,
                    isError = parsed == null && amountText.isNotBlank(),
                    supportingText = when {
                        parsed != null -> CurrencyUtils.formatRupiah(parsed)
                        amountText.isNotBlank() -> "Nominal belum valid."
                        else -> null
                    },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (valid && selectedCategory != null && parsed != null) {
                        onAdd(selectedCategory, parsed)
                    }
                },
                enabled = valid,
            ) { Text("Tambah") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

/** Dialog konfirmasi hasil OCR: merchant, kandidat nominal, tanggal, + ketik manual. */
@Composable
private fun OcrDraftDialog(
    draft: OcrDraft,
    onApply: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    // Nominal terpilih (lokal): default total, bisa diganti dari kandidat ATAU DIKETIK MANUAL.
    var selectedOcrAmount by remember(draft) {
        mutableStateOf(draft.total ?: draft.candidateAmounts.firstOrNull() ?: 0L)
    }
    // Field ketik manual (digit murni) — selalu tersedia sebagai fallback bila
    // kandidat OCR salah atau tidak ada.
    var manualAmountText by remember(draft) { mutableStateOf("") }
    val manualAmount = AmountInput.parse(manualAmountText)
    val effectiveAmount = manualAmount ?: selectedOcrAmount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Data Struk Terdeteksi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Merchant: ${draft.merchant.ifBlank { "-" }}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Tanggal: ${draft.date?.let { DateUtils.formatForDisplay(it) } ?: "-"}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (draft.candidateAmounts.isEmpty()) {
                    Text(
                        text = "Tidak ada nominal yang terdeteksi. " +
                            "Merchant & tanggal tetap dapat dipakai.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Pilih nominal:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(draft.candidateAmounts) { amount ->
                            FilterChip(
                                selected = amount == selectedOcrAmount && manualAmount == null,
                                onClick = {
                                    selectedOcrAmount = amount
                                    manualAmountText = ""
                                },
                                label = { Text(CurrencyUtils.formatRupiah(amount)) },
                            )
                        }
                    }
                }
                // ---- Fallback ketik manual: WAJIB ada agar pengguna selalu bisa
                // menentukan nominal sendiri walau OCR gagal mendeteksi.
                TFTextField(
                    label = "Ketik nominal manual (Rp)",
                    value = manualAmountText,
                    onValueChange = { manualAmountText = AmountInput.filter(it) },
                    keyboardType = KeyboardType.Number,
                    isError = manualAmountText.isNotBlank() && manualAmount == null,
                    supportingText = when {
                        manualAmount != null -> "Dipakai: ${CurrencyUtils.formatRupiah(manualAmount)}"
                        manualAmountText.isNotBlank() -> "Nominal belum valid."
                        else -> "Kosongkan bila memakai nominal pilihan di atas."
                    },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onApply(effectiveAmount) },
                enabled = effectiveAmount > 0L,
            ) { Text("Gunakan Data Ini") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

/**
 * Decode bitmap dari Uri dengan penskalaan (inSampleSize) agar sisi terpanjang
 * tidak melebihi [maxDim] px.
 */
private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        } ?: return null
        var sampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, options)
        }
    } catch (e: Exception) {
        null
    }
}
