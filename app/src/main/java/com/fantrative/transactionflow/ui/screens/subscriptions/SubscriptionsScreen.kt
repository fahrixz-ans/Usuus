package com.fantrative.transactionflow.ui.screens.subscriptions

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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Surface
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
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.BillingCycle
import com.fantrative.transactionflow.domain.model.Subscription
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.SubscriptionRepository
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.AmountText
import com.fantrative.transactionflow.ui.components.ConfirmDialog
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.LoadingListSkeleton
import com.fantrative.transactionflow.ui.components.SecondaryButton
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.theme.NeutralBlueGray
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

/** State UI layar daftar langganan. */
data class SubscriptionsUiState(
    val loggedIn: Boolean = true,
    val loading: Boolean = true,
    val subscriptions: List<Subscription> = emptyList(),
    /** Akun aktif — pilihan akun saat mencatat pembayaran. */
    val accounts: List<Account> = emptyList(),
    val message: String? = null,
) {
    /**
     * Estimasi biaya bulanan seluruh langganan aktif:
     * bulanan dihitung penuh, mingguan ×4, tahunan ÷12.
     */
    val activeMonthlyTotal: Long
        get() = subscriptions
            .filter { it.isActive }
            .sumOf { subscription ->
                when (subscription.cycle) {
                    BillingCycle.MONTHLY -> subscription.amount
                    BillingCycle.WEEKLY -> subscription.amount * 4
                    BillingCycle.YEARLY -> subscription.amount / 12
                }
            }
}

/**
 * ViewModel layar Langganan: daftar langganan reaktif, ringkasan biaya bulanan,
 * catat pembayaran (transaksi pengeluaran nyata), lewati perpanjangan, dan hapus.
 */
