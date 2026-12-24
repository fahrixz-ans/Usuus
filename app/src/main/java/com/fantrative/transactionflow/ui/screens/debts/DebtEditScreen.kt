package com.fantrative.transactionflow.ui.screens.debts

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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.core.InputValidator
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.engine.DebtCalculator
import com.fantrative.transactionflow.domain.model.Debt
import com.fantrative.transactionflow.domain.model.Frequency
import com.fantrative.transactionflow.domain.repository.DebtRepository
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.DatePickerField
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.SectionTitle
import com.fantrative.transactionflow.ui.components.TFTextField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import javax.inject.Inject

/** Opsi frekuensi cicilan dengan label Bahasa Indonesia. */
private val frequencyOptions = listOf(
    Frequency.DAILY to "Harian",
    Frequency.WEEKLY to "Mingguan",
    Frequency.MONTHLY to "Bulanan",
)

/** Status UI layar tambah/ubah utang. */
data class DebtEditUiState(
    val editMode: Boolean = false,
    /** true bila pengguna belum login (form tidak bisa dipakai). */
    val loginRequired: Boolean = false,
    val personName: String = "",
    val amountText: String = "",
    val dueDate: LocalDate? = null,
    val note: String = "",
    val installmentEnabled: Boolean = false,
    val installmentAmountText: String = "",
    val installmentFrequency: Frequency = Frequency.MONTHLY,
    val loading: Boolean = false,
    /** Galat fatal saat memuat data ubah (layar menampilkan ErrorState). */
    val fatalError: String? = null,
    val saving: Boolean = false,
    /** Galat non-fatal (validasi/penyimpanan) — ditampilkan lewat snackbar. */
    val error: String? = null,
    val saved: Boolean = false,
)

/**
 * ViewModel tambah/ubah utang. Saat mode ubah, sisa utang disesuaikan dengan
 * selisih nominal baru terhadap nominal awal agar riwayat pembayaran tetap
 * diperhitungkan.
 */
