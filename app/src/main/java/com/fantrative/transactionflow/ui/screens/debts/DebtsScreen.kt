package com.fantrative.transactionflow.ui.screens.debts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.engine.DebtCalculator
import com.fantrative.transactionflow.domain.model.Debt
import com.fantrative.transactionflow.domain.model.DebtStatus
import com.fantrative.transactionflow.domain.model.Receivable
import com.fantrative.transactionflow.domain.model.ReceivableStatus
import com.fantrative.transactionflow.domain.repository.DebtRepository
import com.fantrative.transactionflow.domain.repository.ReceivableRepository
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.AmountText
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.LoadingListSkeleton
import com.fantrative.transactionflow.ui.components.StatusChip
import com.fantrative.transactionflow.ui.components.TFCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Urutan tampil: aktif lebih dulu, lalu jatuh tempo terdekat, lalu nama. */
private val debtComparator = compareBy<Debt>(
    { it.status == DebtStatus.PAID },
    { it.dueDate ?: LocalDate.MAX },
    { it.personName.lowercase() },
)

private val receivableComparator = compareBy<Receivable>(
    { it.status == ReceivableStatus.PAID },
    { it.dueDate ?: LocalDate.MAX },
    { it.personName.lowercase() },
)

/** Status UI layar daftar utang & piutang. */
data class DebtsUiState(
    val loading: Boolean = true,
    /** Non-null hanya bila belum login (kondisi fatal). */
    val error: String? = null,
    val debts: List<Debt> = emptyList(),
    val receivables: List<Receivable> = emptyList(),
    val totalDebtRemaining: Long = 0L,
    val totalReceivableRemaining: Long = 0L,
)

/**
 * ViewModel daftar utang & piutang: menggabungkan dua alur Firestore secara
 * live sehingga perubahan (tambah, bayar, hapus) langsung tercermin di daftar.
 */
@HiltViewModel
class DebtsViewModel @Inject constructor(
    debtRepository: DebtRepository,
    receivableRepository: ReceivableRepository,
    currentUser: CurrentUser,
) : ViewModel() {

    private val _state = MutableStateFlow(DebtsUiState())
    val state: StateFlow<DebtsUiState> = _state.asStateFlow()

    init {
        val uid = currentUser.uid
        if (uid == null) {
            _state.update { it.copy(loading = false, error = "Silakan login terlebih dahulu.") }
        } else {
            viewModelScope.launch {
                combine(
                    debtRepository.observeDebts(uid),
                    receivableRepository.observeReceivables(uid),
                ) { debts, receivables -> debts to receivables }
                    .collect { (debts, receivables) ->
                        _state.update {
                            it.copy(
                                loading = false,
                                debts = debts.sortedWith(debtComparator),
                                receivables = receivables.sortedWith(receivableComparator),
                                totalDebtRemaining = DebtCalculator.totalOutstandingDebt(debts),
                                totalReceivableRemaining = receivables
                                    .filter { r -> r.status == ReceivableStatus.ACTIVE }
                                    .sumOf { r -> r.amountRemaining },
                            )
                        }
                    }
            }
        }
    }
}

/**
 * Layar Utang & Piutang: dua tab (Utang Saya / Piutang Saya) dengan ringkasan
 * total tersisa, daftar per pihak, dan tombol tambah sesuai tab aktif.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtsScreen(navController: NavHostController) {
    val viewModel: DebtsViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
            title = { Text("Utang & Piutang") },
            actions = {
                IconButton(
                    onClick = {
                        if (selectedTab == 0) {
                            navController.navigate(Routes.debtEdit()) { launchSingleTop = true }
                        } else {
                            navController.navigate(Routes.receivableEdit()) { launchSingleTop = true }
                        }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = if (selectedTab == 0) "Tambah Utang" else "Tambah Piutang",
                    )
                }
            },
            // Inset status bar sudah dikonsumsi scaffold utama.
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Utang Saya") },
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Piutang Saya") },
            )
        }

        when {
            state.error != null -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(message = state.error.orEmpty())
            }

            state.loading -> LoadingListSkeleton(itemCount = 6)

            selectedTab == 0 -> DebtListContent(
                debts = state.debts,
                totalRemaining = state.totalDebtRemaining,
                onOpen = { debtId ->
                    navController.navigate(Routes.debtDetail(debtId)) { launchSingleTop = true }
                },
            )

            else -> ReceivableListContent(
                receivables = state.receivables,
                totalRemaining = state.totalReceivableRemaining,
                onOpen = { receivableId ->
                    navController.navigate(Routes.receivableDetail(receivableId)) {
                        launchSingleTop = true
                    }
                },
            )
        }
    }
}

/** Daftar utang dengan baris total tersisa di paling atas. */
@Composable
private fun DebtListContent(
    debts: List<Debt>,
    totalRemaining: Long,
    onOpen: (String) -> Unit,
) {
    if (debts.isEmpty()) {
        EmptyState(
            title = "Belum Ada Utang",
            subtitle = "Catat utang Anda untuk memantau sisa pembayaran dan jatuh temponya",
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "total_utang") {
            SummaryRow(label = "Total utang tersisa:", amount = totalRemaining, isIncome = false)
        }
        items(debts, key = { it.id }) { debt ->
            DebtItem(debt = debt, onClick = { onOpen(debt.id) })
        }
    }
}

/** Daftar piutang dengan baris total piutang di paling atas. */
@Composable
private fun ReceivableListContent(
    receivables: List<Receivable>,
    totalRemaining: Long,
    onOpen: (String) -> Unit,
) {
    if (receivables.isEmpty()) {
        EmptyState(
            title = "Belum Ada Piutang",
            subtitle = "Catat uang yang Anda pinjamkan untuk memantau penerimaannya",
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "total_piutang") {
            SummaryRow(label = "Total piutang:", amount = totalRemaining, isIncome = true)
        }
        items(receivables, key = { it.id }) { receivable ->
            ReceivableItem(receivable = receivable, onClick = { onOpen(receivable.id) })
        }
    }
}

/** Baris ringkasan total (nominal berwarna semantik). */
@Composable
private fun SummaryRow(
    label: String,
    amount: Long,
    isIncome: Boolean,
) {
    TFCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            AmountText(amount = amount, isIncome = isIncome)
        }
    }
}

/** Item satu utang: pihak, sisa, jatuh tempo, dan status. */
@Composable
private fun DebtItem(
    debt: Debt,
    onClick: () -> Unit,
) {
    TFCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = debt.personName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    StatusChip(
                        label = if (debt.status == DebtStatus.PAID) "Lunas" else "Aktif",
                        positive = debt.status == DebtStatus.PAID,
                    )
                }
                Text(
                    text = debt.dueDate
                        ?.let { "Jatuh tempo ${DateUtils.formatForDisplay(it)}" }
                        ?: "Tanpa jatuh tempo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AmountText(amount = debt.amountRemaining, isIncome = false)
        }
    }
}

/** Item satu piutang: pihak, sisa, jatuh tempo, dan status. */
@Composable
private fun ReceivableItem(
    receivable: Receivable,
    onClick: () -> Unit,
) {
    TFCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = receivable.personName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    StatusChip(
                        label = if (receivable.status == ReceivableStatus.PAID) "Lunas" else "Aktif",
                        positive = receivable.status == ReceivableStatus.PAID,
                    )
                }
                Text(
                    text = receivable.dueDate
                        ?.let { "Jatuh tempo ${DateUtils.formatForDisplay(it)}" }
                        ?: "Tanpa jatuh tempo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AmountText(amount = receivable.amountRemaining, isIncome = true)
        }
    }
}
