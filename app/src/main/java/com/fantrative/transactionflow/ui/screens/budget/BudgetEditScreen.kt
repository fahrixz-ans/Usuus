package com.fantrative.transactionflow.ui.screens.budget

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
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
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
import androidx.compose.ui.text.font.FontWeight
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
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.Budget
import com.fantrative.transactionflow.domain.model.BudgetPeriod
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.CategoryType
import com.fantrative.transactionflow.domain.repository.BudgetRepository
import com.fantrative.transactionflow.domain.repository.CategoryRepository
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.TFTextField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** State UI form tambah/ubah anggaran. */
data class BudgetEditUiState(
    val editMode: Boolean = false,
    val loading: Boolean = false,
    val saving: Boolean = false,
    val name: String = "",
    val period: BudgetPeriod = BudgetPeriod.MONTHLY,
    val amountText: String = "",
    /** Kategori pengeluaran aktif sebagai pilihan opsional. */
    val categories: List<Category> = emptyList(),
    /** null = "Semua Kategori" (anggaran keseluruhan). */
    val selectedCategoryId: String? = null,
    val saved: Boolean = false,
    val error: String? = null,
    val notLoggedIn: Boolean = false,
    val message: String? = null,
)

/**
 * ViewModel form anggaran. Mode ubah dimuat dari getBudgets berdasarkan
 * argumen navigasi budgetId (bila ada), lalu disimpan via addBudget/
 * updateBudget.
 */
@HiltViewModel
class BudgetEditViewModel @Inject constructor(
    private val budgetRepository: BudgetRepository,
    categoryRepository: CategoryRepository,
    savedStateHandle: SavedStateHandle,
    currentUser: CurrentUser,
) : ViewModel() {

    private val budgetId: String =
        savedStateHandle.get<String>(Routes.ARG_BUDGET_ID).orEmpty()
    private val uid: String? = currentUser.uid
    private val initialState = BudgetEditUiState(
        editMode = budgetId.isNotBlank(),
        loading = budgetId.isNotBlank(),
    )
    private val _state = MutableStateFlow(initialState)

    /** Anggaran asli saat mode ubah (dipertahankan field lain saat update). */
    private var original: Budget? = null

    private val categoriesFlow: Flow<List<Category>> = uid?.let {
        categoryRepository.observeCategories(it).map { categories ->
            categories.filter { it.isActive && it.type == CategoryType.EXPENSE }
        }
    } ?: flowOf(emptyList())

    val uiState: StateFlow<BudgetEditUiState> = combine(
        _state,
        categoriesFlow,
    ) { state, categories ->
        state.copy(categories = categories)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = initialState,
    )

    init {
        when {
            uid == null -> _state.update { it.copy(loading = false, notLoggedIn = true) }
            budgetId.isNotBlank() -> loadExisting()
        }
    }

    private fun loadExisting() {
        val uid = this.uid ?: return
        viewModelScope.launch {
            val result = budgetRepository.getBudgets(uid)
            val budget = result.dataOrNull()?.firstOrNull { it.id == budgetId }
            if (budget == null) {
                _state.update {
                    it.copy(
                        loading = false,
                        error = "Anggaran tidak ditemukan atau sudah dihapus.",
                    )
                }
            } else {
                original = budget
                _state.update {
                    it.copy(
                        loading = false,
                        name = budget.name,
                        period = budget.period,
                        amountText = budget.amountLimit.toString(),
                        selectedCategoryId = budget.categoryId,
                    )
                }
            }
        }
    }

    fun onNameChange(value: String) {
        _state.update { it.copy(name = value) }
    }

    fun onPeriodChange(period: BudgetPeriod) {
        _state.update { it.copy(period = period) }
    }

    fun onAmountChange(value: String) {
        _state.update { it.copy(amountText = value) }
    }

    fun onCategorySelect(categoryId: String?) {
        _state.update { it.copy(selectedCategoryId = categoryId) }
    }

    /** Simpan anggaran baru/perubahan. Validasi: nama & nominal > 0. */
    fun save() {
        val uid = this.uid ?: return
        val state = _state.value
        val amount = CurrencyUtils.parseAmount(state.amountText) ?: 0L
        if (state.name.isBlank() || amount <= 0L) {
            _state.update { it.copy(message = "Lengkapi nama dan batas nominal anggaran.") }
            return
        }
        val category = state.categories.firstOrNull { it.id == state.selectedCategoryId }
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            val result = if (state.editMode) {
                val edited = original?.copy(
                    name = state.name.trim(),
                    period = state.period,
                    amountLimit = amount,
                    categoryId = category?.id,
                    categoryName = category?.name.orEmpty(),
                ) ?: return@launch
                budgetRepository.updateBudget(uid, edited)
            } else {
                budgetRepository.addBudget(
                    uid = uid,
                    name = state.name.trim(),
                    period = state.period,
                    amountLimit = amount,
                    categoryId = category?.id,
                    categoryName = category?.name.orEmpty(),
                )
            }
            when (result) {
                is AppResult.Success<*> -> _state.update { it.copy(saving = false, saved = true) }
                is AppResult.Failure ->
                    _state.update { it.copy(saving = false, message = result.message) }
            }
        }
    }

    /** Snackbar sudah terbaca pengguna. */
    fun onMessageShown() {
        _state.update { it.copy(message = null) }
    }
}