@HiltViewModel
class DebtEditViewModel @Inject constructor(
    private val debtRepository: DebtRepository,
    private val currentUser: CurrentUser,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val debtId: String = savedStateHandle.get<String>(Routes.ARG_DEBT_ID).orEmpty()
    private val uid: String? = currentUser.uid

    /** Data asli saat mode ubah (acuan penyesuaian sisa utang). */
    private var original: Debt? = null

    private val _state = MutableStateFlow(DebtEditUiState())
    val state: StateFlow<DebtEditUiState> = _state.asStateFlow()

    init {
        if (uid == null) {
            _state.update { it.copy(loginRequired = true) }
        } else if (debtId.isNotBlank()) {
            _state.update { it.copy(editMode = true, loading = true) }
            loadForEdit()
        }
    }

    // ------------------------------------------------------------------ muat

    private fun loadForEdit() {
        val currentUid = uid ?: return
        viewModelScope.launch {
            debtRepository.getDebts(currentUid)
                .onSuccess { debts ->
                    val debt = debts.firstOrNull { it.id == debtId }
                    if (debt == null) {
                        _state.update { it.copy(loading = false, fatalError = "Utang tidak ditemukan.") }
                    } else {
                        original = debt
                        _state.update {
                            it.copy(
                                loading = false,
                                personName = debt.personName,
                                amountText = if (debt.amountOriginal > 0L) {
                                    debt.amountOriginal.toString()
                                } else {
                                    ""
                                },
                                dueDate = debt.dueDate,
                                note = debt.note,
                                installmentEnabled = debt.installmentAmount > 0L,
                                installmentAmountText = if (debt.installmentAmount > 0L) {
                                    debt.installmentAmount.toString()
                                } else {
                                    ""
                                },
                                installmentFrequency = debt.installmentFrequency,
                            )
                        }
                    }
                }
                .onFailure { message ->
                    _state.update {
                        it.copy(loading = false, fatalError = "Gagal memuat utang: $message")
                    }
                }
        }
    }

    /** Coba muat ulang data ubah (dipakai tombol coba lagi pada ErrorState). */
    fun retryLoad() {
        if (debtId.isBlank()) return
        _state.update { it.copy(loading = true, fatalError = null) }
        loadForEdit()
    }

    // ------------------------------------------------------------- perubahan

    fun onPersonNameChange(value: String) {
        _state.update { it.copy(personName = value) }
    }

    fun onAmountChange(value: String) {
        _state.update { it.copy(amountText = value) }
    }

    fun onDueDateChange(value: LocalDate?) {
        _state.update { it.copy(dueDate = value) }
    }

    fun onNoteChange(value: String) {
        _state.update { it.copy(note = value) }
    }

    fun onInstallmentEnabledChange(value: Boolean) {
        _state.update { it.copy(installmentEnabled = value) }
    }

    fun onInstallmentAmountChange(value: String) {
        _state.update { it.copy(installmentAmountText = value) }
    }

    fun onFrequencyChange(value: Frequency) {
        _state.update { it.copy(installmentFrequency = value) }
    }

    // ---------------------------------------------------------------- simpan

    fun save() {
        val s = _state.value
        if (s.saving || s.saved) return
        val currentUid = currentUser.uid ?: run {
            _state.update { it.copy(loginRequired = true) }
            return
        }

        val personName = s.personName.trim()
        if (personName.isEmpty()) {
            _state.update { it.copy(error = "Masukkan nama pihak terlebih dahulu.") }
            return
        }
        val amount = CurrencyUtils.parseAmount(s.amountText)
        if (amount == null || !InputValidator.isValidAmount(amount)) {
            _state.update { it.copy(error = "Masukkan nominal yang valid (lebih dari Rp0).") }
            return
        }
        val installmentAmount = if (s.installmentEnabled) {
            CurrencyUtils.parseAmount(s.installmentAmountText)
        } else {
            null
        }
        if (s.installmentEnabled && (installmentAmount == null || installmentAmount <= 0L)) {
            _state.update { it.copy(error = "Masukkan nominal cicilan yang valid (lebih dari Rp0).") }
            return
        }

        // Sisa utang mengikuti selisih nominal (pembayaran yang sudah masuk tetap dihitung).
        val base = original
        val newRemaining = if (base == null) {
            amount
        } else {
            (base.amountRemaining + (amount - base.amountOriginal)).coerceAtLeast(0L)
        }

        val debt = Debt(
            id = if (s.editMode) debtId else "",
            ownerId = currentUid,
            personName = personName,
            amountOriginal = amount,
            amountRemaining = newRemaining,
            dueDate = s.dueDate,
            installmentAmount = installmentAmount ?: 0L,
            installmentFrequency = s.installmentFrequency,
            status = DebtCalculator.statusOf(newRemaining),
            note = s.note.trim(),
            createdAt = base?.createdAt ?: 0L,
            updatedAt = System.currentTimeMillis(),
        )

        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null) }
            val result = if (s.editMode) {
                debtRepository.updateDebt(currentUid, debt)
            } else {
                debtRepository.addDebt(currentUid, debt)
            }
            result
                .onSuccess { _state.update { it.copy(saving = false, saved = true) } }
                .onFailure { message ->
                    _state.update { it.copy(saving = false, error = message) }
                }
        }
    }

    /** Tandai pesan galat sudah tampil (setelah snackbar ditutup). */
    fun onErrorShown() {
        _state.update { it.copy(error = null) }
    }
}

