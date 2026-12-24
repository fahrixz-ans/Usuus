package com.fantrative.transactionflow.ui.screens.debts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.CategoryType
import com.fantrative.transactionflow.domain.model.Receivable
import com.fantrative.transactionflow.domain.model.ReceivablePayment
import com.fantrative.transactionflow.domain.model.ReceivableStatus
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.CategoryRepository
import com.fantrative.transactionflow.domain.repository.ReceivableRepository
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.AmountText
import com.fantrative.transactionflow.ui.components.ConfirmDialog
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.SectionTitle
import com.fantrative.transactionflow.ui.components.SecondaryButton
import com.fantrative.transactionflow.ui.components.StatusChip
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.components.TFTextField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Status UI layar detail piutang. */
data class ReceivableDetailUiState(
    val loginRequired: Boolean = false,
    val loading: Boolean = true,
    val receivable: Receivable? = null,
    val payments: List<ReceivablePayment> = emptyList(),
    val deleting: Boolean = false,
    val deleted: Boolean = false,
    /** Pesan hasil operasi (sukses) — ditampilkan lewat snackbar. */
    val message: String? = null,
    /** Pesan galat — ditampilkan lewat snackbar. */
    val error: String? = null,
)

/**
 * ViewModel detail piutang: mengamati satu piutang dan riwayat penerimaannya
 * secara live, menyediakan akun & kategori pemasukan untuk opsi pencatatan
 * transaksi nyata, serta aksi terima pembayaran sebagian dan hapus.
 */
