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
import com.fantrative.transactionflow.domain.engine.DebtCalculator
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.CategoryType
import com.fantrative.transactionflow.domain.model.Debt
import com.fantrative.transactionflow.domain.model.DebtPayment
import com.fantrative.transactionflow.domain.model.DebtStatus
import com.fantrative.transactionflow.domain.model.Frequency
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.CategoryRepository
import com.fantrative.transactionflow.domain.repository.DebtRepository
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

/** Label ramah untuk frekuensi cicilan. */
private fun Frequency.label(): String = when (this) {
    Frequency.DAILY -> "Harian"
    Frequency.WEEKLY -> "Mingguan"
    Frequency.MONTHLY -> "Bulanan"
}

/** Status UI layar detail utang. */
data class DebtDetailUiState(
    val loginRequired: Boolean = false,
    val loading: Boolean = true,
    val debt: Debt? = null,
    val payments: List<DebtPayment> = emptyList(),
    val deleting: Boolean = false,
    val deleted: Boolean = false,
    /** Pesan hasil operasi (sukses) — ditampilkan lewat snackbar. */
    val message: String? = null,
    /** Pesan galat — ditampilkan lewat snackbar. */
    val error: String? = null,
)

/**
 * ViewModel detail utang: mengamati satu utang dan riwayat pembayarannya
 * secara live, menyediakan akun & kategori pengeluaran untuk opsi pencatatan
 * transaksi nyata, serta aksi bayar dan hapus.
 */
