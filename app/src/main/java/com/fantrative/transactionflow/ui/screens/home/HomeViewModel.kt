package com.fantrative.transactionflow.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.engine.BalanceEngine
import com.fantrative.transactionflow.domain.engine.BudgetEvaluator
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.AppSettings
import com.fantrative.transactionflow.domain.model.Bill
import com.fantrative.transactionflow.domain.model.BillStatus
import com.fantrative.transactionflow.domain.model.Budget
import com.fantrative.transactionflow.domain.model.SavingsGoal
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.AuthRepository
import com.fantrative.transactionflow.domain.repository.AuthState
import com.fantrative.transactionflow.domain.repository.BillRepository
import com.fantrative.transactionflow.domain.repository.BudgetRepository
import com.fantrative.transactionflow.domain.repository.SavingsGoalRepository
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

private const val LOGIN_REQUIRED_MESSAGE = "Silakan login terlebih dahulu."

/** Jumlah bulan pada grafik arus kas beranda. */
private const val CASH_FLOW_MONTHS = 6

/** Kondisi UI beranda. */
data class HomeUiState(
    val accounts: List<Account> = emptyList(),
    val totalBalance: Long = 0L,
    val monthlyIncome: Long = 0L,
    val monthlyExpense: Long = 0L,
    val recentTransactions: List<Transaction> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val spentPerBudget: Map<String, Long> = emptyMap(),
    val goals: List<SavingsGoal> = emptyList(),
    val upcomingBills: List<Bill> = emptyList(),
    val cashFlowEntries: List<Triple<String, Long, Long>> = emptyList(),
    val hideBalance: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
)

/** Hasil agregasi arus kas (satu query hemat 6 bulan, dikelompokkan per bulan). */
private data class MonthlySnapshot(
    val monthlyIncome: Long = 0L,
    val monthlyExpense: Long = 0L,
    val cashFlowEntries: List<Triple<String, Long, Long>> = emptyList(),
    val monthTransactions: List<Transaction> = emptyList(),
)

/** Gabungan data realtime: akun, transaksi terbaru, anggaran, target, tagihan. */
private data class LiveSnapshot(
    val accounts: List<Account> = emptyList(),
    val recentTransactions: List<Transaction> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val goals: List<SavingsGoal> = emptyList(),
    val bills: List<Bill> = emptyList(),
)

private data class StatusSnapshot(
    val loading: Boolean = true,
    val error: String? = null,
)

