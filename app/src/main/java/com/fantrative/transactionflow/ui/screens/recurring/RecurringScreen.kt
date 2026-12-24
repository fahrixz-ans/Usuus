package com.fantrative.transactionflow.ui.screens.recurring

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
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
import com.fantrative.transactionflow.domain.model.Frequency
import com.fantrative.transactionflow.domain.model.RecurringTransaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.repository.RecurringTransactionRepository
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

/** State UI layar daftar transaksi berulang. */
data class RecurringUiState(
    val loggedIn: Boolean = true,
    val loading: Boolean = true,
    val items: List<RecurringTransaction> = emptyList(),
    val message: String? = null,
)

/**
 * ViewModel layar Transaksi Berulang: daftar template transaksi reaktif.
 * Template baru menjadi transaksi nyata HANYA melalui realizeRecurring
 * setelah konfirmasi pengguna; skipOnce melompati satu siklus.
 */
@HiltViewModel
class RecurringViewModel @Inject constructor(
    private val recurringRepository: RecurringTransactionRepository,
    private val currentUser: CurrentUser,
) : ViewModel() {

    private val uid: String? = currentUser.uid

    /** null = emisi pertama belum diterima (masih memuat). */
    private val itemsFlow: Flow<List<RecurringTransaction>?> =
        if (uid == null) flowOf(emptyList())
        else kotlinx.coroutines.flow.flow {
            emit(null)
                emitAll(
                recurringRepository.observeRecurring(uid).map { items ->
                    // Yang menunggu konfirmasi (jatuh tempo) diurutkan paling depan.
                    val today = DateUtils.today()
                    items.sortedWith(
                        compareBy(
                            { it.nextRunDate.isAfter(today) },
                            { it.nextRunDate },
                        ),
                    )
                }
            )
        }

    private val _message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<RecurringUiState> = combine(
        itemsFlow,
        _message,
    ) { items, message ->
        RecurringUiState(
            loggedIn = uid != null,
            loading = items == null,
            items = items.orEmpty(),
            message = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RecurringUiState(loggedIn = uid != null),
    )

    /** Realisasikan template menjadi transaksi nyata (saldo diperbarui). */
    fun realize(item: RecurringTransaction) {
        val uid = currentUser.uid ?: return
        viewModelScope.launch {
            val result = recurringRepository.realizeRecurring(uid, item.id)
            _message.value = when (result) {
                is AppResult.Success<*> -> "Transaksi \"${item.name}\" dicatat."
                is AppResult.Failure -> result.message
            }
        }
    }

    /** Lewati satu siklus: jadwal berikutnya dimajukan tanpa transaksi. */
    fun skipOnce(item: RecurringTransaction) {
        val uid = currentUser.uid ?: return
        viewModelScope.launch {
            val result = recurringRepository.skipOnce(uid, item.id)
            _message.value = when (result) {
                is AppResult.Success<*> -> "Satu jadwal \"${item.name}\" dilewati."
                is AppResult.Failure -> result.message
            }
        }
    }

    fun delete(item: RecurringTransaction) {
        val uid = currentUser.uid ?: return
        viewModelScope.launch {
            val result = recurringRepository.deleteRecurring(uid, item.id)
            _message.value = when (result) {
                is AppResult.Success<*> -> "Transaksi berulang dihapus."
                is AppResult.Failure -> result.message
            }
        }
    }

    fun onMessageShown() {
        _message.value = null
    }
}

/**
 * Layar Transaksi Berulang: daftar template terjadwal. Setiap template yang
 * jatuh tempo menampilkan badge "Menunggu konfirmasi" dengan aksi catat
 * sekarang (realisasi) atau lewati — saldo hanya berubah setelah konfirmasi.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringScreen(
    navController: NavHostController,
    viewModel: RecurringViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val today = remember { DateUtils.today() }

    var realizeTarget by remember { mutableStateOf<RecurringTransaction?>(null) }
    var deleteTarget by remember { mutableStateOf<RecurringTransaction?>(null) }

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
                title = { Text("Transaksi Berulang") },
                actions = {
                    IconButton(
                        onClick = {
                            navController.navigate(Routes.recurringEdit()) { launchSingleTop = true }
                        },
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Tambah Transaksi Berulang")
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

            uiState.items.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = "Belum Ada Transaksi Berulang",
                    subtitle = "Buat transaksi berulang untuk gaji, sewa, atau pengeluaran " +
                        "rutin lainnya — cukup konfirmasi setiap jadwalnya.",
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
                item(key = "info") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Transaksi berulang hanya menjadi transaksi nyata " +
                                "setelah kamu mengonfirmasi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(uiState.items, key = { it.id }) { item ->
                    RecurringItem(
                        item = item,
                        today = today,
                        onClick = {
                            navController.navigate(Routes.recurringEdit(item.id)) {
                                launchSingleTop = true
                            }
                        },
                        onRealize = { realizeTarget = item },
                        onSkip = { viewModel.skipOnce(item) },
                        onDelete = { deleteTarget = item },
                    )
                }
            }
        }
    }

    // Konfirmasi realisasi: transaksi nyata dibuat dan saldo diperbarui.
    realizeTarget?.let { item ->
        ConfirmDialog(
            title = "Realisasikan Transaksi?",
            message = "Transaksi ${item.name} sebesar " +
                "${CurrencyUtils.formatRupiah(item.amount)} akan dicatat dan saldo diperbarui.",
            confirmLabel = "Catat",
            onConfirm = {
                viewModel.realize(item)
                realizeTarget = null
            },
            onDismiss = { realizeTarget = null },
        )
    }

    deleteTarget?.let { item ->
        ConfirmDialog(
            title = "Hapus Transaksi Berulang?",
            message = "Transaksi berulang \"${item.name}\" akan dihapus permanen. " +
                "Riwayat transaksi yang sudah dicatat tidak berubah.",
            onConfirm = {
                viewModel.delete(item)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

/** Kartu satu transaksi berulang dengan aksi konfirmasi saat jatuh tempo. */
@Composable
private fun RecurringItem(
    item: RecurringTransaction,
    today: LocalDate,
    onClick: () -> Unit,
    onRealize: () -> Unit,
    onSkip: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Jatuh tempo hari ini atau terlewat → menunggu konfirmasi pengguna.
    val pending = item.isActive && !item.nextRunDate.isAfter(today)

    TFCard(
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            FrequencyChip(frequency = item.frequency)
        }
        AmountText(
            amount = item.amount,
            isIncome = when (item.type) {
                TransactionType.INCOME -> true
                TransactionType.EXPENSE -> false
                TransactionType.TRANSFER -> null
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TypeChip(type = item.type)
            Text(
                text = "Jadwal berikutnya: ${DateUtils.formatForDisplay(item.nextRunDate)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (pending) {
            AmberBadge(label = "Menunggu konfirmasi")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    text = "Catat Sekarang",
                    onClick = onRealize,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = "Lewati",
                    onClick = onSkip,
                    modifier = Modifier.weight(1f),
                )
            }
        }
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

/** Chip frekuensi: Harian / Mingguan / Bulanan. */
@Composable
private fun FrequencyChip(frequency: Frequency) {
    val label = when (frequency) {
        Frequency.DAILY -> "Harian"
        Frequency.WEEKLY -> "Mingguan"
        Frequency.MONTHLY -> "Bulanan"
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

/** Chip jenis transaksi: Pengeluaran / Pemasukan / Transfer. */
@Composable
private fun TypeChip(type: TransactionType) {
    val label = when (type) {
        TransactionType.EXPENSE -> "Pengeluaran"
        TransactionType.INCOME -> "Pemasukan"
        TransactionType.TRANSFER -> "Transfer"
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

/** Badge peringatan amber (menunggu konfirmasi). */
@Composable
private fun AmberBadge(label: String) {
    Surface(
        color = WarningAmber.copy(alpha = 0.14f),
        shape = CircleShape,
    ) {
        Text(
            text = label,
            color = WarningAmber,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
        )
    }
}