/**
 * Layar tambah/ubah utang: pihak, nominal, jatuh tempo (opsional), catatan,
 * serta bagian cicilan (nominal per cicilan + frekuensi).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtEditScreen(navController: NavHostController, debtId: String) {
    val viewModel: DebtEditViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.error) {
        state.error?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onErrorShown()
        }
    }
    LaunchedEffect(state.saved) {
        if (state.saved) {
            // Tampilkan snackbar singkat, lalu kembali ke layar sebelumnya.
            withTimeoutOrNull(1200L) {
                snackbarHostState.showSnackbar(
                    message = "Utang berhasil disimpan",
                    duration = SnackbarDuration.Indefinite,
                )
            }
            navController.popBackStack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (debtId.isNotBlank()) "Ubah Utang" else "Tambah Utang") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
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

            state.fatalError != null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(
                    message = state.fatalError.orEmpty(),
                    onRetry = if (state.editMode) viewModel::retryLoad else null,
                )
            }

            else -> DebtEditContent(
                state = state,
                onPersonNameChange = viewModel::onPersonNameChange,
                onAmountChange = viewModel::onAmountChange,
                onDueDateChange = viewModel::onDueDateChange,
                onNoteChange = viewModel::onNoteChange,
                onInstallmentEnabledChange = viewModel::onInstallmentEnabledChange,
                onInstallmentAmountChange = viewModel::onInstallmentAmountChange,
                onFrequencyChange = viewModel::onFrequencyChange,
                onSave = viewModel::save,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )
        }
    }
}

/** Isi formulir utang. */
@Composable
private fun DebtEditContent(
    state: DebtEditUiState,
    onPersonNameChange: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onDueDateChange: (LocalDate?) -> Unit,
    onNoteChange: (String) -> Unit,
    onInstallmentEnabledChange: (Boolean) -> Unit,
    onInstallmentAmountChange: (String) -> Unit,
    onFrequencyChange: (Frequency) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val parsedAmount = CurrencyUtils.parseAmount(state.amountText)
    val parsedInstallment = CurrencyUtils.parseAmount(state.installmentAmountText)

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Info: uang masuk dari pinjaman bukan pemasukan biasa.
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.medium,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Penerimaan pinjaman bukan pemasukan biasa — " +
                        "catat sebagai transaksi terpisah bila uang masuk ke akun.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        SectionTitle(title = "Detail Utang")
        TFTextField(
            label = "Nama Pihak",
            value = state.personName,
            onValueChange = onPersonNameChange,
        )
        TFTextField(
            label = "Nominal Utang (Rp)",
            value = state.amountText,
            onValueChange = onAmountChange,
            keyboardType = KeyboardType.Number,
            isError = parsedAmount == null && state.amountText.isNotBlank(),
            supportingText = when {
                parsedAmount != null -> CurrencyUtils.formatRupiah(parsedAmount)
                state.amountText.isNotBlank() -> "Nominal belum valid."
                else -> null
            },
        )

        // Jatuh tempo opsional: kosongkan lewat chip "Tanpa jatuh tempo".
        val dueDate = state.dueDate
        if (dueDate != null) {
            DatePickerField(
                label = "Tanggal Jatuh Tempo",
                value = dueDate,
                onValueChange = onDueDateChange,
            )
        }
        FilterChip(
            selected = dueDate == null,
            onClick = {
                onDueDateChange(
                    if (dueDate == null) DateUtils.today().plusMonths(1) else null,
                )
            },
            label = { Text("Tanpa jatuh tempo") },
        )

        TFTextField(
            label = "Catatan (opsional)",
            value = state.note,
            onValueChange = onNoteChange,
            singleLine = false,
        )

        SectionTitle(title = "Cicilan")
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Bayar dengan cicilan",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = state.installmentEnabled,
                onCheckedChange = onInstallmentEnabledChange,
            )
        }
        if (state.installmentEnabled) {
            TFTextField(
                label = "Nominal per Cicilan (Rp)",
                value = state.installmentAmountText,
                onValueChange = onInstallmentAmountChange,
                keyboardType = KeyboardType.Number,
                isError = parsedInstallment == null && state.installmentAmountText.isNotBlank(),
                supportingText = when {
                    parsedInstallment != null -> CurrencyUtils.formatRupiah(parsedInstallment)
                    state.installmentAmountText.isNotBlank() -> "Nominal belum valid."
                    else -> null
                },
            )
            Text(
                text = "Frekuensi",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                frequencyOptions.forEach { (frequency, label) ->
                    FilterChip(
                        selected = state.installmentFrequency == frequency,
                        onClick = { onFrequencyChange(frequency) },
                        label = { Text(label) },
                    )
                }
            }
        }

        PrimaryButton(
            text = when {
                state.saving -> "Menyimpan…"
                state.editMode -> "Simpan Perubahan"
                else -> "Simpan Utang"
            },
            onClick = onSave,
            enabled = !state.saving,
        )
    }
}
