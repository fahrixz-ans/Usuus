package com.fantrative.transactionflow.ui.screens.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.engine.SavingsProgressCalculator
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.charts.IncomeExpenseBarChart
import com.fantrative.transactionflow.ui.components.AmountText
import com.fantrative.transactionflow.ui.components.BudgetProgressBar
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.LoadingListSkeleton
import com.fantrative.transactionflow.ui.components.SectionTitle
import com.fantrative.transactionflow.ui.components.SkeletonBox
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.components.TransactionListItem
import com.fantrative.transactionflow.ui.components.icon

/** Navigasi tanpa menumpuk salinan tujuan yang sama. */
private fun NavHostController.navigateSingleTop(route: String) {
    navigate(route) { launchSingleTop = true }
}

/**
 * Beranda: saldo total, ringkasan bulan berjalan, daftar akun, grafik arus kas
 * 6 bulan, anggaran, target tabungan, tagihan terdekat, dan transaksi terbaru.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(navController: NavHostController) {
    val viewModel: HomeViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Transaction Flow",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.setHideBalance(!uiState.hideBalance) },
                    ) {
                        Icon(
                            imageVector = if (uiState.hideBalance) Icons.Filled.Visibility
                            else Icons.Filled.VisibilityOff,
                            contentDescription = if (uiState.hideBalance) "Tampilkan saldo"
                            else "Sembunyikan saldo",
                        )
                    }
                },
                // Inset status bar sudah ditangani scaffold utama (MainScaffold).
                windowInsets = WindowInsets(0.dp),
            )
        },
        contentWindowInsets = WindowInsets(0.dp),
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)

        when {
            uiState.error != null -> {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        message = uiState.error.orEmpty(),
                        onRetry = viewModel::retry,
                    )
                }
            }

            uiState.loading && uiState.accounts.isEmpty() &&
                uiState.recentTransactions.isEmpty() -> {
                HomeLoadingSkeleton(modifier = contentModifier)
            }

            else -> {
                val isGuest by viewModel.isGuest.collectAsStateWithLifecycle()
                HomeContent(
                    uiState = uiState,
                    isGuest = isGuest,
                    navController = navController,
                    modifier = contentModifier,
                )
            }
        }
    }
}

/** Kerangka memuat seluruh beranda (kondisi awal sebelum data pertama tiba). */
@Composable
private fun HomeLoadingSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SkeletonBox(
                modifier = Modifier
                    .weight(1f)
                    .height(92.dp),
            )
            SkeletonBox(
                modifier = Modifier
                    .weight(1f)
                    .height(92.dp),
            )
        }
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp),
        )
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp),
        )
        LoadingListSkeleton(itemCount = 4)
    }
}

@Composable
private fun HomeContent(
    uiState: HomeUiState,
    isGuest: Boolean,
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Banner MODE TAMU: ajakan menghubungkan akun permanen.
        if (isGuest) {
            GuestBannerCard(
                onConnect = {
                    navController.navigateSingleTop(Routes.CONNECT_ACCOUNT)
                },
            )
        }
        HomeBalanceCard(
            totalBalance = uiState.totalBalance,
            hidden = uiState.hideBalance,
        )
        HomeSummaryRow(
            monthlyIncome = uiState.monthlyIncome,
            monthlyExpense = uiState.monthlyExpense,
            hidden = uiState.hideBalance,
        )
        HomeAccountsCard(
            accounts = uiState.accounts,
            hidden = uiState.hideBalance,
            onAddAccount = { navController.navigateSingleTop(Routes.ACCOUNTS) },
        )
        HomeCashFlowCard(entries = uiState.cashFlowEntries)
        if (uiState.budgets.isNotEmpty()) {
            HomeBudgetsSection(
                uiState = uiState,
                onOpen = { navController.navigateSingleTop(Routes.BUDGET) },
            )
        }
        if (uiState.goals.isNotEmpty()) {
            HomeGoalsSection(
                uiState = uiState,
                onOpenAll = { navController.navigateSingleTop(Routes.SAVINGS) },
                onOpenGoal = { goalId ->
                    navController.navigateSingleTop(Routes.savingsDetail(goalId))
                },
            )
        }
        if (uiState.upcomingBills.isNotEmpty()) {
            HomeBillsSection(
                uiState = uiState,
                onOpen = { navController.navigateSingleTop(Routes.BILLS) },
            )
        }
        HomeRecentSection(
            uiState = uiState,
            onOpenTransaction = { transactionId ->
                navController.navigateSingleTop(Routes.transactionDetail(transactionId))
            },
        )
    }
}

/** Banner tamu di beranda: status MODE TAMU + tombol hubungkan akun. */
@Composable
private fun GuestBannerCard(onConnect: () -> Unit) {
    androidx.compose.material3.Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onConnect)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "MODE TAMU",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Data tamu sulit dipulihkan bila sesi hilang. " +
                        "Hubungkan akun agar tersimpan aman.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            androidx.compose.material3.FilledTonalButton(onClick = onConnect) {
                Text("Hubungkan")
            }
        }
    }
}