/**
 * ViewModel beranda: total saldo akun aktif, ringkasan bulan berjalan,
 * grafik arus kas 6 bulan (satu query lalu dikelompokkan lokal — hemat),
 * anggaran + terpakai, target tabungan, tagihan ≤ 7 hari, dan transaksi terbaru.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val savingsGoalRepository: SavingsGoalRepository,
    private val billRepository: BillRepository,
    private val settingsRepository: SettingsRepository,
    private val currentUser: CurrentUser,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val uid = MutableStateFlow<String?>(null)
    private val _loading = MutableStateFlow(true)
    private val _error = MutableStateFlow<String?>(null)
    private val monthly = MutableStateFlow(MonthlySnapshot())

    /** Sesi tamu aktif? Untuk banner MODE TAMU di beranda. */
    val isGuest: StateFlow<Boolean> = authRepository.authState
        .map { it is AuthState.Authenticated && it.isAnonymous }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Penanda "data berubah" — memicu pemuatan ulang arus kas. */
    private val dataInvalidated = MutableSharedFlow<Unit>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Pengaturan aplikasi (termasuk sembunyi saldo). */
    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val accountsFlow: Flow<List<Account>> = uid.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else accountRepository.observeAccounts(id)
    }

    private val recentTransactionsFlow: Flow<List<Transaction>> = uid.flatMapLatest { id ->
        if (id == null) {
            flowOf(emptyList())
        } else {
            transactionRepository.observeRecentTransactions(id, limit = 8L)
        }
    }

    private val budgetsFlow: Flow<List<Budget>> = uid.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else budgetRepository.observeBudgets(id)
    }

    private val goalsFlow: Flow<List<SavingsGoal>> = uid.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else savingsGoalRepository.observeGoals(id)
    }

    private val billsFlow: Flow<List<Bill>> = uid.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else billRepository.observeBills(id)
    }

    private val liveFlow: Flow<LiveSnapshot> = combine(
        accountsFlow,
        recentTransactionsFlow,
        budgetsFlow,
        goalsFlow,
        billsFlow,
    ) { accounts, recentTransactions, budgets, goals, bills ->
        LiveSnapshot(
            accounts = accounts,
            recentTransactions = recentTransactions,
            budgets = budgets,
            goals = goals,
            bills = bills,
        )
    }.onEach { dataInvalidated.tryEmit(Unit) }

    private val statusFlow = combine(_loading, _error) { loading, error ->
        StatusSnapshot(loading, error)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        liveFlow,
        monthly,
        settings,
        statusFlow,
    ) { live, monthlyData, appSettings, status ->
        val today = DateUtils.today()
        val activeAccounts = live.accounts.filter { it.isActive }
        val activeBudgets = live.budgets.filter { it.isActive }
        HomeUiState(
            accounts = activeAccounts,
            totalBalance = activeAccounts.sumOf { it.balanceCurrent },
            monthlyIncome = monthlyData.monthlyIncome,
            monthlyExpense = monthlyData.monthlyExpense,
            recentTransactions = live.recentTransactions,
            budgets = activeBudgets,
            spentPerBudget = activeBudgets.associate { budget ->
                budget.id to BudgetEvaluator.spentForBudget(
                    transactions = monthlyData.monthTransactions,
                    budget = budget,
                    anchor = today,
                )
            },
            goals = live.goals.filter { it.isActive },
            upcomingBills = live.bills
                .filter { it.isActive && it.statusForPeriod(today) == BillStatus.UNPAID }
                .map { it to it.dueDateForMonth(today) }
                .filter { (_, due) ->
                    !due.isBefore(today) && !due.isAfter(today.plusDays(7))
                }
                .sortedBy { (_, due) -> due }
                .map { (bill, _) -> bill },
            cashFlowEntries = monthlyData.cashFlowEntries,
            hideBalance = appSettings.hideBalance,
            loading = status.loading,
            error = status.error,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        // Sesi login: tanpa UID tidak ada data yang bisa dikumpulkan.
        viewModelScope.launch {
            val currentUid = currentUser.uid?.takeIf { it.isNotBlank() }
            if (currentUid == null) {
                _error.value = LOGIN_REQUIRED_MESSAGE
                _loading.value = false
            } else {
                uid.value = currentUid
            }
        }
        // Setiap data berubah (transaksi/akun/anggaran/target/tagihan),
        // muat ulang arus kas 6 bulan dengan satu query.
        viewModelScope.launch {
            dataInvalidated.collectLatest {
                val id = uid.value ?: return@collectLatest
                reloadMonthly(id)
            }
        }
    }

    /** Alihkan mode sembunyi saldo (tersimpan permanen di pengaturan). */
    fun setHideBalance(hidden: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(hideBalance = hidden) }
        }
    }

    /** Coba lagi setelah galat (mis. jaringan kembali atau sesi login siap). */
    fun retry() {
        val currentUid = currentUser.uid?.takeIf { it.isNotBlank() }
        if (currentUid == null) {
            _error.value = LOGIN_REQUIRED_MESSAGE
            _loading.value = false
            return
        }
        _error.value = null
        _loading.value = true
        uid.value = currentUid
        viewModelScope.launch { reloadMonthly(currentUid) }
    }

    /**
     * Satu kueri untuk 6 bulan terakhir, lalu dikelompokkan per bulan di lokal:
     * hemat dibanding enam kueri terpisah. Transfer otomatis dikecualikan oleh
     * [BalanceEngine.incomeExpenseTotals].
     */
    private suspend fun reloadMonthly(ownerId: String) {
        val today = DateUtils.today()
        val from = DateUtils.monthStart(today).minusMonths(CASH_FLOW_MONTHS - 1L)
        val to = DateUtils.monthEnd(today)
        val result = transactionRepository.getTransactionsBetween(ownerId, from, to)
        val transactions = result.dataOrNull().orEmpty()
        if (result is AppResult.Success) {
            val byMonth = transactions.groupBy { YearMonth.from(it.date) }
            val currentMonth = YearMonth.from(today)
            val entries = (CASH_FLOW_MONTHS - 1 downTo 0).map { monthsAgo ->
                val month = currentMonth.minusMonths(monthsAgo.toLong())
                val (income, expense) = BalanceEngine.incomeExpenseTotals(
                    byMonth[month].orEmpty(),
                )
                Triple(DateUtils.MONTH_SHORT_ID[month.monthValue - 1], income, expense)
            }
            val (monthlyIncome, monthlyExpense) = BalanceEngine.incomeExpenseTotals(
                byMonth[currentMonth].orEmpty(),
            )
            _error.value = null
            monthly.value = MonthlySnapshot(
                monthlyIncome = monthlyIncome,
                monthlyExpense = monthlyExpense,
                cashFlowEntries = entries,
                monthTransactions = byMonth[currentMonth].orEmpty(),
            )
        } else {
            // Bila data lama sudah ada, pertahankan (tampilan tidak boleh kosong);
            // galat hanya ditampilkan bila belum ada data sama sekali.
            if (monthly.value.cashFlowEntries.isEmpty()) {
                _error.value = (result as AppResult.Failure).message
            }
        }
        _loading.value = false
    }
}
