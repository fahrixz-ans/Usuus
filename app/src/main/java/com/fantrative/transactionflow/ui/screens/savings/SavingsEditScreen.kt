package com.fantrative.transactionflow.ui.screens.savings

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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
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
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.SavingsGoal
import com.fantrative.transactionflow.domain.model.SavingsReminder
import com.fantrative.transactionflow.domain.repository.SavingsGoalRepository
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.TFTextField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** State UI form tambah/ubah target tabungan. */
data class SavingsEditUiState(
    val editMode: Boolean = false,
    val loading: Boolean = false,
    val saving: Boolean = false,
    val name: String = "",
    val targetAmountText: String = "",
    val targetDate: LocalDate? = null,
    val reminder: SavingsReminder = SavingsReminder.NONE,
    /** Hari ke-N untuk pengingat kustom (1-28). */
    val customDay: Int = 1,
    val saved: Boolean = false,
    val error: String? = null,
    val notLoggedIn: Boolean = false,
    val message: String? = null,
)

/**
 * ViewModel form target tabungan. Mode ubah dimuat dari getGoals berdasarkan
 * argumen navigasi goalId (bila ada), lalu disimpan via addGoal/updateGoal.
 */
@HiltViewModel
class SavingsEditViewModel @Inject constructor(
    private val savingsGoalRepository: SavingsGoalRepository,
    savedStateHandle: SavedStateHandle,
    currentUser: CurrentUser,
) : ViewModel() {

    private val goalId: String =
        savedStateHandle.get<String>(Routes.ARG_GOAL_ID).orEmpty()
    private val uid: String? = currentUser.uid
    private val initialState = SavingsEditUiState(
        editMode = goalId.isNotBlank(),
        loading = goalId.isNotBlank(),
    )
    private val _state = MutableStateFlow(initialState)
    val uiState = _state.asStateFlow()

    /** Target asli saat mode ubah (dipertahankan field lain saat update). */
    private var original: SavingsGoal? = null

    init {
        when {
            uid == null -> _state.update { it.copy(loading = false, notLoggedIn = true) }
            goalId.isNotBlank() -> loadExisting()
        }
    }

    private fun loadExisting() {
        val uid = this.uid ?: return
        viewModelScope.launch {
            val result = savingsGoalRepository.getGoals(uid)
            val goal = result.dataOrNull()?.firstOrNull { it.id == goalId }
            if (goal == null) {
                _state.update {
                    it.copy(
                        loading = false,
                        error = "Target tabungan tidak ditemukan atau sudah dihapus.",
                    )
                }
            } else {
                original = goal
                _state.update {
                    it.copy(
                        loading = false,
                        name = goal.name,
                        targetAmountText = goal.targetAmount.toString(),
                        targetDate = goal.targetDate,
                        reminder = goal.reminder,
                        customDay = goal.customDay.coerceIn(1, 28),
                    )
                }
            }
        }
    }

    fun onNameChange(value: String) {
        _state.update { it.copy(name = value) }
    }

    fun onTargetAmountChange(value: String) {
        _state.update { it.copy(targetAmountText = value) }
    }

    fun onTargetDateChange(date: LocalDate?) {
        _state.update { it.copy(targetDate = date) }
    }

    fun onReminderChange(reminder: SavingsReminder) {
        _state.update { it.copy(reminder = reminder) }
    }

    fun onCustomDayChange(day: Int) {
        _state.update { it.copy(customDay = day.coerceIn(1, 28)) }
    }

    /** Simpan target baru/perubahan. Validasi: nama & nominal > 0. */
    fun save() {
        val uid = this.uid ?: return
        val state = _state.value
        val targetAmount = CurrencyUtils.parseAmount(state.targetAmountText) ?: 0L
        if (state.name.isBlank() || targetAmount <= 0L) {
            _state.update { it.copy(message = "Lengkapi nama dan nominal target.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            val result = if (state.editMode) {
                val edited = original?.copy(
                    name = state.name.trim(),
                    targetAmount = targetAmount,
                    targetDate = state.targetDate,
                    reminder = state.reminder,
                    customDay = state.customDay.coerceIn(1, 28),
                ) ?: return@launch
                savingsGoalRepository.updateGoal(uid, edited)
            } else {
                savingsGoalRepository.addGoal(
                    uid = uid,
                    goal = SavingsGoal(
                        ownerId = uid,
                        name = state.name.trim(),
                        targetAmount = targetAmount,
                        targetDate = state.targetDate,
                        reminder = state.reminder,
                        customDay = state.customDay.coerceIn(1, 28),
                        isActive = true,
                    ),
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
 * Layar form target tabungan: nama, nominal target, tanggal target opsional,
 * dan jadwal pengingat (Tanpa/Mingguan/Bulanan/Pilih Hari 1-28). Menambah
 * bila goalId kosong, mengubah bila terisi.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavingsEditScreen(
    navController: NavHostController,
    goalId: String,
    viewModel: SavingsEditViewModel = hiltViewModel(),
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
                    message = if (uiState.editMode) {
                        "Target tabungan diperbarui"
                    } else {
                        "Target tabungan dibuat"
                    },
                    duration = SnackbarDuration.Indefinite,
                )
            }
            navController.popBackStack()
        }
    }

    val parsedAmount = CurrencyUtils.parseAmount(uiState.targetAmountText)
    val amountValid = parsedAmount != null && parsedAmount > 0
    val canSave = !uiState.saving && uiState.name.isNotBlank() && amountValid

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(if (uiState.editMode) "Ubah Target Tabungan" else "Tambah Target Tabungan")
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
                    label = "Nama Target",
                    value = uiState.name,
                    onValueChange = viewModel::onNameChange,
                    supportingText = if (uiState.name.isBlank()) {
                        "Contoh: Dana Darurat"
                    } else {
                        null
                    },
                )

                TFTextField(
                    label = "Nominal Target (Rp)",
                    value = uiState.targetAmountText,
                    onValueChange = viewModel::onTargetAmountChange,
                    keyboardType = KeyboardType.Number,
                    isError = !amountValid && uiState.targetAmountText.isNotBlank(),
                    supportingText = when {
                        parsedAmount != null -> CurrencyUtils.formatRupiah(parsedAmount)
                        uiState.targetAmountText.isNotBlank() -> "Nominal belum valid."
                        else -> "Nominal harus lebih dari 0."
                    },
                )

                OptionalDatePickerField(
                    label = "Tanggal Target (opsional)",
                    value = uiState.targetDate,
                    onValueChange = viewModel::onTargetDateChange,
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Jadwal Pengingat",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = uiState.reminder == SavingsReminder.NONE,
                            onClick = { viewModel.onReminderChange(SavingsReminder.NONE) },
                            label = { Text("Tanpa") },
                        )
                        FilterChip(
                            selected = uiState.reminder == SavingsReminder.WEEKLY,
                            onClick = { viewModel.onReminderChange(SavingsReminder.WEEKLY) },
                            label = { Text("Mingguan") },
                        )
                        FilterChip(
                            selected = uiState.reminder == SavingsReminder.MONTHLY,
                            onClick = { viewModel.onReminderChange(SavingsReminder.MONTHLY) },
                            label = { Text("Bulanan") },
                        )
                        FilterChip(
                            selected = uiState.reminder == SavingsReminder.CUSTOM,
                            onClick = { viewModel.onReminderChange(SavingsReminder.CUSTOM) },
                            label = { Text("Pilih Hari") },
                        )
                    }
                    if (uiState.reminder == SavingsReminder.CUSTOM) {
                        CustomDayDropdown(
                            selectedDay = uiState.customDay,
                            onSelect = viewModel::onCustomDayChange,
                        )
                    }
                }

                PrimaryButton(
                    text = if (uiState.saving) "Menyimpan…" else "Simpan",
                    onClick = viewModel::save,
                    enabled = canSave,
                )
            }
        }
    }
}

