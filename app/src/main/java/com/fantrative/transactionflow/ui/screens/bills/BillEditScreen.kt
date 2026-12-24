package com.fantrative.transactionflow.ui.screens.bills

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.Bill
import com.fantrative.transactionflow.domain.repository.BillRepository
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.TFTextField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** State UI formulir tambah/ubah tagihan. */
data class BillEditUiState(
    val editMode: Boolean = false,
    val name: String = "",
    val amountText: String = "",
    /** Hari ke-N setiap bulan (1-31). */
    val dueDayText: String = "1",
    /** Ingatkan H-N sebelum jatuh tempo (0-30, default 3). */
    val remindDaysText: String = "3",
    val note: String = "",
    /** Memuat data tagihan lama (mode ubah). */
    val loading: Boolean = false,
    val saving: Boolean = false,
    val message: String? = null,
    val saved: Boolean = false,
)

/**
 * ViewModel formulir tagihan. Mode ubah aktif bila argumen billId tidak kosong;
 * data lama dimuat sekali lalu dipertahankan (periode lunas, akun/kategori
 * pencatatan cepat, dsb. tidak diubah oleh formulir ini).
 */
@HiltViewModel
class BillEditViewModel @Inject constructor(
    private val billRepository: BillRepository,
    private val currentUser: CurrentUser,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val billId: String = savedStateHandle.get<String>(Routes.ARG_BILL_ID).orEmpty()

    private val _state = MutableStateFlow(BillEditUiState())
    val state: StateFlow<BillEditUiState> = _state.asStateFlow()

    /** Salinan tagihan asli saat mode ubah. */
    private var original: Bill? = null

    init {
        val currentUid = currentUser.uid
        if (currentUid == null) {
            _state.update { it.copy(message = "Silakan login terlebih dahulu.") }
        } else if (billId.isNotBlank()) {
            viewModelScope.launch {
                _state.update { it.copy(loading = true) }
                val bill = billRepository.getBills(currentUid).dataOrNull()
                    ?.firstOrNull { it.id == billId }
                if (bill == null) {
                    _state.update {
                        it.copy(loading = false, message = "Tagihan tidak ditemukan.")
                    }
                } else {
                    original = bill
                    _state.update {
                        it.copy(
                            editMode = true,
                            loading = false,
                            name = bill.name,
                            amountText = if (bill.amount > 0) bill.amount.toString() else "",
                            dueDayText = bill.dueDayOfMonth.toString(),
                            remindDaysText = bill.remindDaysBefore.toString(),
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

    fun onDueDayChange(value: String) {
        _state.update { it.copy(dueDayText = value.filter { char -> char.isDigit() }) }
    }

    fun onRemindDaysChange(value: String) {
        _state.update { it.copy(remindDaysText = value.filter { char -> char.isDigit() }) }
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
        val dueDay = current.dueDayText.toIntOrNull()
        val remindDays = current.remindDaysText.toIntOrNull()

        // Validasi dengan early-return agar smart cast non-null bekerja.
        if (name.isEmpty()) {
            _state.update { it.copy(message = "Nama tagihan wajib diisi.") }
            return
        }
        if (amount == null) {
            _state.update { it.copy(message = "Nominal belum valid.") }
            return
        }
        if (dueDay == null || dueDay !in 1..31) {
            _state.update { it.copy(message = "Tanggal jatuh tempo harus 1-31.") }
            return
        }
        if (remindDays == null || remindDays !in 0..30) {
            _state.update { it.copy(message = "Hari pengingat harus 0-30.") }
            return
        }
        // Mode ubah tetapi data lama gagal dimuat: jangan tambah data baru.
        if (billId.isNotBlank() && original == null) {
            _state.update { it.copy(message = "Tagihan tidak ditemukan.") }
            return
        }

        val existing = original
        val bill = Bill(
            id = existing?.id.orEmpty(),
            ownerId = existing?.ownerId ?: uid,
            name = name,
            amount = amount,
            dueDayOfMonth = dueDay,
            remindDaysBefore = remindDays,
            remindOnDueDate = existing?.remindOnDueDate ?: true,
            autoAccountId = existing?.autoAccountId.orEmpty(),
            autoCategoryId = existing?.autoCategoryId.orEmpty(),
            isActive = existing?.isActive ?: true,
            lastPaidPeriod = existing?.lastPaidPeriod.orEmpty(),
            createdAt = existing?.createdAt ?: 0L,
            updatedAt = existing?.updatedAt ?: 0L,
        )
        // Catatan: model Bill belum memiliki kolom catatan, sehingga isian
        // "Catatan (opsional)" hanya membantu pengguna saat mengisi formulir.

        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            val result: AppResult<*> = if (existing == null) {
                billRepository.addBill(uid, bill)
            } else {
                billRepository.updateBill(uid, bill)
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
 * Layar tambah/ubah tagihan: nama, nominal, tanggal jatuh tempo setiap bulan,
 * hari pengingat H-, dan catatan opsional.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillEditScreen(
    navController: NavHostController,
    billId: String,
    viewModel: BillEditViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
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

    // Validasi tampilan (nominal & rentang angka) — VM memvalidasi ulang saat simpan.
    val amount = CurrencyUtils.parseAmount(state.amountText)
    val dueDay = state.dueDayText.toIntOrNull()
    val remindDays = state.remindDaysText.toIntOrNull()
    val formValid = state.name.isNotBlank() && amount != null &&
        dueDay != null && dueDay in 1..31 &&
        remindDays != null && remindDays in 0..30

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(if (state.editMode) "Ubah Tagihan" else "Tambah Tagihan") },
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
                label = "Nama Tagihan",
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

            TFTextField(
                label = "Tanggal Jatuh Tempo Setiap Tanggal",
                value = state.dueDayText,
                onValueChange = viewModel::onDueDayChange,
                keyboardType = KeyboardType.Number,
                isError = state.dueDayText.isNotBlank() && (dueDay == null || dueDay !in 1..31),
                supportingText = "Isi angka 1-31 (otomatis disesuaikan bila bulan lebih pendek).",
            )

            TFTextField(
                label = "Ingatkan H-",
                value = state.remindDaysText,
                onValueChange = viewModel::onRemindDaysChange,
                keyboardType = KeyboardType.Number,
                isError = state.remindDaysText.isNotBlank() &&
                    (remindDays == null || remindDays !in 0..30),
                supportingText = "Isi angka 0-30 (berapa hari sebelum jatuh tempo).",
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
