package com.fantrative.transactionflow.ui.screens.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.InputValidator
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.AccountType
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.components.TFTextField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AccountEditUiState(
    val editMode: Boolean = false,
    val name: String = "",
    val type: AccountType = AccountType.OTHER,
    val thresholdText: String = "",
    val saving: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false,
)

@HiltViewModel
class AccountEditViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val currentUser: CurrentUser,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountEditUiState())
    val uiState = _uiState.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    private var editing: Account? = null

    init {
        // editId diteruskan dari route; jika kosong berarti akun baru.
    }

    fun load(accountId: String) {
        if (accountId.isBlank() || editing != null) return
        val uid = currentUser.uid ?: run {
            _uiState.value = _uiState.value.copy(error = "Silakan login terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            val accounts = accountRepository.getAccounts(uid).dataOrNull().orEmpty()
            val account = accounts.firstOrNull { it.id == accountId } ?: run {
                _uiState.value = _uiState.value.copy(error = "Akun tidak ditemukan.")
                return@launch
            }
            editing = account
            _uiState.value = AccountEditUiState(
                editMode = true,
                name = account.name,
                type = account.type,
                thresholdText = if (account.lowBalanceThreshold > 0) {
                    account.lowBalanceThreshold.toString()
                } else {
                    ""
                },
            )
        }
    }

    fun onNameChange(value: String) {
        _uiState.value = _uiState.value.copy(name = value)
    }

    fun onTypeChange(value: AccountType) {
        _uiState.value = _uiState.value.copy(type = value)
    }

    fun onThresholdChange(value: String) {
        _uiState.value = _uiState.value.copy(thresholdText = value.filter { it.isDigit() })
    }

    fun save() {
        val uid = currentUser.uid ?: return
        val state = _uiState.value
        if (!InputValidator.isValidName(state.name)) {
            _uiState.value = state.copy(error = "Nama akun wajib diisi (maks. 60 karakter).")
            return
        }
        val threshold = CurrencyUtils.parseAmount(state.thresholdText) ?: 0L
        _uiState.value = state.copy(saving = true, error = null)
        viewModelScope.launch {
            val result = if (state.editMode) {
                val editing = editing
                if (editing == null) {
                    AppResult.failure("Akun tidak ditemukan.")
                } else {
                    accountRepository.updateAccount(
                        uid,
                        editing.copy(
                            name = state.name.trim(),
                            type = state.type,
                            lowBalanceThreshold = threshold,
                        ),
                    )
                }
            } else {
                accountRepository.addAccount(uid, state.name.trim(), state.type, threshold)
                    .let { Unit }
            }
            when (result) {
                is AppResult.Success<*> -> _uiState.value = _uiState.value.copy(
                    saving = false, saved = true,
                )
                is AppResult.Failure -> _uiState.value = _uiState.value.copy(
                    saving = false, error = result.message,
                )
            }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }
}

/** Form tambah/ubah akun. Akun baru selalu dimulai dari saldo Rp0. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountEditScreen(navController: NavHostController, accountId: String) {
    val viewModel: AccountEditViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(accountId) { viewModel.load(accountId) }
    LaunchedEffect(state.saved) {
        if (state.saved) navController.popBackStack()
    }
    LaunchedEffect(state.error) {
        state.error?.let { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(if (state.editMode) "Ubah Akun" else "Tambah Akun") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!state.editMode) {
                Text(
                    "Akun baru dimulai dari saldo Rp0. Saldo akan terisi dari transaksi nyata " +
                        "yang kamu catat.",
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TFCard {
                TFTextField(
                    label = "Nama Akun",
                    value = state.name,
                    onValueChange = viewModel::onNameChange,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Jenis Akun",
                        style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
                    )
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        accountTypeOptions.take(3).forEach { option ->
                            TypeChip(option, state.type, viewModel::onTypeChange)
                        }
                    }
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        accountTypeOptions.drop(3).forEach { option ->
                            TypeChip(option, state.type, viewModel::onTypeChange)
                        }
                    }
                }
                TFTextField(
                    label = "Batas Peringatan Saldo Rendah (Rp, opsional)",
                    value = state.thresholdText,
                    onValueChange = viewModel::onThresholdChange,
                    keyboardType = KeyboardType.Number,
                    supportingText = "Kosongkan untuk mematikan peringatan saldo rendah.",
                )
            }
            PrimaryButton(
                text = if (state.editMode) "Simpan Perubahan" else "Tambah Akun",
                onClick = viewModel::save,
                enabled = !state.saving,
            )
        }
    }
}

private val accountTypeOptions = listOf(
    AccountType.BANK to "Rekening Bank",
    AccountType.E_WALLET to "E-Wallet",
    AccountType.SAVINGS to "Tabungan",
    AccountType.CASH to "Uang Tunai",
    AccountType.OTHER to "Lainnya",
)

@Composable
private fun TypeChip(
    option: Pair<AccountType, String>,
    selected: AccountType,
    onSelect: (AccountType) -> Unit,
) {
    androidx.compose.material3.FilterChip(
        selected = selected == option.first,
        onClick = { onSelect(option.first) },
        label = { Text(option.second) },
    )
}
