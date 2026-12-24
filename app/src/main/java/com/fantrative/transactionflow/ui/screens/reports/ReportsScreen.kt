package com.fantrative.transactionflow.ui.screens.reports

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.domain.engine.ReportAggregator
import com.fantrative.transactionflow.domain.model.PeriodType
import com.fantrative.transactionflow.ui.charts.CategoryPieChart
import com.fantrative.transactionflow.ui.charts.IncomeExpenseBarChart
import com.fantrative.transactionflow.ui.components.AmountText
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.SectionTitle
import com.fantrative.transactionflow.ui.components.SecondaryButton
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.theme.ExpenseRedLight
import com.fantrative.transactionflow.ui.theme.IncomeGreenLight
import java.time.LocalDate

/** Tab periode laporan (urutan mengikuti [PeriodType]). */
private val periodTabs = listOf(
    PeriodType.DAILY to "Harian",
    PeriodType.WEEKLY to "Mingguan",
    PeriodType.MONTHLY to "Bulanan",
    PeriodType.YEARLY to "Tahunan",
)

private const val PIE_SLICE_COUNT = 6
private const val TOP_CATEGORY_COUNT = 5

/** Geser anchor satu langkah: ±1 hari/minggu/bulan/tahun sesuai periode. */
private fun shiftAnchor(anchor: LocalDate, period: PeriodType, forward: Boolean): LocalDate {
    val direction = if (forward) 1L else -1L
    return when (period) {
        PeriodType.DAILY -> anchor.plusDays(direction)
        PeriodType.WEEKLY -> anchor.plusWeeks(direction)
        PeriodType.MONTHLY -> anchor.plusMonths(direction)
        PeriodType.YEARLY -> anchor.plusYears(direction)
    }
}

