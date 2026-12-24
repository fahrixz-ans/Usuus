package com.fantrative.transactionflow.ui.screens.recurring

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.CategoryType
import com.fantrative.transactionflow.domain.model.Frequency
import com.fantrative.transactionflow.domain.model.RecurringTransaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.CategoryRepository
import com.fantrative.transactionflow.domain.repository.RecurringTransactionRepository
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.DatePickerField
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.SectionTitle
import com.fantrative.transactionflow.ui.components.TFTextField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** State UI formulir tambah/ubah transaksi berulang. */
data class RecurringEditUiState(
    val editMode: Boolean = false,
    val name: String = "",
    val type: TransactionType = TransactionType.EXPENSE,
    val amountText: String = "",
    val categoryId: String = "",
    val accountId: String = "",
    val frequency: Frequency = Frequency.MONTHLY,
    /** Tanggal mulai (sama dengan jadwal berikutnya saat dibuat). */
    val nextRunDate: LocalDate = DateUtils.today(),
    val note: String = "",
    val loading: Boolean = false,
    val saving: Boolean = false,
    val message: String? = null,
    val saved: Boolean = false,
)

/**
 * ViewModel formulir transaksi berulang. Mode ubah aktif bila argumen
 * recurringId tidak kosong. Nama akun & kategori didenormalisasi ke template
 * agar daftar tetap informatif saat referensi berubah.
 */