/** (a) Kartu saldo total seluruh akun aktif. */
@Composable
private fun HomeBalanceCard(
    totalBalance: Long,
    hidden: Boolean,
) {
    TFCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Text(
            text = "Total Keseluruhan Uang",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AmountText(
            amount = totalBalance,
            isIncome = null,
            hidden = hidden,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "jumlah seluruh saldo akun aktif",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** (b) Pemasukan & pengeluaran bulan berjalan. */
@Composable
private fun HomeSummaryRow(
    monthlyIncome: Long,
    monthlyExpense: Long,
    hidden: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TFCard(modifier = Modifier.weight(1f)) {
            Text(
                text = "Pemasukan (bulan ini)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AmountText(
                amount = monthlyIncome,
                isIncome = true,
                hidden = hidden,
            )
        }
        TFCard(modifier = Modifier.weight(1f)) {
            Text(
                text = "Pengeluaran (bulan ini)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AmountText(
                amount = monthlyExpense,
                isIncome = false,
                hidden = hidden,
            )
        }
    }
}

/** (c) Daftar akun aktif beserta saldonya. */
@Composable
private fun HomeAccountsCard(
    accounts: List<Account>,
    hidden: Boolean,
    onAddAccount: () -> Unit,
) {
    TFCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Text(
            text = "Akun Saya",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        accounts.forEach { account ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = account.type.icon(),
                    contentDescription = account.name,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                AmountText(
                    amount = account.balanceCurrent,
                    hidden = hidden,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onAddAccount)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "+ Tambah Akun",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** (d) Grafik batang arus kas 6 bulan terakhir. */
@Composable
private fun HomeCashFlowCard(entries: List<Triple<String, Long, Long>>) {
    SectionTitle(
        title = "Arus Kas 6 Bulan",
        modifier = Modifier.padding(horizontal = 16.dp),
    )
    TFCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        IncomeExpenseBarChart(
            entries = entries,
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp),
        )
    }
}

/** (e) Ringkasan anggaran aktif bulan berjalan. */
@Composable
private fun HomeBudgetsSection(
    uiState: HomeUiState,
    onOpen: () -> Unit,
) {
    SectionTitle(
        title = "Ringkasan Anggaran",
        modifier = Modifier.padding(horizontal = 16.dp),
        trailing = {
            SeeAllLabel(onClick = onOpen)
        },
    )
    TFCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        uiState.budgets.forEach { budget ->
            val spent = uiState.spentPerBudget[budget.id] ?: 0L
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpen)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = budget.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                BudgetProgressBar(
                    spent = spent,
                    limit = budget.amountLimit,
                )
                Text(
                    text = CurrencyUtils.formatRupiah(spent) + " / " +
                        CurrencyUtils.formatRupiah(budget.amountLimit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** (f) Target tabungan aktif beserta progresnya. */
@Composable
private fun HomeGoalsSection(
    uiState: HomeUiState,
    onOpenAll: () -> Unit,
    onOpenGoal: (String) -> Unit,
) {
    SectionTitle(
        title = "Target Tabungan",
        modifier = Modifier.padding(horizontal = 16.dp),
        trailing = {
            SeeAllLabel(onClick = onOpenAll)
        },
    )
    TFCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        uiState.goals.forEach { goal ->
            val percent = SavingsProgressCalculator.progressPercent(goal)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpenGoal(goal.id) }
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = goal.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Text(
                    text = CurrencyUtils.formatRupiah(goal.savedAmount) + " / " +
                        CurrencyUtils.formatRupiah(goal.targetAmount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** (g) Tagihan yang jatuh tempo ≤ 7 hari ke depan. */
@Composable
private fun HomeBillsSection(
    uiState: HomeUiState,
    onOpen: () -> Unit,
) {
    SectionTitle(
        title = "Tagihan Terdekat",
        modifier = Modifier.padding(horizontal = 16.dp),
        trailing = {
            SeeAllLabel(onClick = onOpen)
        },
    )
    TFCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        uiState.upcomingBills.forEach { bill ->
            val dueDate = bill.dueDateForMonth(DateUtils.today())
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpen)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.ReceiptLong,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(22.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = bill.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "jatuh tempo ${DateUtils.formatForDisplay(dueDate)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AmountText(
                    amount = bill.amount,
                    isIncome = false,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

/** (h) Transaksi terbaru: kerangka saat memuat, kondisi kosong, atau daftar. */
@Composable
private fun HomeRecentSection(
    uiState: HomeUiState,
    onOpenTransaction: (String) -> Unit,
) {
    SectionTitle(
        title = "Transaksi Terbaru",
        modifier = Modifier.padding(horizontal = 16.dp),
    )
    when {
        uiState.loading -> LoadingListSkeleton(itemCount = 4)

        uiState.recentTransactions.isEmpty() -> EmptyState(
            title = "Belum ada transaksi",
            subtitle = "Catat transaksi pertamamu dengan tombol +",
        )

        else -> {
            uiState.recentTransactions.forEach { transaction ->
                TransactionListItem(
                    transaction = transaction,
                    onClick = { onOpenTransaction(transaction.id) },
                    hidden = uiState.hideBalance,
                )
            }
        }
    }
}

/** Tautan kecil "Lihat Semua" pada judul seksi. */
@Composable
private fun SeeAllLabel(onClick: () -> Unit) {
    Text(
        text = "Lihat Semua",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    )
}