/**
 * Layar Laporan: ringkasan periode (harian/mingguan/bulanan/tahunan), grafik
 * pemasukan vs pengeluaran, kategori terbesar, arus kas per akun, analisis
 * kebiasaan, rekomendasi anggaran, net worth, dan ekspor PDF/Excel/CSV.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    navController: NavHostController,
    viewModel: ReportsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Pemilih lokasi SAF per jenis berkas; uri null = pengguna membatalkan.
    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportTo(uri, ReportsViewModel.EXPORT_PDF)
        else viewModel.onExportCancelled()
    }
    val xlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        ),
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportTo(uri, ReportsViewModel.EXPORT_XLSX)
        else viewModel.onExportCancelled()
    }
    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportTo(uri, ReportsViewModel.EXPORT_CSV)
        else viewModel.onExportCancelled()
    }

    // Jenis ekspor dipilih → luncurkan pemilih lokasi berkas.
    LaunchedEffect(uiState.pendingExport) {
        when (uiState.pendingExport) {
            ReportsViewModel.EXPORT_PDF ->
                pdfLauncher.launch("Laporan Transaction Flow.pdf")
            ReportsViewModel.EXPORT_XLSX ->
                xlsxLauncher.launch("Laporan Transaction Flow.xlsx")
            ReportsViewModel.EXPORT_CSV ->
                csvLauncher.launch("Laporan Transaction Flow.csv")
        }
    }

    // Hasil ekspor ditampilkan sebagai snackbar.
    LaunchedEffect(uiState.exported) {
        if (uiState.exported) {
            snackbarHostState.showSnackbar("Laporan berhasil diekspor")
            viewModel.onExportFinished()
        }
    }
    LaunchedEffect(uiState.exportError) {
        val message = uiState.exportError
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.onExportErrorShown()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Laporan") },
                // Inset status bar sudah dikonsumsi scaffold utama (MainScaffold).
                windowInsets = WindowInsets(0.dp),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0.dp),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val selectedTabIndex =
                periodTabs.indexOfFirst { it.first == uiState.period }.takeIf { it >= 0 } ?: 0
            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 16.dp,
            ) {
                periodTabs.forEach { (period, label) ->
                    Tab(
                        selected = uiState.period == period,
                        onClick = { viewModel.onPeriodChange(period) },
                        text = { Text(label) },
                    )
                }
            }

            // Navigasi periode: panah kiri — label — panah kanan.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        viewModel.onAnchorChange(
                            shiftAnchor(uiState.anchor, uiState.period, forward = false),
                        )
                    },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Periode sebelumnya",
                    )
                }
                Text(
                    text = uiState.report?.let {
                        ReportAggregator.periodLabelOf(uiState.anchor, uiState.period)
                    } ?: "Periode",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        viewModel.onAnchorChange(
                            shiftAnchor(uiState.anchor, uiState.period, forward = true),
                        )
                    },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Periode berikutnya",
                    )
                }
            }

            when {
                uiState.report == null && uiState.error != null -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        message = uiState.error.orEmpty(),
                        onRetry = viewModel::refresh,
                    )
                }
                uiState.report == null -> ReportsLoadingSkeleton()
                else -> ReportsContent(
                    uiState = uiState,
                    onExportClick = viewModel::onExportClick,
                )
            }
        }
    }
}

/** Isi laporan yang bisa digulir (seluruh seksi ringkasan → ekspor). */
@Composable
private fun ReportsContent(
    uiState: ReportsUiState,
    onExportClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val report = checkNotNull(uiState.report)
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // ---- Ringkasan periode: pemasukan, pengeluaran, selisih ----
        TFCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SummaryMetricColumn(
                    label = "Pemasukan",
                    amount = report.income,
                    isIncome = true,
                    modifier = Modifier.weight(1f),
                )
                SummaryMetricColumn(
                    label = "Pengeluaran",
                    amount = report.expense,
                    isIncome = false,
                    modifier = Modifier.weight(1f),
                )
                SummaryMetricColumn(
                    label = "Selisih",
                    amount = report.net,
                    isIncome = report.net >= 0L,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = "vs periode lalu: pemasukan ${formatSignedPercent(report.incomeChangePct)}" +
                    " • pengeluaran ${formatSignedPercent(report.expenseChangePct)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ---- Grafik pemasukan vs pengeluaran ----
        SectionTitle(title = "Pemasukan vs Pengeluaran")
        TFCard(modifier = Modifier.fillMaxWidth()) {
            if (uiState.series.isEmpty()) {
                EmptyState(
                    title = "Belum ada data",
                    subtitle = "Grafik muncul setelah ada transaksi",
                )
            } else {
                IncomeExpenseBarChart(
                    entries = uiState.series.map {
                        Triple(it.label.substringBeforeLast(" "), it.income, it.expense)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                )
            }
        }

        // ---- Kategori pengeluaran terbesar ----
        SectionTitle(title = "Kategori Pengeluaran Terbesar")
        TFCard(modifier = Modifier.fillMaxWidth()) {
            if (report.byCategory.isEmpty()) {
                EmptyState(
                    title = "Belum ada pengeluaran",
                    subtitle = "Grafik kategori muncul setelah ada pengeluaran",
                )
            } else {
                CategoryPieChart(
                    entries = report.byCategory.take(PIE_SLICE_COUNT).map {
                        Triple(it.categoryName.ifBlank { "Tanpa kategori" }, it.percentage, it.total)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                )
                HorizontalDivider()
                report.byCategory.take(TOP_CATEGORY_COUNT).forEach { category ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = category.categoryName.ifBlank { "Tanpa kategori" },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatPercent(category.percentage),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                        AmountText(
                            amount = category.total,
                            isIncome = false,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        // ---- Arus kas per akun ----
        SectionTitle(title = "Arus Kas per Akun")
        TFCard(modifier = Modifier.fillMaxWidth()) {
            if (report.byAccount.isEmpty()) {
                EmptyState(
                    title = "Tidak ada arus kas",
                    subtitle = "Belum ada transaksi pada periode ini",
                )
            } else {
                report.byAccount.forEach { account ->
                    AccountFlowRow(
                        name = account.accountName,
                        income = account.income,
                        expense = account.expense,
                        currentBalance = uiState.accounts
                            .firstOrNull { it.id == account.accountId }
                            ?.balanceCurrent,
                    )
                }
            }
        }

        // ---- Analisis kebiasaan (khusus periode bulanan) ----
        uiState.habit?.let { habit ->
            SectionTitle(title = "Analisis Kebiasaan")
            TFCard(modifier = Modifier.fillMaxWidth()) {
                ReportInfoRow(label = "Rata-rata belanja harian") {
                    AmountText(
                        amount = habit.averageDailyExpense,
                        isIncome = false,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                ReportInfoRow(label = "Hari paling boros") {
                    Text(
                        text = habit.busiestWeekday ?: "-",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                ReportInfoRow(label = "Tren vs bulan lalu") {
                    Text(
                        text = formatSignedPercent(habit.expenseTrendPct),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            habit.expenseTrendPct == null ->
                                MaterialTheme.colorScheme.onSurfaceVariant
                            habit.expenseTrendPct > 0 -> ExpenseRedLight
                            habit.expenseTrendPct < 0 -> IncomeGreenLight
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                ReportInfoRow(label = "Jumlah transaksi") {
                    Text(
                        text = "${habit.transactionCount}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // ---- Rekomendasi anggaran ----
        uiState.recommendBudget?.let { recommend ->
            SectionTitle(title = "Rekomendasi Anggaran")
            TFCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Berdasarkan 3 bulan terakhir, anggaran bulanan yang disarankan: " +
                        CurrencyUtils.formatRupiah(recommend),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // ---- Net worth ----
        uiState.netWorth?.let { netWorth ->
            SectionTitle(title = "Net Worth")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NetWorthItemCard(
                        label = "Aset",
                        amount = netWorth.assets,
                        isIncome = true,
                        modifier = Modifier.weight(1f),
                    )
                    NetWorthItemCard(
                        label = "Liabilitas",
                        amount = netWorth.liabilities,
                        isIncome = false,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NetWorthItemCard(
                        label = "Piutang",
                        amount = netWorth.receivables,
                        isIncome = true,
                        modifier = Modifier.weight(1f),
                    )
                    NetWorthItemCard(
                        label = "Net Worth",
                        amount = netWorth.netWorth,
                        isIncome = netWorth.netWorth >= 0L,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // ---- Ekspor laporan ----
        SectionTitle(title = "Ekspor Laporan")
        TFCard(modifier = Modifier.fillMaxWidth()) {
            if (uiState.exporting) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Mengekspor laporan…",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            SecondaryButton(
                text = "Ekspor PDF",
                onClick = { onExportClick(ReportsViewModel.EXPORT_PDF) },
                enabled = !uiState.exporting,
            )
            SecondaryButton(
                text = "Ekspor Excel (.xlsx)",
                onClick = { onExportClick(ReportsViewModel.EXPORT_XLSX) },
                enabled = !uiState.exporting,
            )
            SecondaryButton(
                text = "Ekspor CSV",
                onClick = { onExportClick(ReportsViewModel.EXPORT_CSV) },
                enabled = !uiState.exporting,
            )
        }
    }
}
