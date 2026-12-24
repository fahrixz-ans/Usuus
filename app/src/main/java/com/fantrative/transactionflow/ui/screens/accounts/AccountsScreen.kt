package com.fantrative.transactionflow.ui.screens.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.AccountType
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.icon
import com.fantrative.transactionflow.ui.components.AmountText
import com.fantrative.transactionflow.ui.components.ConfirmDialog
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.LoadingListSkeleton
import com.fantrative.transactionflow.ui.components.StatusChip
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.components.TFTextField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AccountsUiState(
    val accounts: List<Account> = emptyList(),
    val hideBalance: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val settingsRepository: SettingsRepository,
    private val currentUser: CurrentUser,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountsUiState())
    val uiState = _uiState.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    init {
        val uid = currentUser.uid
        if (uid == null) {
            _uiState.value = _uiState.value.copy(
                loading = false, error = "Silakan login terlebih dahulu."
            )
        } else {
            viewModelScope.launch {
                accountRepository.observeAccounts(uid).collect { accounts ->
                    _uiState.value = _uiState.value.copy(
                        accounts = accounts,
                        loading = false,
                        error = null,
                    )
                }
            }
            viewModelScope.launch {
                settingsRepository.settings.collect { s ->
                    _uiState.value = _uiState.value.copy(hideBalance = s.hideBalance)
                }
            }
        }
    }

    fun setAccountActive(account: Account, active: Boolean) {
        val uid = currentUser.uid ?: return
        viewModelScope.launch {
            accountRepository.setAccountActive(uid, account.id, active)
        }
    }

    /** Rekonsiliasi: sesuaikan saldo akun dengan uang nyata. */
    fun reconcile(account: Account, newBalance: Long) {
        val uid = currentUser.uid ?: return
        viewModelScope.launch {
            when (val r = transactionRepository.recordAdjustment(uid, account.id, newBalance, "Rekonsiliasi manual")) {
                is AppResult.Success<*> -> _message.value = "Saldo ${account.name} disesuaikan."
                is AppResult.Failure -> _message.value = r.message
            }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }
}

/** Halaman Manajemen Akun: daftar akun, nonaktifkan, dan rekonsiliasi saldo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(navController: NavHostController) {
    val viewModel: AccountsViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsState()
    var reconcileTarget by remember { mutableStateOf<Account?>(null) }
    var deactivateTarget by remember { mutableStateOf<Account?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Manajemen Akun") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    IconButton(onClick = { navController.navigate(Routes.accountEdit()) }) {
                        Icon(Icons.Filled.Add, contentDescription = "Tambah Akun")
                    }
                },
                windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            )
        },
    ) { padding ->
        when {
            state.loading -> Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) { LoadingListSkeleton() }

            state.error != null -> Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) { ErrorState(state.error ?: "") }

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        "Dua akun pertama (Saldo & Cash) dibuat otomatis dengan saldo awal Rp0. " +
                            "Ketuk akun untuk mengubah, menonaktifkan, atau merekonsiliasi saldo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.accounts.isEmpty()) {
                    item { EmptyState("Belum ada akun", "Tambahkan akun pertamamu.") }
                }
                items(state.accounts.size) { index ->
                    val account = state.accounts[index]
                    AccountItem(
                        account = account,
                        hidden = state.hideBalance,
                        onClick = { navController.navigate(Routes.accountEdit(account.id)) },
                        onReconcile = { reconcileTarget = account },
                        onToggleActive = { deactivateTarget = account },
                    )
                }
            }
        }
    }

    reconcileTarget?.let { account ->
        ReconcileDialog(
            account = account,
            onDismiss = { reconcileTarget = null },
            onConfirm = { newBalance ->
                viewModel.reconcile(account, newBalance)
                reconcileTarget = null
            },
        )
    }
    deactivateTarget?.let { account ->
        ConfirmDialog(
            title = if (account.isActive) "Nonaktifkan Akun?" else "Aktifkan Akun?",
            message = "Akun \"${account.name}\" " +
                if (account.isActive) {
                    "akan disembunyikan dari transaksi baru; riwayat tetap utuh."
                } else {
                    "akan dapat dipakai kembali."
                },
            confirmLabel = if (account.isActive) "Nonaktifkan" else "Aktifkan",
            onConfirm = {
                viewModel.setAccountActive(account, !account.isActive)
                deactivateTarget = null
            },
            onDismiss = { deactivateTarget = null },
        )
    }
}

@Composable
private fun AccountItem(
    account: Account,
    hidden: Boolean,
    onClick: () -> Unit,
    onReconcile: () -> Unit,
    onToggleActive: () -> Unit,
) {
    Box(Modifier.clickable(onClick = onClick)) {
        TFCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                    shape = CircleShape,
                ) {
                    Icon(
                        imageVector = account.type.icon(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(22.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            account.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (!account.isActive) {
                            Spacer(Modifier.width(8.dp))
                            StatusChip("Nonaktif", positive = false)
                        }
                    }
                    Text(
                        accountTypeName(account.type),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AmountText(
                    amount = account.balanceCurrent,
                    isIncome = null,
                    hidden = hidden,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onReconcile) {
                    Icon(
                        Icons.Filled.Balance,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Rekonsiliasi")
                }
                TextButton(onClick = onToggleActive) {
                    Text(if (account.isActive) "Nonaktifkan" else "Aktifkan")
                }
            }
        }
    }
}

@Composable
private fun ReconcileDialog(
    account: Account,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    var text by remember { mutableStateOf(account.balanceCurrent.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rekonsiliasi Saldo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Sesuaikan saldo akun \"${account.name}\" dengan uang sesungguhnya. " +
                        "Selisihnya akan dicatat sebagai transaksi penyesuaian.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                TFTextField(
                    label = "Saldo sebenarnya (Rp)",
                    value = text,
                    onValueChange = { t -> text = t.filter { it.isDigit() } },
                    keyboardType = KeyboardType.Number,
                )
                Text(
                    "Saldo saat ini: ${CurrencyUtils.formatRupiah(account.balanceCurrent)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { CurrencyUtils.parseAmount(text)?.let(onConfirm) }
            ) { Text("Sesuaikan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

fun accountTypeName(type: AccountType): String = when (type) {
    AccountType.BALANCE -> "Saldo utama"
    AccountType.CASH -> "Uang tunai"
    AccountType.BANK -> "Rekening bank"
    AccountType.E_WALLET -> "E-wallet"
    AccountType.SAVINGS -> "Tabungan"
    AccountType.OTHER -> "Lainnya"
}