@HiltViewModel
class SubscriptionsViewModel @Inject constructor(
    private val subscriptionRepository: SubscriptionRepository,
    accountRepository: AccountRepository,
    private val currentUser: CurrentUser,
) : ViewModel() {

    private val uid: String? = currentUser.uid

    /** null = emisi pertama belum diterima (masih memuat). */
    private val subscriptionsFlow: Flow<List<Subscription>?> =
        if (uid == null) flowOf(emptyList())
        else kotlinx.coroutines.flow.flow {
            emit(null)
                emitAll(
                subscriptionRepository.observeSubscriptions(uid).map { subscriptions ->
                    // Aktif dulu, lalu tanggal tagihan terdekat.
                    subscriptions.sortedWith(
                        compareBy({ !it.isActive }, { it.nextBillingDate }),
                    )
                }
            )
        }

    private val accountsFlow: Flow<List<Account>> =
        if (uid == null) flowOf(emptyList())
        else accountRepository.observeAccounts(uid).map { list ->
            list.filter { it.isActive }
        }

    private val _message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SubscriptionsUiState> = combine(
        subscriptionsFlow,
        accountsFlow,
        _message,
    ) { subscriptions, accounts, message ->
        SubscriptionsUiState(
            loggedIn = uid != null,
            loading = subscriptions == null,
            subscriptions = subscriptions.orEmpty(),
            accounts = accounts,
            message = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SubscriptionsUiState(loggedIn = uid != null),
    )

    /** Catat pembayaran langganan sebagai pengeluaran nyata dari [accountId]. */
    fun recordPayment(subscription: Subscription, accountId: String) {
        val uid = currentUser.uid ?: return
        viewModelScope.launch {
            val result = subscriptionRepository.recordPayment(uid, subscription, accountId)
            _message.value = when (result) {
                is AppResult.Success<*> -> "Pembayaran \"${subscription.name}\" dicatat."
                is AppResult.Failure -> result.message
            }
        }
    }

    /** Lewati perpanjangan ini: tanggal tagihan berikutnya dimajukan. */
    fun advanceBilling(subscription: Subscription) {
        val uid = currentUser.uid ?: return
        viewModelScope.launch {
            val result = subscriptionRepository.advanceBilling(uid, subscription.id)
            _message.value = when (result) {
                is AppResult.Success<*> -> "Perpanjangan \"${subscription.name}\" dilewati."
                is AppResult.Failure -> result.message
            }
        }
    }

    fun deleteSubscription(subscriptionId: String) {
        val uid = currentUser.uid ?: return
        viewModelScope.launch {
            val result = subscriptionRepository.deleteSubscription(uid, subscriptionId)
            _message.value = when (result) {
                is AppResult.Success<*> -> "Langganan dihapus."
                is AppResult.Failure -> result.message
            }
        }
    }

    fun onMessageShown() {
        _message.value = null
    }
}

/**
 * Layar Langganan: ringkasan total biaya bulanan dan daftar langganan dengan
 * aksi catat pembayaran, lewati perpanjangan, dan hapus.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsScreen(
    navController: NavHostController,
    viewModel: SubscriptionsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val today = remember { DateUtils.today() }

    var payTarget by remember { mutableStateOf<Subscription?>(null) }
    var deleteTarget by remember { mutableStateOf<Subscription?>(null) }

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
                title = { Text("Langganan") },
                actions = {
                    IconButton(
                        onClick = {
                            navController.navigate(Routes.subscriptionEdit()) { launchSingleTop = true }
                        },
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Tambah Langganan")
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

            uiState.subscriptions.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = "Belum Ada Langganan",
                    subtitle = "Catat langganan berulang seperti streaming atau internet " +
                        "agar biaya per bulan selalu terpantau.",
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
                item(key = "summary") {
                    TFCard {
                        Text(
                            text = "Total langganan aktif: " +
                                "${CurrencyUtils.formatRupiah(uiState.activeMonthlyTotal)} / bulan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Perkiraan gabungan langganan aktif " +
                                "(mingguan ×4, tahunan ÷12).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(uiState.subscriptions, key = { it.id }) { subscription ->
                    SubscriptionItem(
                        subscription = subscription,
                        today = today,
                        onClick = {
                            navController.navigate(Routes.subscriptionEdit(subscription.id)) {
                                launchSingleTop = true
                            }
                        },
                        onRecordPayment = { payTarget = subscription },
                        onSkip = { viewModel.advanceBilling(subscription) },
                        onDelete = { deleteTarget = subscription },
                    )
                }
            }
        }
    }

    // Dialog catat pembayaran: pilih akun sumber dana.
    payTarget?.let { subscription ->
        RecordPaymentDialog(
            subscription = subscription,
            accounts = uiState.accounts,
            onConfirm = { accountId ->
                viewModel.recordPayment(subscription, accountId)
                payTarget = null
            },
            onDismiss = { payTarget = null },
        )
    }

    deleteTarget?.let { subscription ->
        ConfirmDialog(
            title = "Hapus Langganan?",
            message = "Langganan \"${subscription.name}\" akan dihapus permanen.",
            onConfirm = {
                viewModel.deleteSubscription(subscription.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

/** Kartu satu langganan: siklus, tanggal tagih berikutnya, dan aksi cepat. */
@Composable
private fun SubscriptionItem(
    subscription: Subscription,
    today: LocalDate,
    onClick: () -> Unit,
    onRecordPayment: () -> Unit,
    onSkip: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val daysUntilBilling = DateUtils.daysBetween(today, subscription.nextBillingDate)
    val dueSoon = subscription.isActive &&
        daysUntilBilling >= 0 &&
        daysUntilBilling <= subscription.remindDaysBefore

    TFCard(
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = subscription.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            CycleChip(cycle = subscription.cycle)
        }
        AmountText(amount = subscription.amount, isIncome = false)
        Text(
            text = "Berikutnya: ${DateUtils.formatForDisplay(subscription.nextBillingDate)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (dueSoon) {
            Text(
                text = "Segera diperpanjang",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = WarningAmber,
            )
        }
        SecondaryButton(text = "Catat Pembayaran", onClick = onRecordPayment)
        SecondaryButton(text = "Lewati Perpanjangan Ini", onClick = onSkip)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDelete) {
                Text("Hapus", color = MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}

/** Chip siklus tagihan: Mingguan / Bulanan / Tahunan. */
@Composable
private fun CycleChip(cycle: BillingCycle) {
    val label = when (cycle) {
        BillingCycle.WEEKLY -> "Mingguan"
        BillingCycle.MONTHLY -> "Bulanan"
        BillingCycle.YEARLY -> "Tahunan"
    }
    Surface(
        color = NeutralBlueGray.copy(alpha = 0.14f),
        shape = CircleShape,
    ) {
        Text(
            text = label,
            color = NeutralBlueGray,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/** Dialog catat pembayaran langganan dari akun terpilih. */
@Composable
private fun RecordPaymentDialog(
    subscription: Subscription,
    accounts: List<Account>,
    onConfirm: (accountId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedAccountId by remember(subscription.id) {
        mutableStateOf(accounts.firstOrNull()?.id.orEmpty())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Pembayaran") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Catat pembayaran \"${subscription.name}\" sebesar " +
                        "${CurrencyUtils.formatRupiah(subscription.amount)} " +
                        "sebagai pengeluaran nyata?",
                )
                TFDropdown(
                    label = "Akun",
                    options = accounts,
                    selectedId = selectedAccountId,
                    optionId = { it.id },
                    optionLabel = { it.name },
                    onSelect = { selectedAccountId = it.id },
                    emptyText = "Belum ada akun aktif",
                )
                Text(
                    text = "Tanggal tagihan berikutnya otomatis dimajukan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selectedAccountId) },
                enabled = selectedAccountId.isNotBlank(),
            ) { Text("Catat") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
        shape = MaterialTheme.shapes.large,
    )
}

/** Dropdown pilihan generik (akun) bergaya kolom teks outline. */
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