@HiltViewModel
class ReceivableDetailViewModel @Inject constructor(
    private val receivableRepository: ReceivableRepository,
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    private val currentUser: CurrentUser,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val receivableId: String =
        savedStateHandle.get<String>(Routes.ARG_RECEIVABLE_ID).orEmpty()

    private val uid: String? = currentUser.uid

    private val _state = MutableStateFlow(ReceivableDetailUiState())
    val state: StateFlow<ReceivableDetailUiState> = _state.asStateFlow()

    /** Akun aktif (untuk transaksi pemasukan nyata saat piutang diterima). */
    val accounts: StateFlow<List<Account>> =
        if (uid == null) MutableStateFlow(emptyList())
        else accountRepository.observeAccounts(uid)
            .map { list -> list.filter { it.isActive } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Kategori pemasukan aktif (default "Pemasukan Lain"). */
    val incomeCategories: StateFlow<List<Category>> =
        if (uid == null) MutableStateFlow(emptyList())
        else categoryRepository.observeCategories(uid)
            .map { list -> list.filter { it.isActive && it.type == CategoryType.INCOME } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        if (uid == null) {
            _state.update { it.copy(loading = false, loginRequired = true) }
        } else {
            observeReceivable(uid)
        }
    }

    /** Amati piutang + riwayat penerimaannya (live). */
    private fun observeReceivable(uid: String) {
        viewModelScope.launch {
            combine(
                receivableRepository.observeReceivables(uid)
                    .map { list -> list.firstOrNull { it.id == receivableId } },
                receivableRepository.observePayments(uid, receivableId),
            ) { receivable, payments -> receivable to payments }
                .collect { (receivable, payments) ->
                    _state.update {
                        it.copy(
                            loading = false,
                            receivable = receivable,
                            payments = payments.sortedWith(
                                compareByDescending<ReceivablePayment> { p -> p.date }
                                    .thenByDescending { p -> p.createdAt },
                            ),
                        )
                    }
                }
        }
    }

    /**
     * Catat penerimaan (mendukung pembayaran sebagian; maksimal sisa piutang).
     * Bila [alsoRecordIncome] aktif, transaksi pemasukan nyata dibuat sekaligus.
     */
    fun addPayment(
        amount: Long,
        note: String,
        alsoRecordIncome: Boolean,
        incomeAccountId: String?,
        incomeCategoryId: String?,
    ) {
        val currentUid = currentUser.uid ?: run {
            _state.update { it.copy(loginRequired = true) }
            return
        }
        val receivable = _state.value.receivable ?: return
        if (amount <= 0L) {
            _state.update { it.copy(error = "Masukkan nominal yang valid (lebih dari Rp0).") }
            return
        }
        if (amount > receivable.amountRemaining) {
            _state.update {
                it.copy(
                    error = "Nominal melebihi sisa piutang " +
                        "(${CurrencyUtils.formatRupiah(receivable.amountRemaining)}).",
                )
            }
            return
        }
        if (alsoRecordIncome && (incomeAccountId.isNullOrBlank() || incomeCategoryId.isNullOrBlank())) {
            _state.update {
                it.copy(error = "Pilih akun dan kategori untuk transaksi pemasukan.")
            }
            return
        }

        viewModelScope.launch {
            receivableRepository.addPayment(
                uid = currentUid,
                receivableId = receivableId,
                amount = amount,
                note = note.trim(),
                alsoRecordIncome = alsoRecordIncome,
                incomeAccountId = incomeAccountId.takeIf { alsoRecordIncome },
                incomeCategoryId = incomeCategoryId.takeIf { alsoRecordIncome },
            )
                .onSuccess {
                    val remaining = receivable.amountRemaining - amount
                    _state.update {
                        it.copy(
                            message = if (remaining <= 0L) {
                                "Penerimaan tercatat. Piutang telah lunas!"
                            } else {
                                "Penerimaan piutang berhasil dicatat."
                            },
                        )
                    }
                }
                .onFailure { message ->
                    _state.update { it.copy(error = message) }
                }
        }
    }

    /** Hapus piutang (dengan konfirmasi dari layar). */
    fun delete() {
        val currentUid = currentUser.uid ?: run {
            _state.update { it.copy(loginRequired = true) }
            return
        }
        if (_state.value.deleting || _state.value.receivable == null) return
        _state.update { it.copy(deleting = true, error = null) }
        viewModelScope.launch {
            receivableRepository.deleteReceivable(currentUid, receivableId)
                .onSuccess { _state.update { it.copy(deleting = false, deleted = true) } }
                .onFailure { message ->
                    _state.update { it.copy(deleting = false, error = message) }
                }
        }
    }

    /** Tandai pesan galat sudah tampil (setelah snackbar ditutup). */
    fun onErrorShown() {
        _state.update { it.copy(error = null) }
    }

    /** Tandai pesan sukses sudah tampil (setelah snackbar ditutup). */
    fun onMessageShown() {
        _state.update { it.copy(message = null) }
    }
}

/**
 * Layar detail piutang: ringkasan sisa, jatuh tempo, pencatatan penerimaan
 * (sebagian, opsional diikuti transaksi pemasukan nyata), riwayat penerimaan,
 * dan hapus piutang.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceivableDetailScreen(navController: NavHostController, receivableId: String) {
    val viewModel: ReceivableDetailViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val incomeCategories by viewModel.incomeCategories.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.error) {
        state.error?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onErrorShown()
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onMessageShown()
        }
    }
    LaunchedEffect(state.deleted) {
        if (state.deleted) navController.popBackStack()
    }

    val receivable = state.receivable

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Detail Piutang") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            navController.navigate(Routes.receivableEdit(receivableId)) {
                                launchSingleTop = true
                            }
                        },
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "Ubah Piutang")
                    }
                },
                // Inset status bar sudah dikonsumsi scaffold utama.
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        when {
            state.loginRequired -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(message = "Silakan login terlebih dahulu.")
            }

            state.loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            receivable == null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(message = state.error ?: "Piutang tidak ditemukan.")
            }

            else -> ReceivableDetailContent(
                receivable = receivable,
                payments = state.payments,
                onAddPayment = { showPaymentDialog = true },
                onDelete = { showDeleteDialog = true },
                deleteEnabled = !state.deleting,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )
        }
    }

    if (showPaymentDialog && receivable != null) {
        ReceivablePaymentDialog(
            receivable = receivable,
            accounts = accounts,
            categories = incomeCategories,
            onDismiss = { showPaymentDialog = false },
            onConfirm = { amount, note, alsoRecordIncome, accountId, categoryId ->
                showPaymentDialog = false
                viewModel.addPayment(amount, note, alsoRecordIncome, accountId, categoryId)
            },
        )
    }

    if (showDeleteDialog && receivable != null) {
        ConfirmDialog(
            title = "Hapus Piutang",
            message = "Piutang dari \"${receivable.personName}\" akan dihapus beserta " +
                "riwayat penerimaannya. Tindakan ini tidak dapat dibatalkan.",
            confirmLabel = "Hapus",
            dismissLabel = "Batal",
            onConfirm = {
                showDeleteDialog = false
                viewModel.delete()
            },
            onDismiss = { showDeleteDialog = false },
        )
    }
}

/** Isi layar detail: kartu ringkasan, tombol aksi, riwayat penerimaan. */
@Composable
private fun ReceivableDetailContent(
    receivable: Receivable,
    payments: List<ReceivablePayment>,
    onAddPayment: () -> Unit,
    onDelete: () -> Unit,
    deleteEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TFCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = receivable.personName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                AmountText(
                    amount = receivable.amountRemaining,
                    isIncome = true,
                    style = MaterialTheme.typography.headlineMedium,
                )
                StatusChip(
                    label = if (receivable.status == ReceivableStatus.PAID) "Lunas" else "Aktif",
                    positive = receivable.status == ReceivableStatus.PAID,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            DetailRow(
                label = "Nominal Awal",
                value = CurrencyUtils.formatRupiah(receivable.amountOriginal),
            )
            DetailRow(
                label = "Jatuh Tempo",
                value = receivable.dueDate?.let { DateUtils.formatForDisplay(it) }
                    ?: "Tanpa jatuh tempo",
            )
            if (receivable.note.isNotBlank()) {
                DetailRow(label = "Catatan", value = receivable.note)
            }
        }

        PrimaryButton(
            text = "Catat Penerimaan",
            onClick = onAddPayment,
            enabled = receivable.status == ReceivableStatus.ACTIVE &&
                receivable.amountRemaining > 0L,
        )
        SecondaryButton(
            text = "Hapus Piutang",
            onClick = onDelete,
            enabled = deleteEnabled,
        )

        SectionTitle(title = "Riwayat Pembayaran")
        if (payments.isEmpty()) {
            EmptyState(
                title = "Belum Ada Penerimaan",
                subtitle = "Penerimaan yang Anda catat akan muncul di sini",
            )
        } else {
            payments.forEach { payment ->
                TFCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = DateUtils.formatForDisplay(payment.date),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            if (payment.note.isNotBlank()) {
                                Text(
                                    text = payment.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        AmountText(amount = payment.amount, isIncome = true)
                    }
                }
            }
        }
    }
}