/** Kolom tanggal opsional (null = tanpa tanggal) dengan tombol hapus. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionalDatePickerField(
    label: String,
    value: LocalDate?,
    onValueChange: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value?.let { DateUtils.formatForDisplay(it) }.orEmpty(),
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        placeholder = { Text("Tanpa tanggal") },
        leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
        trailingIcon = {
            if (value != null) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Hapus tanggal",
                    modifier = Modifier.clickable { onValueChange(null) },
                )
            }
        },
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .clickable { showPicker = true },
    )
    if (showPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (value ?: DateUtils.today())
                .atStartOfDay(DateUtils.ZONE)
                .toInstant()
                .toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        onValueChange(
                            Instant.ofEpochMilli(millis).atZone(DateUtils.ZONE).toLocalDate()
                        )
                    }
                    showPicker = false
                }) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Batal") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

/** Dropdown pilih hari ke-N (1-28) untuk pengingat kustom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomDayDropdown(
    selectedDay: Int,
    onSelect: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = "Hari ke-$selectedDay",
            onValueChange = {},
            readOnly = true,
            label = { Text("Hari Pengingat") },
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
            (1..28).forEach { day ->
                DropdownMenuItem(
                    text = { Text("Hari ke-$day") },
                    onClick = {
                        onSelect(day)
                        expanded = false
                    },
                )
            }
        }
    }
}
