package com.fantrative.transactionflow.ui.screens.budget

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.domain.model.Budget
import com.fantrative.transactionflow.domain.model.BudgetPeriod
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.BudgetProgressBar
import com.fantrative.transactionflow.ui.components.ConfirmDialog
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.LoadingListSkeleton
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.theme.ExpenseRedLight

/**
 * Layar daftar anggaran: progres pengeluaran tiap anggaran (harian/mingguan/
 * bulanan), buka form ubah dengan mengetuk kartu, dan hapus lewat ikon tong.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetScreen(
    navController: NavHostController,
    viewModel: BudgetViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var deleteTarget by remember { mutableStateOf<Budget?>(null) }

    LaunchedEffect(uiState.message) {
        uiState.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onMessageShown()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Anggaran") },
                actions = {
                    IconButton(onClick = {
                        navController.navigate(Routes.budgetEdit()) { launchSingleTop = true }
                    }) {
                        Icon(Icons.Filled.Add, contentDescription = "Tambah Anggaran")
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
                    .padding(padding)
                    .padding(top = 8.dp),
            ) {
                LoadingListSkeleton(itemCount = 4)
            }

            errorMessage != null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(
                    message = errorMessage,
                    onRetry = viewModel::loadMonthTransactions,
                )
            }

            uiState.items.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = "Belum ada anggaran",
                    subtitle = "Buat anggaran agar pengeluaranmu terkendali",
                )
            }

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(uiState.items, key = { it.budget.id }) { item ->
                    BudgetItem(
                        item = item,
                        onClick = {
                            navController.navigate(Routes.budgetEdit(item.budget.id)) {
                                launchSingleTop = true
                            }
                        },
                        onDelete = { deleteTarget = item.budget },
                    )
                }
            }
        }
    }

    deleteTarget?.let { budget ->
        ConfirmDialog(
            title = "Hapus Anggaran?",
            message = "Anggaran ${budget.name} akan dihapus.",
            onConfirm = {
                viewModel.deleteBudget(budget.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

/** Kartu satu anggaran: nama, chip periode, kategori, progres, dan sisa. */
@Composable
private fun BudgetItem(
    item: BudgetDisplay,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val budget = item.budget
    TFCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = budget.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PeriodChip(label = budget.period.label())
                    if (budget.categoryName.isNotBlank()) {
                        Text(
                            text = budget.categoryName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Hapus Anggaran",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        BudgetProgressBar(spent = item.spent, limit = budget.amountLimit)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${CurrencyUtils.formatRupiah(item.spent)} / " +
                    CurrencyUtils.formatRupiah(budget.amountLimit),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            val remaining = budget.amountLimit - item.spent
            Text(
                text = if (remaining >= 0) {
                    "Sisa ${CurrencyUtils.formatRupiah(remaining)}"
                } else {
                    "Lewat batas ${CurrencyUtils.formatRupiah(-remaining)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (remaining >= 0) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    ExpenseRedLight
                },
            )
        }
    }
}

/** Chip netral untuk label periode anggaran. */
@Composable
private fun PeriodChip(label: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = CircleShape,
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** Label periode dalam Bahasa Indonesia. */
private fun BudgetPeriod.label(): String = when (this) {
    BudgetPeriod.DAILY -> "Harian"
    BudgetPeriod.WEEKLY -> "Mingguan"
    BudgetPeriod.MONTHLY -> "Bulanan"
}