/** Baris label–nilai pada kartu ringkasan. */
@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
        )
    }
}

/**
 * Dialog catat penerimaan piutang: nominal (default sisa, mendukung pembayaran
 * sebagian dengan validasi maksimal sisa), catatan, dan opsi membuat transaksi
 * pemasukan nyata sekaligus (memilih akun aktif + kategori pemasukan).
 */
@Composable
private fun ReceivablePaymentDialog(
    receivable: Receivable,
    accounts: List<Account>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onConfirm: (
        amount: Long,
        note: String,
        alsoRecordIncome: Boolean,
        incomeAccountId: String?,
        incomeCategoryId: String?,
    ) -> Unit,
) {
    // Default nominal: seluruh sisa piutang (boleh dikurangi untuk sebagian).
    var amountText by remember {
        mutableStateOf(
            receivable.amountRemaining.takeIf { it > 0L }?.toString().orEmpty(),
        )
    }
    var note by remember { mutableStateOf("") }
    var alsoRecordIncome by remember { mutableStateOf(false) }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id.orEmpty()) }
    var selectedCategoryId by remember {
        mutableStateOf(
            categories.firstOrNull { it.name == "Pemasukan Lain" }?.id
                ?: categories.firstOrNull()?.id.orEmpty(),
        )
    }

    val parsedAmount = CurrencyUtils.parseAmount(amountText)
    val amountValid = parsedAmount != null &&
        parsedAmount > 0L &&
        parsedAmount <= receivable.amountRemaining

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Penerimaan") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TFTextField(
                    label = "Nominal (Rp)",
                    value = amountText,
                    onValueChange = { amountText = it },
                    keyboardType = KeyboardType.Number,
                    isError = amountText.isNotBlank() && !amountValid,
                    supportingText = when {
                        parsedAmount != null && parsedAmount > receivable.amountRemaining ->
                            "Melebihi sisa piutang."
                        else -> "Sisa piutang: ${CurrencyUtils.formatRupiah(receivable.amountRemaining)}"
                    },
                )
                TFTextField(
                    label = "Catatan (opsional)",
                    value = note,
                    onValueChange = { note = it },
                    singleLine = false,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Buat juga transaksi pemasukan nyata",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = alsoRecordIncome,
                        onCheckedChange = { alsoRecordIncome = it },
                    )
                }
                if (alsoRecordIncome) {
                    DropdownField(
                        label = "Akun",
                        options = accounts.map { it.id to it.name },
                        selectedId = selectedAccountId,
                        onSelect = { selectedAccountId = it },
                    )
                    DropdownField(
                        label = "Kategori",
                        options = categories.map { it.id to it.name },
                        selectedId = selectedCategoryId,
                        onSelect = { selectedCategoryId = it },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val amount = parsedAmount
                    if (amount != null && amountValid) {
                        onConfirm(
                            amount,
                            note,
                            alsoRecordIncome,
                            selectedAccountId.takeIf { alsoRecordIncome },
                            selectedCategoryId.takeIf { alsoRecordIncome },
                        )
                    }
                },
                enabled = amountValid,
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
        shape = MaterialTheme.shapes.large,
    )
}

/** Dropdown pilihan sederhana (dipakai untuk akun & kategori). */
@Composable
private fun DropdownField(
    label: String,
    options: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selectedId }?.second ?: label
    Box(modifier = modifier) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { (id, optionLabel) ->
                DropdownMenuItem(
                    text = { Text(optionLabel) },
                    onClick = {
                        onSelect(id)
                        expanded = false
                    },
                )
            }
        }
    }
}
