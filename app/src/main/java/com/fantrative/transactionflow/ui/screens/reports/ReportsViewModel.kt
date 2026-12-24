package com.fantrative.transactionflow.ui.screens.reports

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.export.CsvExporter
import com.fantrative.transactionflow.data.export.PdfExporter
import com.fantrative.transactionflow.data.export.XlsxExporter
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.engine.BudgetRecommender
import com.fantrative.transactionflow.domain.engine.HabitAnalyzer
import com.fantrative.transactionflow.domain.engine.HabitReport
import com.fantrative.transactionflow.domain.engine.NetWorthCalculator
import com.fantrative.transactionflow.domain.engine.NetWorthResult
import com.fantrative.transactionflow.domain.engine.PeriodSummary
import com.fantrative.transactionflow.domain.engine.ReportAggregator
import com.fantrative.transactionflow.domain.engine.ReportResult
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Debt
import com.fantrative.transactionflow.domain.model.PeriodType
import com.fantrative.transactionflow.domain.model.Receivable
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.DebtRepository
import com.fantrative.transactionflow.domain.repository.ReceivableRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * State UI layar Laporan.
 *
 * Catatan: grafik memakai [series] (arus kas pemasukan vs pengeluaran per
 * sub-periode) — saldo historis palsu sengaja tidak dibuat; daftar akun
 * menampilkan saldo & arus kas terkini.
 */
data class ReportsUiState(
    val period: PeriodType = PeriodType.MONTHLY,
    val anchor: LocalDate = DateUtils.today(),
    val transactions: List<Transaction> = emptyList(),
    val report: ReportResult? = null,
    val habit: HabitReport? = null,
    val recommendBudget: Long? = null,
    val netWorth: NetWorthResult? = null,
    val accounts: List<Account> = emptyList(),
    val series: List<PeriodSummary> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    /** Jenis ekspor yang diminta pengguna ("pdf"/"xlsx"/"csv"); Screen meluncurkan pemilih lokasi. */
    val pendingExport: String? = null,
    val exporting: Boolean = false,
    val exported: Boolean = false,
    val exportError: String? = null,
)

/**
 * ViewModel Laporan: agregasi harian/mingguan/bulanan/tahunan, analisis
 * kebiasaan, rekomendasi anggaran, net worth, dan ekspor PDF/Excel/CSV
 * melalui pemilih lokasi SAF (CreateDocument).
 */