@HiltViewModel
class RecurringEditViewModel @Inject constructor(
    private val recurringRepository: RecurringTransactionRepository,
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    private val currentUser: CurrentUser,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val recurringId: String =
        savedStateHandle.get<String>(Routes.ARG_RECURRING_ID).orEmpty()

    private val uid: String? = currentUser.uid

    /** Akun aktif milik pengguna. */
    val accounts: StateFlow<List<Account>> =
        if (uid == null) MutableStateFlow(emptyList())
        else accountRepository.observeAccounts(uid)
            .map { list -> list.filter { it.isActive } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Semua kategori aktif; penyaringan per jenis dilakukan di layar. */
    val categories: StateFlow<List<Category>> =
        if (uid == null) MutableStateFlow(emptyList())
        else categoryRepository.observeCategories(uid)
            .map { list -> list.filter { it.isActive } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _state = MutableStateFlow(RecurringEditUiState())
    val state: StateFlow<RecurringEditUiState> = _state.asStateFlow()

    /** Salinan template asli saat mode ubah. */
    private var original: RecurringTransaction? = null

    init {
        val currentUid = currentUser.uid
        if (currentUid == null) {
            _state.update { it.copy(message = "Silakan login terlebih dahulu.") }
        } else if (recurringId.isNotBlank()) {
            viewModelScope.launch {
                _state.update { it.copy(loading = true) }
                val item = recurringRepository.getRecurring(currentUid).dataOrNull()
                    ?.firstOrNull { it.id == recurringId }
                if (item == null) {
                    _state.update {
                        it.copy(
                            loading = false,
                            message = "Transaksi berulang tidak ditemukan.",
                        )
                    }
                } else {
                    original = item
                    _state.update {
                        it.copy(
                            editMode = true,
                            loading = false,
                            name = item.name,
                            type = item.type,
                            amountText = if (item.amount > 0) item.amount.toString() else "",
                            categoryId = item.categoryId,
                            accountId = item.accountId,
                            frequency = item.frequency,
                            nextRunDate = item.nextRunDate,
                            note = item.note,
                        )
                    }
                }
            }
        }
    }

    fun onNameChange(value: String) {
        _state.update { it.copy(name = value) }
    }

    /** Mengubah jenis juga mengosongkan kategori (dipilih ulang otomatis). */
    fun onTypeChange(type: TransactionType) {
        _state.update { it.copy(type = type, categoryId = "") }
    }

    fun onAmountChange(value: String) {
        _state.update { it.copy(amountText = value.filter { char -> char.isDigit() }) }
    }

    fun onCategorySelect(categoryId: String) {
        _state.update { it.copy(categoryId = categoryId) }
    }

    fun onAccountSelect(accountId: String) {
        _state.update { it.copy(accountId = accountId) }
    }

    fun onFrequencyChange(frequency: Frequency) {
        _state.update { it.copy(frequency = frequency) }
    }

    fun onNextRunDateChange(date: LocalDate) {
        _state.update { it.copy(nextRunDate = date) }
    }

    fun onNoteChange(value: String) {
        _state.update { it.copy(note = value) }
    }

    fun onMessageShown() {
        _state.update { it.copy(message = null) }
    }

    /** Validasi lalu simpan (tambah bila baru, perbarui bila mode ubah). */
    fun save() {
        val uid = currentUser.uid ?: run {
            _state.update { it.copy(message = "Silakan login terlebih dahulu.") }
            return
        }
        val current = _state.value
        val name = current.name.trim()
        val amount = CurrencyUtils.parseAmount(current.amountText)

        if (name.isEmpty()) {
            _state.update { it.copy(message = "Nama transaksi wajib diisi.") }
            return
        }
        if (amount == null) {
            _state.update { it.copy(message = "Nominal belum valid.") }
            return
        }
        if (current.accountId.isBlank()) {
            _state.update { it.copy(message = "Pilih akun terlebih dahulu.") }
            return
        }
        // Mode ubah tetapi data lama gagal dimuat: jangan tambah data baru.
        if (recurringId.isNotBlank() && original == null) {
            _state.update { it.copy(message = "Transaksi berulang tidak ditemukan.") }
            return
        }

        val existing = original
        val account = accounts.value.firstOrNull { it.id == current.accountId }
        val categoryType = if (current.type == TransactionType.INCOME) {
            CategoryType.INCOME
        } else {
            CategoryType.EXPENSE
        }
        val category = categories.value.firstOrNull {
            it.id == current.categoryId && it.type == categoryType
        }
        val recurring = RecurringTransaction(
            id = existing?.id.orEmpty(),
            ownerId = existing?.ownerId ?: uid,
            name = name,
            type = current.type,
            amount = amount,
            categoryId = category?.id.orEmpty(),
            categoryName = category?.name.orEmpty(),
            accountId = current.accountId,
            accountName = account?.name.orEmpty(),
            note = current.note.trim(),
            frequency = current.frequency,
            nextRunDate = current.nextRunDate,
            lastRunDate = existing?.lastRunDate,
            isActive = existing?.isActive ?: true,
            createdAt = existing?.createdAt ?: 0L,
            updatedAt = existing?.updatedAt ?: 0L,
        )

        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            val result: AppResult<*> = if (existing == null) {
                recurringRepository.addRecurring(uid, recurring)
            } else {
                recurringRepository.updateRecurring(uid, recurring)
            }
            when (result) {
                is AppResult.Success<*> -> _state.update { it.copy(saving = false, saved = true) }
                is AppResult.Failure ->
                    _state.update { it.copy(saving = false, message = result.message) }
            }
        }
    }
}

/**
 * Layar tambah/ubah transaksi berulang: nama, jenis, nominal, kategori,
 * akun, frekuensi, tanggal mulai, dan catatan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringEditScreen(
    navController: NavHostController,
    recurringId: String,
    viewModel: RecurringEditViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Kategori mengikuti jenis transaksi terpilih.
    val filteredCategories = remember(state.type, categories) {
        val categoryType = if (state.type == TransactionType.INCOME) {
            CategoryType.INCOME
        } else {
            CategoryType.EXPENSE
        }
        categories.filter { it.type == categoryType }
    }

    // Pilih otomatis kategori pertama bila belum/tdk valid untuk jenis ini.
    LaunchedEffect(filteredCategories) {
        if (filteredCategories.isNotEmpty() &&
            filteredCategories.none { it.id == state.categoryId }
        ) {
            viewModel.onCategorySelect(filteredCategories.first().id)
        }
    }

    // Pilih otomatis akun aktif pertama bila belum/tidak valid.
    LaunchedEffect(accounts) {
        if (accounts.isNotEmpty() && accounts.none { it.id == state.accountId }) {
            viewModel.onAccountSelect(accounts.first().id)
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onMessageShown()
        }
    }
    LaunchedEffect(state.saved) {
        if (state.saved) navController.popBackStack()
    }

    // Validasi tampilan — VM memvalidasi ulang saat simpan.
    val amount = CurrencyUtils.parseAmount(state.amountText)
    val formValid = state.name.isNotBlank() && amount != null && state.accountId.isNotBlank()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(if (state.editMode) "Ubah Transaksi Berulang" else "Tambah Transaksi Berulang")
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                // Inset status bar sudah dikonsumsi scaffold utama (MainScaffold).
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TFTextField(
                label = "Nama Transaksi",
                value = state.name,
                onValueChange = viewModel::onNameChange,
            )

            SectionTitle("Jenis")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.type == TransactionType.EXPENSE,
                    onClick = { viewModel.onTypeChange(TransactionType.EXPENSE) },
                    label = { Text("Pengeluaran") },
                )
                FilterChip(
                    selected = state.type == TransactionType.INCOME,
                    onClick = { viewModel.onTypeChange(TransactionType.INCOME) },
                    label = { Text("Pemasukan") },
                )
            }

            TFTextField(
                label = "Nominal (Rp)",
                value = state.amountText,
                onValueChange = viewModel::onAmountChange,
                keyboardType = KeyboardType.Number,
                isError = state.amountText.isNotBlank() && amount == null,
                supportingText = when {
                    amount != null -> CurrencyUtils.formatRupiah(amount)
                    state.amountText.isNotBlank() -> "Nominal belum valid."
                    else -> null
                },
            )

            TFDropdown(
                label = "Kategori",
                options = filteredCategories,
                selectedId = state.categoryId,
                optionId = { it.id },
                optionLabel = { it.name },
                onSelect = { viewModel.onCategorySelect(it.id) },
                emptyText = "Belum ada kategori",
            )

            TFDropdown(
                label = "Akun",
                options = accounts,
                selectedId = state.accountId,
                optionId = { it.id },
                optionLabel = { it.name },
                onSelect = { viewModel.onAccountSelect(it.id) },
                emptyText = "Belum ada akun aktif",
            )

            SectionTitle("Frekuensi")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.frequency == Frequency.DAILY,
                    onClick = { viewModel.onFrequencyChange(Frequency.DAILY) },
                    label = { Text("Harian") },
                )
                FilterChip(
                    selected = state.frequency == Frequency.WEEKLY,
                    onClick = { viewModel.onFrequencyChange(Frequency.WEEKLY) },
                    label = { Text("Mingguan") },
                )
                FilterChip(
                    selected = state.frequency == Frequency.MONTHLY,
                    onClick = { viewModel.onFrequencyChange(Frequency.MONTHLY) },
                    label = { Text("Bulanan") },
                )
            }

            DatePickerField(
                label = "Tanggal Mulai / Berikutnya",
                value = state.nextRunDate,
                onValueChange = viewModel::onNextRunDateChange,
            )

            TFTextField(
                label = "Catatan (opsional)",
                value = state.note,
                onValueChange = viewModel::onNoteChange,
                singleLine = false,
            )

            PrimaryButton(
                text = "Simpan",
                onClick = viewModel::save,
                enabled = formValid && !state.saving,
            )
        }
    }
}

/** Dropdown pilihan generik (kategori/akun) bergaya kolom teks outline. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> TFDropdown(
    label: String,
    options: List<T>,
    selectedId: String,
    optionId: (T) -> String,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    emptyText: String = "Belum ada pilihan",
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = options.firstOrNull { optionId(it) == selectedId }?.let(optionLabel)

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = selectedName ?: if (options.isEmpty()) emptyText else "Pilih",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
            shape = MaterialTheme.shapes.medium,
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            if (options.isEmpty()) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = emptyText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = { expanded = false },
                )
            }
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}
