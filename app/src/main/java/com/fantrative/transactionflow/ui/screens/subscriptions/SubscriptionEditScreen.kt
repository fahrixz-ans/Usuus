package com.fantrative.transactionflow.ui.screens.subscriptions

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
import com.fantrative.transactionflow.domain.model.BillingCycle
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.CategoryType
import com.fantrative.transactionflow.domain.model.Subscription
import com.fantrative.transactionflow.domain.repository.CategoryRepository
import com.fantrative.transactionflow.domain.repository.SubscriptionRepository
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

/** State UI formulir tambah/ubah langganan. */
data class SubscriptionEditUiState(
    val editMode: Boolean = false,
    val name: String = "",
    val amountText: String = "",
    val cycle: BillingCycle = BillingCycle.MONTHLY,
    val nextBillingDate: LocalDate = DateUtils.today(),
    /** Kategori pengeluaran opsional. */
    val categoryId: String = "",
    val note: String = "",
    val loading: Boolean = false,
    val saving: Boolean = false,
    val message: String? = null,
    val saved: Boolean = false,
)

/**
 * ViewModel formulir langganan. Mode ubah aktif bila argumen subscriptionId
 * tidak kosong; data lama dimuat sekali lalu dipertahankan.
 */
@HiltViewModel
class SubscriptionEditViewModel @Inject constructor(
    private val subscriptionRepository: SubscriptionRepository,
    categoryRepository: CategoryRepository,
    private val currentUser: CurrentUser,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val subscriptionId: String =
        savedStateHandle.get<String>(Routes.ARG_SUBSCRIPTION_ID).orEmpty()

    private val uid: String? = currentUser.uid

    /** Kategori pengeluaran aktif sebagai pilihan dropdown (opsional). */
    val categories: StateFlow<List<Category>> =
        if (uid == null) MutableStateFlow(emptyList())
        else categoryRepository.observeCategories(uid)
            .map { list -> list.filter { it.isActive && it.type == CategoryType.EXPENSE } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _state = MutableStateFlow(SubscriptionEditUiState())
    val state: StateFlow<SubscriptionEditUiState> = _state.asStateFlow()

    /** Salinan langganan asli saat mode ubah. */
    private var original: Subscription? = null

    init {
        val currentUid = currentUser.uid
        if (currentUid == null) {
            _state.update { it.copy(message = "Silakan login terlebih dahulu.") }
        } else if (subscriptionId.isNotBlank()) {
            viewModelScope.launch {
                _state.update { it.copy(loading = true) }
                val subscription = subscriptionRepository.getSubscriptions(currentUid)
                    .dataOrNull()
                    ?.firstOrNull { it.id == subscriptionId }
                if (subscription == null) {
                    _state.update {
                        it.copy(loading = false, message = "Langganan tidak ditemukan.")
                    }
                } else {
                    original = subscription
                    _state.update {
                        it.copy(
                            editMode = true,
                            loading = false,
                            name = subscription.name,
                            amountText = if (subscription.amount > 0) {
                                subscription.amount.toString()
                            } else {
                                ""
                            },
                            cycle = subscription.cycle,
                            nextBillingDate = subscription.nextBillingDate,
                            categoryId = subscription.categoryId,
                            note = subscription.note,
                        )
                    }
                }
            }
        }
    }

    fun onNameChange(value: String) {
        _state.update { it.copy(name = value) }
    }

    fun onAmountChange(value: String) {
        _state.update { it.copy(amountText = value.filter { char -> char.isDigit() }) }
    }

    fun onCycleChange(cycle: BillingCycle) {
        _state.update { it.copy(cycle = cycle) }
    }

    fun onNextBillingDateChange(date: LocalDate) {
        _state.update { it.copy(nextBillingDate = date) }
    }

    fun onCategorySelect(categoryId: String) {
        _state.update { it.copy(categoryId = categoryId) }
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
            _state.update { it.copy(message = "Nama langganan wajib diisi.") }
            return
        }
        if (amount == null) {
            _state.update { it.copy(message = "Nominal belum valid.") }
            return
        }
        // Mode ubah tetapi data lama gagal dimuat: jangan tambah data baru.
        if (subscriptionId.isNotBlank() && original == null) {
            _state.update { it.copy(message = "Langganan tidak ditemukan.") }
            return
        }

        val existing = original
        val subscription = Subscription(
            id = existing?.id.orEmpty(),
            ownerId = existing?.ownerId ?: uid,
            name = name,
            amount = amount,
            cycle = current.cycle,
            nextBillingDate = current.nextBillingDate,
            remindDaysBefore = existing?.remindDaysBefore ?: 3,
            categoryId = current.categoryId,
            isActive = existing?.isActive ?: true,
            note = current.note.trim(),
            createdAt = existing?.createdAt ?: 0L,
            updatedAt = existing?.updatedAt ?: 0L,
        )

        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            val result: AppResult<*> = if (existing == null) {
                subscriptionRepository.addSubscription(uid, subscription)
            } else {
                subscriptionRepository.updateSubscription(uid, subscription)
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
 * Layar tambah/ubah langganan: nama, nominal, siklus tagihan, tanggal tagih
 * berikutnya, kategori opsional, dan catatan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionEditScreen(
    navController: NavHostController,
    subscriptionId: String,
    viewModel: SubscriptionEditViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onMessageShown()
        }
    }
    LaunchedEffect(state.saved) {
        if (state.saved) navController.popBackStack()
    }

    // Validasi tampilan nominal — VM memvalidasi ulang saat simpan.
    val amount = CurrencyUtils.parseAmount(state.amountText)
    val formValid = state.name.isNotBlank() && amount != null

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(if (state.editMode) "Ubah Langganan" else "Tambah Langganan") },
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
                label = "Nama Langganan",
                value = state.name,
                onValueChange = viewModel::onNameChange,
            )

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

            SectionTitle("Siklus")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.cycle == BillingCycle.WEEKLY,
                    onClick = { viewModel.onCycleChange(BillingCycle.WEEKLY) },
                    label = { Text("Mingguan") },
                )
                FilterChip(
                    selected = state.cycle == BillingCycle.MONTHLY,
                    onClick = { viewModel.onCycleChange(BillingCycle.MONTHLY) },
                    label = { Text("Bulanan") },
                )
                FilterChip(
                    selected = state.cycle == BillingCycle.YEARLY,
                    onClick = { viewModel.onCycleChange(BillingCycle.YEARLY) },
                    label = { Text("Tahunan") },
                )
            }

            DatePickerField(
                label = "Tanggal Tagih Berikutnya",
                value = state.nextBillingDate,
                onValueChange = viewModel::onNextBillingDateChange,
            )

            CategoryDropdown(
                categories = categories,
                selectedId = state.categoryId,
                onSelect = viewModel::onCategorySelect,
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

/** Dropdown kategori pengeluaran opsional (bisa "Tanpa kategori"). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDropdown(
    categories: List<Category>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName =
        categories.firstOrNull { it.id == selectedId }?.name ?: "Tanpa kategori"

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
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("Tanpa kategori") },
                onClick = {
                    onSelect("")
                    expanded = false
                },
            )
            if (categories.isEmpty()) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Belum ada kategori pengeluaran",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = { expanded = false },
                )
            }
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
