package com.fantrative.transactionflow.ui.screens.bills

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Bill
import com.fantrative.transactionflow.domain.model.BillStatus
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.CategoryType
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.BillRepository
import com.fantrative.transactionflow.domain.repository.CategoryRepository
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.AmountText
import com.fantrative.transactionflow.ui.components.ConfirmDialog
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.LoadingListSkeleton
import com.fantrative.transactionflow.ui.components.SecondaryButton
import com.fantrative.transactionflow.ui.components.StatusChip
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.theme.WarningAmber
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** State UI layar daftar tagihan. */
data class BillsUiState(
    val loggedIn: Boolean = true,
    val loading: Boolean = true,
    val bills: List<Bill> = emptyList(),
    /** Akun aktif — pilihan pencatatan pengeluaran saat menandai lunas. */
    val accounts: List<Account> = emptyList(),
    /** Kategori pengeluaran aktif — default "Tagihan" bila tersedia. */
    val expenseCategories: List<Category> = emptyList(),
    val message: String? = null,
)

/**
 * ViewModel layar Tagihan: daftar tagihan bulanan (reaktif via Flow), tandai
 * lunas (opsional mencatat pengeluaran nyata), dan hapus tagihan.
 */
@HiltViewModel
class BillsViewModel @Inject constructor(
    private val billRepository: BillRepository,
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    private val currentUser: CurrentUser,
) : ViewModel() {

    private val uid: String? = currentUser.uid

    /** null = emisi pertama belum diterima (masih memuat). */
    private val billsFlow: Flow<List<Bill>?> =
        if (uid == null) flowOf(emptyList())
        else kotlinx.coroutines.flow.flow {
            emit(null)
                emitAll(
                billRepository.observeBills(uid).map { bills ->
                    // Belum lunas bulan ini diurutkan paling depan, lalu terdekat.
                    val today = DateUtils.today()
                    bills.sortedWith(
                        compareBy(
                            { it.statusForPeriod(today) == BillStatus.PAID },
                            { it.dueDateForMonth(today) },
                        ),
                    )
                }
            )
        }

    private val accountsFlow: Flow<List<Account>> =
        if (uid == null) flowOf(emptyList())
        else accountRepository.observeAccounts(uid).map { list ->
            list.filter { it.isActive }
        }

    private val categoriesFlow: Flow<List<Category>> =
        if (uid == null) flowOf(emptyList())
        else categoryRepository.observeCategories(uid).map { list ->
            list.filter { it.isActive && it.type == CategoryType.EXPENSE }
        }

    private val _message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<BillsUiState> = combine(
        billsFlow,
        accountsFlow,
        categoriesFlow,
        _message,
    ) { bills, accounts, categories, message ->
        BillsUiState(
            loggedIn = uid != null,
            loading = bills == null,
            bills = bills.orEmpty(),
            accounts = accounts,
            expenseCategories = categories,
            message = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BillsUiState(loggedIn = uid != null),
    )

    /** Tandai lunas tagihan untuk periode ini; opsional mencatat pengeluaran nyata. */
    fun markPaid(
        billId: String,
        alsoRecordExpense: Boolean,
        accountId: String?,
        categoryId: String?,
    ) {
        val uid = currentUser.uid ?: return
        viewModelScope.launch {
            val result = billRepository.markPaid(uid, billId, alsoRecordExpense, accountId, categoryId)
            _message.value = when (result) {
                is AppResult.Success<*> -> "Tagihan ditandai lunas."
                is AppResult.Failure -> result.message
            }
        }
    }

    fun deleteBill(billId: String) {
        val uid = currentUser.uid ?: return
        viewModelScope.launch {
            val result = billRepository.deleteBill(uid, billId)
            _message.value = when (result) {
                is AppResult.Success<*> -> "Tagihan dihapus."
                is AppResult.Failure -> result.message
            }
        }
    }

    fun onMessageShown() {
        _message.value = null
    }
}

/**
 * Layar Tagihan: daftar tagihan bulanan dengan status lunas periode ini,
 * hitung mundur jatuh tempo, tandai lunas (opsional catat pengeluaran), dan hapus.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillsScreen(
    navController: NavHostController,
    viewModel: BillsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val today = remember { DateUtils.today() }

    var markPaidTarget by remember { mutableStateOf<Bill?>(null) }
    var deleteTarget by remember { mutableStateOf<Bill?>(null) }

    LaunchedEffect(uiState.message) {
        uiState.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onMessageShown()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Tagihan") },
                actions = {
                    IconButton(
                        onClick = {
                            navController.navigate(Routes.billEdit()) { launchSingleTop = true }
                        },
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Tambah Tagihan")
                    }
                },
                // Inset status bar sudah dikonsumsi scaffold utama (MainScaffold).
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        when {
            !uiState.loggedIn -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(message = "Silakan login terlebih dahulu.")
            }

            uiState.loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                LoadingListSkeleton()
            }

            uiState.bills.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = "Belum Ada Tagihan",
                    subtitle = "Tambahkan tagihan bulanan seperti listrik, internet, " +
                        "atau cicilan agar tidak ada yang terlewat.",
                )
            }

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(uiState.bills, key = { it.id }) { bill ->
                    BillItem(
                        bill = bill,
                        today = today,
                        onClick = {
                            navController.navigate(Routes.billEdit(bill.id)) { launchSingleTop = true }
                        },
                        onMarkPaid = { markPaidTarget = bill },
                        onDelete = { deleteTarget = bill },
                    )
                }
            }
        }
    }

    // Dialog "tandai lunas" dengan opsi pencatatan pengeluaran nyata.
    markPaidTarget?.let { bill ->
        MarkPaidDialog(
            bill = bill,
            accounts = uiState.accounts,
            categories = uiState.expenseCategories,
            onConfirm = { alsoRecordExpense, accountId, categoryId ->
                viewModel.markPaid(bill.id, alsoRecordExpense, accountId, categoryId)
                markPaidTarget = null
            },
            onDismiss = { markPaidTarget = null },
        )
    }

    deleteTarget?.let { bill ->
        ConfirmDialog(
            title = "Hapus Tagihan?",
            message = "Tagihan \"${bill.name}\" akan dihapus permanen.",
            onConfirm = {
                viewModel.deleteBill(bill.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

/** Kartu satu tagihan: status periode ini, jatuh tempo, dan aksi cepat. */
@Composable
private fun BillItem(
    bill: Bill,
    today: LocalDate,
    onClick: () -> Unit,
    onMarkPaid: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dueDate = bill.dueDateForMonth(today)
    val isPaid = bill.statusForPeriod(today) == BillStatus.PAID
    val daysLeft = DateUtils.daysBetween(today, dueDate)

    TFCard(
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = bill.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            StatusChip(label = if (isPaid) "Lunas" else "Belum Dibayar", positive = isPaid)
        }
        AmountText(amount = bill.amount, isIncome = false)
        Text(
            text = "Jatuh tempo: ${DateUtils.formatForDisplay(dueDate)} " +
                "setiap tanggal ${bill.dueDayOfMonth}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!isPaid && daysLeft >= 0) {
            Text(
                text = "H-$daysLeft hari lagi",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = if (daysLeft <= bill.remindDaysBefore) WarningAmber
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!isPaid) {
                SecondaryButton(
                    text = "Tandai Lunas",
                    onClick = onMarkPaid,
                    modifier = Modifier.weight(1f),
                )
            }
            SecondaryButton(
                text = "Hapus",
                onClick = onDelete,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Dialog tandai lunas: sakelar pencatatan pengeluaran + akun & kategori. */
@Composable
private fun MarkPaidDialog(
    bill: Bill,
    accounts: List<Account>,
    categories: List<Category>,
    onConfirm: (alsoRecordExpense: Boolean, accountId: String?, categoryId: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var alsoRecord by remember(bill.id) { mutableStateOf(false) }
    var selectedAccountId by remember(bill.id) {
        mutableStateOf(bill.autoAccountId.ifBlank { accounts.firstOrNull()?.id.orEmpty() })
    }
    // Default kategori: kategori bawaan tagihan, lalu "Tagihan", lalu pertama.
    var selectedCategoryId by remember(bill.id) {
        mutableStateOf(
            bill.autoCategoryId.ifBlank {
                categories.firstOrNull { it.name.equals("Tagihan", ignoreCase = true) }?.id
                    ?: categories.firstOrNull()?.id.orEmpty()
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tandai Lunas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Tandai \"${bill.name}\" lunas untuk periode " +
                        DateUtils.formatMonthYear(DateUtils.today()) + "?",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Catat juga pengeluaran nyata",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = alsoRecord, onCheckedChange = { alsoRecord = it })
                }
                if (alsoRecord) {
                    TFDropdown(
                        label = "Akun",
                        options = accounts,
                        selectedId = selectedAccountId,
                        optionId = { it.id },
                        optionLabel = { it.name },
                        onSelect = { selectedAccountId = it.id },
                        emptyText = "Belum ada akun aktif",
                    )
                    TFDropdown(
                        label = "Kategori",
                        options = categories,
                        selectedId = selectedCategoryId,
                        optionId = { it.id },
                        optionLabel = { it.name },
                        onSelect = { selectedCategoryId = it.id },
                        emptyText = "Belum ada kategori",
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        alsoRecord,
                        if (alsoRecord && selectedAccountId.isNotBlank()) selectedAccountId else null,
                        if (alsoRecord && selectedCategoryId.isNotBlank()) selectedCategoryId else null,
                    )
                },
                enabled = !alsoRecord || accounts.isNotEmpty(),
            ) { Text("Tandai Lunas") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
        shape = MaterialTheme.shapes.large,
    )
}

/** Dropdown pilihan generik (akun/kategori) bergaya kolom teks outline. */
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