@HiltViewModel
class ReportsViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val debtRepository: DebtRepository,
    private val receivableRepository: ReceivableRepository,
    private val csvExporter: CsvExporter,
    private val xlsxExporter: XlsxExporter,
    private val pdfExporter: PdfExporter,
    @ApplicationContext private val appContext: Context,
    private val currentUser: CurrentUser,
) : ViewModel() {

    private val _state = MutableStateFlow(ReportsUiState(loading = true))
    val uiState: StateFlow<ReportsUiState> = _state.asStateFlow()

    /** Data yang sudah dimuat (cache untuk recompute tanpa query ulang). */
    private var transactions: List<Transaction> = emptyList()
    private var debts: List<Debt> = emptyList()
    private var receivables: List<Receivable> = emptyList()

    /** Rentang data yang sudah tersedia di cache. */
    private var loadedFrom: LocalDate = DateUtils.today()
    private var loadedTo: LocalDate = DateUtils.today()

    /** True setelah pemuatan pertama berhasil agar skeleton tidak tertutup data kosong. */
    private var initialLoadDone = false

    private var loadJob: Job? = null

    init {
        val uid = currentUser.uid
        if (uid == null) {
            _state.update {
                it.copy(loading = false, error = "Sesi tidak ditemukan. Silakan masuk kembali.")
            }
        } else {
            refresh()
            // Akun dipantau terus: perubahan saldo/akun langsung memperbarui net worth.
            viewModelScope.launch {
                accountRepository.observeAccounts(uid).collect { accounts ->
                    _state.update { it.copy(accounts = accounts) }
                    if (initialLoadDone) recompute()
                }
            }
        }
    }

    /** Ganti jenis periode (tab Harian/Mingguan/Bulanan/Tahunan). */
    fun onPeriodChange(period: PeriodType) {
        if (period == _state.value.period) return
        _state.update { it.copy(period = period) }
        ensureWindow(_state.value.anchor, period)
    }

    /** Pindah anchor (tombol panah kiri/kanan: ±1 hari/minggu/bulan/tahun). */
    fun onAnchorChange(anchor: LocalDate) {
        if (anchor == _state.value.anchor) return
        _state.update { it.copy(anchor = anchor) }
        ensureWindow(anchor, _state.value.period)
    }

    /** Muat ulang dari jaringan (tombol "Coba Lagi" & navigasi keluar jendela data). */
    fun refresh() {
        val uid = currentUser.uid
        if (uid == null) {
            _state.update {
                it.copy(loading = false, error = "Sesi tidak ditemukan. Silakan masuk kembali.")
            }
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val anchor = _state.value.anchor
            val period = _state.value.period
            val (from, to) = requiredWindow(anchor, period)
            _state.update { it.copy(loading = true, error = null) }
            when (val result = transactionRepository.getTransactionsBetween(uid, from, to)) {
                is AppResult.Success<*> -> {
                    result.dataOrNull()?.let { transactions = it }
                    // Kegagalan utang/piutang tidak menggagalkan laporan;
                    // net worth hanya kehilangan datanya.
                    debts = debtRepository.getDebts(uid).dataOrNull().orEmpty()
                    receivables = receivableRepository.getReceivables(uid).dataOrNull().orEmpty()
                    loadedFrom = from
                    loadedTo = to
                    initialLoadDone = true
                    _state.update {
                        it.copy(transactions = transactions, loading = false, error = null)
                    }
                    recompute()
                }
                is AppResult.Failure ->
                    _state.update { it.copy(loading = false, error = result.message) }
            }
        }
    }

    /** Pengguna memilih jenis ekspor; Screen akan meluncurkan pemilih lokasi. */
    fun onExportClick(kind: String) {
        _state.update { it.copy(pendingExport = kind, exported = false, exportError = null) }
    }

    /** Pemilih lokasi ditutup tanpa memilih berkas. */
    fun onExportCancelled() {
        _state.update { it.copy(pendingExport = null) }
    }

    /** Snackbar sukses sudah tampil; reset penanda. */
    fun onExportFinished() {
        _state.update { it.copy(exported = false) }
    }

    /** Snackbar galat sudah tampil; reset pesan. */
    fun onExportErrorShown() {
        _state.update { it.copy(exportError = null) }
    }

    /**
     * Tulis laporan ke [uri] hasil pemilih CreateDocument.
     * Transaksi yang diekspor = transaksi pada periode aktif saja.
     */
    fun exportTo(uri: Uri, kind: String) {
        val snapshot = _state.value
        val report = snapshot.report
        val periodTransactions = if (report == null) {
            snapshot.transactions
        } else {
            snapshot.transactions.filter {
                !it.date.isBefore(report.from) && !it.date.isAfter(report.to)
            }
        }
        val label = ReportAggregator.periodLabelOf(snapshot.anchor, snapshot.period)
        _state.update {
            it.copy(pendingExport = null, exporting = true, exported = false, exportError = null)
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val output = appContext.contentResolver.openOutputStream(uri)
                        ?: throw IOException("Berkas tujuan tidak dapat dibuka")
                    output.use { stream ->
                        when (kind) {
                            EXPORT_PDF -> {
                                val document = pdfExporter.buildReportPdf(
                                    title = "Laporan Transaction Flow",
                                    periodLabel = label,
                                    transactions = periodTransactions,
                                )
                                document.writeTo(stream)
                                document.close()
                            }
                            EXPORT_XLSX -> stream.write(
                                xlsxExporter.transactionsXlsx(periodTransactions),
                            )
                            EXPORT_CSV -> stream.write(
                                csvExporter.transactionsCsv(periodTransactions)
                                    .toByteArray(Charsets.UTF_8),
                            )
                            else -> throw IllegalArgumentException(
                                "Jenis ekspor tidak dikenal: $kind",
                            )
                        }
                        stream.flush()
                    }
                }
                _state.update { it.copy(exporting = false, exported = true) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        exporting = false,
                        exportError = t.message?.takeIf { message -> message.isNotBlank() }
                            ?: "Gagal mengekspor laporan",
                    )
                }
            }
        }
    }

    /**
     * Pastikan jendela data memuat rentang yang dibutuhkan; bila anchor
     * berpindah keluar jendela, muat ulang, jika tidak cukup hitung ulang.
     */
    private fun ensureWindow(anchor: LocalDate, period: PeriodType) {
        val (from, to) = requiredWindow(anchor, period)
        if (from.isBefore(loadedFrom) || to.isAfter(loadedTo)) refresh() else recompute()
    }

    /**
     * Jendela data: 13 bulan ke belakang dari bulan anchor (agar seri tahunan
     * lengkap) ditambah rentang periode aktif dan periode pembandingnya.
     */
    private fun requiredWindow(
        anchor: LocalDate,
        period: PeriodType,
    ): Pair<LocalDate, LocalDate> {
        val (reportFrom, reportTo) = ReportAggregator.rangeOf(anchor, period)
        val (previousFrom, _) = ReportAggregator.previousRange(reportFrom, reportTo)
        val from = minOf(DateUtils.monthStart(anchor).minusMonths(LOOKBACK_MONTHS), previousFrom)
        val to = maxOf(DateUtils.monthEnd(anchor), reportTo)
        return from to to
    }

    /** Turunkan seluruh hasil analisis dari data yang sudah dimuat. */
    private fun recompute() {
        val state = _state.value
        val anchor = state.anchor
        val period = state.period
        val report = ReportAggregator.report(transactions, anchor, period)
        val habit = if (period == PeriodType.MONTHLY) {
            HabitAnalyzer.analyze(
                transactions,
                DateUtils.monthStart(anchor),
                DateUtils.monthEnd(anchor),
            )
        } else {
            null
        }
        val recommendBudget = BudgetRecommender.recommendMonthlyLimit(
            transactions = transactions,
            monthsLookback = 3,
            anchor = anchor,
        )
        val netWorth = NetWorthCalculator.compute(
            accounts = state.accounts,
            balances = state.accounts.associate { it.id to it.balanceCurrent },
            debts = debts,
            receivables = receivables,
        )
        _state.update {
            it.copy(
                report = report,
                habit = habit,
                recommendBudget = recommendBudget,
                netWorth = netWorth,
                series = buildSeries(anchor, period),
            )
        }
    }

    /**
     * Deret grafik arus kas: sub-periode satu tingkat di bawah periode aktif
     * (harian/mingguan → per hari, bulanan → 6 bulan terakhir, tahunan → 12
     * bulan dalam setahun) sehingga label tetap pendek dan padat.
     */
    private fun buildSeries(anchor: LocalDate, period: PeriodType): List<PeriodSummary> =
        when (period) {
            PeriodType.DAILY -> ReportAggregator.series(
                transactions,
                anchor.minusDays(CHART_DAILY_POINTS - 1L),
                anchor,
                PeriodType.DAILY,
            )
            PeriodType.WEEKLY -> ReportAggregator.series(
                transactions,
                DateUtils.weekStart(anchor),
                DateUtils.weekEnd(anchor),
                PeriodType.DAILY,
            )
            PeriodType.MONTHLY -> ReportAggregator.series(
                transactions,
                DateUtils.monthStart(anchor).minusMonths(CHART_MONTHLY_POINTS - 1L),
                DateUtils.monthEnd(anchor),
                PeriodType.MONTHLY,
            )
            PeriodType.YEARLY -> ReportAggregator.series(
                transactions,
                DateUtils.yearStart(anchor),
                DateUtils.yearEnd(anchor),
                PeriodType.MONTHLY,
            )
        }

    companion object {
        const val EXPORT_PDF = "pdf"
        const val EXPORT_XLSX = "xlsx"
        const val EXPORT_CSV = "csv"

        /** Jendela data: 13 bulan ke belakang agar deret tahunan lengkap. */
        private const val LOOKBACK_MONTHS = 13L

        /** Jumlah titik grafik harian (7 hari) & bulanan (6 bulan). */
        private const val CHART_DAILY_POINTS = 7L
        private const val CHART_MONTHLY_POINTS = 6L
    }
}