@HiltViewModel
class DebtDetailViewModel @Inject constructor(
    private val debtRepository: DebtRepository,
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    private val currentUser: CurrentUser,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val debtId: String =
        savedStateHandle.get<String>(Routes.ARG_DEBT_ID).orEmpty()

    private val uid: String? = currentUser.uid

    private val _state = MutableStateFlow(DebtDetailUiState())
    val state: StateFlow<DebtDetailUiState> = _state.asStateFlow()

    /** Akun aktif (untuk transaksi pengeluaran nyata saat membayar utang). */
    val accounts: StateFlow<List<Account>> =
        if (uid == null) MutableStateFlow(emptyList())
        else accountRepository.observeAccounts(uid)
            .map { list -> list.filter { it.isActive } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Kategori pengeluaran aktif (default "Tagihan"). */
    val expenseCategories: StateFlow<List<Category>> =
        if (uid == null) MutableStateFlow(emptyList())
        else categoryRepository.observeCategories(uid)
            .map { list -> list.filter { it.isActive && it.type == CategoryType.EXPENSE } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        if (uid == null) {
            _state.update { it.copy(loading = false, loginRequired = true) }
        } else {
            observeDebt(uid)
        }
    }

    /** Amati utang + riwayat pembayarannya (tercermin otomatis setiap perubahan). */
    private fun observeDebt(uid: String) {
        viewModelScope.launch {
            combine(
                debtRepository.observeDebts(uid)
                    .map { debts -> debts.firstOrNull { it.id == debtId } },
                debtRepository.observePayments(uid, debtId),
            ) { debt, payments -> debt to payments }
                .collect { (debt, payments) ->
                    _state.update {
                        it.copy(
                            loading = false,
                            debt = debt,
                            payments = payments.sortedWith(
                                compareByDescending<DebtPayment> { p -> p.date }
                                    .thenByDescending { p -> p.createdAt },
                            ),
                        )
                    }
                }
        }
    }

    /**
     * Catat pembayaran utang. Bila [alsoRecordExpense] aktif, transaksi
     * pengeluaran nyata dibuat sekaligus oleh repositori (batch yang sama).
     */
    fun addPayment(
        amount: Long,
        note: String,
        alsoRecordExpense: Boolean,
        expenseAccountId: String?,
        expenseCategoryId: String?,
    ) {
        val currentUid = currentUser.uid ?: run {
            _state.update { it.copy(loginRequired = true) }
            return
        }
        val debt = _state.value.debt ?: return
        if (amount <= 0L) {
            _state.update { it.copy(error = "Masukkan nominal yang valid (lebih dari Rp0).") }
            return
        }
        if (amount > debt.amountRemaining) {
            _state.update {
                it.copy(
                    error = "Nominal melebihi sisa utang " +
                        "(${CurrencyUtils.formatRupiah(debt.amountRemaining)}).",
                )
            }
            return
        }
        if (alsoRecordExpense && (expenseAccountId.isNullOrBlank() || expenseCategoryId.isNullOrBlank())) {
            _state.update {
                it.copy(error = "Pilih akun dan kategori untuk transaksi pengeluaran.")
            }
            return
        }

        viewModelScope.launch {
            debtRepository.addPayment(
                uid = currentUid,
                debtId = debtId,
                amount = amount,
                note = note.trim(),
                alsoRecordExpense = alsoRecordExpense,
                expenseAccountId = expenseAccountId.takeIf { alsoRecordExpense },
                expenseCategoryId = expenseCategoryId.takeIf { alsoRecordExpense },
            )
                .onSuccess {
                    val remaining = debt.amountRemaining - amount
                    _state.update {
                        it.copy(
                            message = if (remaining <= 0L) {
                                "Pembayaran tercatat. Utang telah lunas!"
                            } else {
                                "Pembayaran utang berhasil dicatat."
                            },
                        )
                    }
                }
                .onFailure { message ->
                    _state.update { it.copy(error = message) }
                }
        }
    }

    /** Hapus utang (dengan konfirmasi dari layar). */
    fun delete() {
        val currentUid = currentUser.uid ?: run {
            _state.update { it.copy(loginRequired = true) }
            return
        }
        if (_state.value.deleting || _state.value.debt == null) return
        _state.update { it.copy(deleting = true, error = null) }
        viewModelScope.launch {
            debtRepository.deleteDebt(currentUid, debtId)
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
 * Layar detail utang: ringkasan sisa, jatuh tempo, jadwal cicilan berikutnya,
 * pencatatan pembayaran (opsional diikuti transaksi pengeluaran nyata),
 * riwayat pembayaran, dan hapus utang.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtDetailScreen(navController: NavHostController, debtId: String) {
    val viewModel: DebtDetailViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val expenseCategories by viewModel.expenseCategories.collectAsStateWithLifecycle()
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

    val debt = state.debt

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Detail Utang") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            navController.navigate(Routes.debtEdit(debtId)) {
                                launchSingleTop = true
                            }
                        },
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "Ubah Utang")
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

            debt == null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(message = state.error ?: "Utang tidak ditemukan.")
            }

            else -> DebtDetailContent(
                debt = debt,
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

    if (showPaymentDialog && debt != null) {
        DebtPaymentDialog(
            debt = debt,
            accounts = accounts,
            categories = expenseCategories,
            onDismiss = { showPaymentDialog = false },
            onConfirm = { amount, note, alsoRecordExpense, accountId, categoryId ->
                showPaymentDialog = false
                viewModel.addPayment(amount, note, alsoRecordExpense, accountId, categoryId)
            },
        )
    }

    if (showDeleteDialog && debt != null) {
        ConfirmDialog(
            title = "Hapus Utang",
            message = "Utang kepada \"${debt.personName}\" akan dihapus beserta " +
                "riwayat pembayarannya. Tindakan ini tidak dapat dibatalkan.",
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

/** Isi layar detail: kartu ringkasan, jadwal cicilan, tombol aksi, riwayat. */
@Composable
private fun DebtDetailContent(
    debt: Debt,
    payments: List<DebtPayment>,
    onAddPayment: () -> Unit,
    onDelete: () -> Unit,
    deleteEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val today = remember { DateUtils.today() }
    val nextInstallment = remember(debt, today) {
        DebtCalculator.nextInstallmentDate(debt, today)
    }
    val schedule = remember(debt, today) {
        DebtCalculator.suggestSchedule(debt, today)
    }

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
                    text = debt.personName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                AmountText(
                    amount = debt.amountRemaining,
                    isIncome = false,
                    style = MaterialTheme.typography.headlineMedium,
                )
                StatusChip(
                    label = if (debt.status == DebtStatus.PAID) "Lunas" else "Aktif",
                    positive = debt.status == DebtStatus.PAID,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            DetailRow(
                label = "Nominal Awal",
                value = CurrencyUtils.formatRupiah(debt.amountOriginal),
            )
            DetailRow(
                label = "Jatuh Tempo",
                value = debt.dueDate?.let { DateUtils.formatForDisplay(it) }
                    ?: "Tanpa jatuh tempo",
            )
            if (debt.installmentAmount > 0L) {
                DetailRow(
                    label = "Cicilan",
                    value = "${CurrencyUtils.formatRupiah(debt.installmentAmount)} • " +
                        debt.installmentFrequency.label(),
                )
                DetailRow(
                    label = "Cicilan Berikutnya",
                    value = nextInstallment?.let { DateUtils.formatForDisplay(it) } ?: "-",
                )
            }
            if (debt.note.isNotBlank()) {
                DetailRow(label = "Catatan", value = debt.note)
            }
        }

        // Jadwal pelunasan: tampilkan 3 cicilan berikutnya.
        if (debt.installmentAmount > 0L && schedule.isNotEmpty()) {
            TFCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(title = "Jadwal Pelunasan")
                schedule.take(3).forEach { (date, amount) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = DateUtils.formatForDisplay(date),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        AmountText(
                            amount = amount,
                            isIncome = false,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                if (schedule.size > 3) {
                    Text(
                        text = "+ ${schedule.size - 3} cicilan lagi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        PrimaryButton(
            text = "Catat Pembayaran",
            onClick = onAddPayment,
            enabled = debt.status == DebtStatus.ACTIVE && debt.amountRemaining > 0L,
        )
        SecondaryButton(
            text = "Hapus Utang",
            onClick = onDelete,
            enabled = deleteEnabled,
        )

        SectionTitle(title = "Riwayat Pembayaran")
        if (payments.isEmpty()) {
            EmptyState(
                title = "Belum Ada Pembayaran",
                subtitle = "Pembayaran yang Anda catat akan muncul di sini",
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
                        AmountText(amount = payment.amount, isIncome = false)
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
 * Dialog catat pembayaran utang: nominal (default nominal cicilan, maksimal
 * sisa utang), catatan, dan opsi membuat transaksi pengeluaran nyata sekaligus
 * (memilih akun aktif + kategori pengeluaran, default "Tagihan").
 */
@Composable
private fun DebtPaymentDialog(
    debt: Debt,
    accounts: List<Account>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onConfirm: (
        amount: Long,
        note: String,
        alsoRecordExpense: Boolean,
        expenseAccountId: String?,
        expenseCategoryId: String?,
    ) -> Unit,
) {
    // Default nominal: cicilan bila ada (dibatasi sisa utang), kosong bila tidak.
    val defaultAmount = debt.installmentAmount
        .takeIf { it > 0L }
        ?.let { minOf(it, debt.amountRemaining) }
        ?.toString()
        .orEmpty()

    var amountText by remember { mutableStateOf(defaultAmount) }
    var note by remember { mutableStateOf("") }
    var alsoRecordExpense by remember { mutableStateOf(false) }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id.orEmpty()) }
    var selectedCategoryId by remember {
        mutableStateOf(
            categories.firstOrNull { it.name == "Tagihan" }?.id
                ?: categories.firstOrNull()?.id.orEmpty(),
        )
    }

    val parsedAmount = CurrencyUtils.parseAmount(amountText)
    val amountValid = parsedAmount != null &&
        parsedAmount > 0L &&
        parsedAmount <= debt.amountRemaining

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Pembayaran") },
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
                        parsedAmount != null && parsedAmount > debt.amountRemaining ->
                            "Melebihi sisa utang."
                        else -> "Sisa utang: ${CurrencyUtils.formatRupiah(debt.amountRemaining)}"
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
                        text = "Buat juga transaksi pengeluaran nyata",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = alsoRecordExpense,
                        onCheckedChange = { alsoRecordExpense = it },
                    )
                }
                if (alsoRecordExpense) {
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
                            alsoRecordExpense,
                            selectedAccountId.takeIf { alsoRecordExpense },
                            selectedCategoryId.takeIf { alsoRecordExpense },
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