/**
 * Layar form anggaran: nama, periode (harian/mingguan/bulanan), batas
 * nominal, dan kategori opsional. Menambah bila budgetId kosong, mengubah
 * bila terisi.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetEditScreen(
    navController: NavHostController,
    budgetId: String,
    viewModel: BudgetEditViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.message) {
        uiState.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onMessageShown()
        }
    }
    LaunchedEffect(uiState.saved) {
        if (uiState.saved) {
            // Tampilkan snackbar singkat, lalu kembali ke layar sebelumnya.
            withTimeoutOrNull(1200L) {
                snackbarHostState.showSnackbar(
                    message = if (uiState.editMode) "Anggaran diperbarui" else "Anggaran dibuat",
                    duration = SnackbarDuration.Indefinite,
                )
            }
            navController.popBackStack()
        }
    }

    val parsedAmount = CurrencyUtils.parseAmount(uiState.amountText)
    val amountValid = parsedAmount != null && parsedAmount > 0
    val canSave = !uiState.saving && uiState.name.isNotBlank() && amountValid

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(if (uiState.editMode) "Ubah Anggaran" else "Tambah Anggaran")
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
    ) { padding ->
        val errorMessage = uiState.error
        when {
            uiState.notLoggedIn -> Box(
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
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            errorMessage != null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(message = errorMessage)
            }

            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                TFTextField(
                    label = "Nama Anggaran",
                    value = uiState.name,
                    onValueChange = viewModel::onNameChange,
                    supportingText = if (uiState.name.isBlank()) {
                        "Contoh: Anggaran Makan Bulanan"
                    } else {
                        null
                    },
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Periode",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = uiState.period == BudgetPeriod.DAILY,
                            onClick = { viewModel.onPeriodChange(BudgetPeriod.DAILY) },
                            label = { Text("Harian") },
                        )
                        FilterChip(
                            selected = uiState.period == BudgetPeriod.WEEKLY,
                            onClick = { viewModel.onPeriodChange(BudgetPeriod.WEEKLY) },
                            label = { Text("Mingguan") },
                        )
                        FilterChip(
                            selected = uiState.period == BudgetPeriod.MONTHLY,
                            onClick = { viewModel.onPeriodChange(BudgetPeriod.MONTHLY) },
                            label = { Text("Bulanan") },
                        )
                    }
                }

                TFTextField(
                    label = "Batas Nominal (Rp)",
                    value = uiState.amountText,
                    onValueChange = viewModel::onAmountChange,
                    keyboardType = KeyboardType.Number,
                    isError = !amountValid && uiState.amountText.isNotBlank(),
                    supportingText = when {
                        parsedAmount != null -> CurrencyUtils.formatRupiah(parsedAmount)
                        uiState.amountText.isNotBlank() -> "Nominal belum valid."
                        else -> "Nominal harus lebih dari 0."
                    },
                )

                BudgetCategoryDropdown(
                    categories = uiState.categories,
                    selectedCategoryId = uiState.selectedCategoryId,
                    onSelect = viewModel::onCategorySelect,
                )

                PrimaryButton(
                    text = if (uiState.saving) "Menyimpan…" else "Simpan",
                    onClick = viewModel::save,
                    enabled = canSave,
                )
            }
        }
    }
}

/** Dropdown kategori opsional; pilihan pertama "Semua Kategori" (null). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudgetCategoryDropdown(
    categories: List<Category>,
    selectedCategoryId: String?,
    onSelect: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = categories.firstOrNull { it.id == selectedCategoryId }?.name
        ?: "Semua Kategori"
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = selectedName,
            onValueChange = {},
            readOnly = true,
            label = { Text("Kategori (opsional)") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
            shape = MaterialTheme.shapes.medium,
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("Semua Kategori") },
                onClick = {
                    onSelect(null)
                    expanded = false
                },
            )
            categories.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.name) },
                    onClick = {
                        onSelect(category.id)
                        expanded = false
                    },
                )
            }
        }
    }
}
