package com.fantrative.transactionflow.ui.screens.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.engine.BudgetEvaluator
import com.fantrative.transactionflow.domain.model.Budget
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.repository.BudgetRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Anggaran + progres terpakainya untuk tampilan daftar. */
data class BudgetDisplay(
    val budget: Budget,
    val spent: Long,
    val percent: Int,
)

/** State UI layar daftar anggaran. */
data class BudgetUiState(
    val items: List<BudgetDisplay> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val notLoggedIn: Boolean = false,
    /** Pesan snackbar hasil operasi (mis. hapus anggaran). */
    val message: String? = null,
)

/**
 * ViewModel anggaran: menggabungkan daftar anggaran aktif dengan pengeluaran
 * nyata. Transaksi bulan berjalan dimuat SEKALI lalu dipakai untuk menghitung
 * [BudgetEvaluator.spentForBudget] setiap anggaran (harian/mingguan/bulanan
 * dihitung dari rentang yang memuat tanggal hari ini).
 */
@HiltViewModel
class BudgetViewModel @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    currentUser: CurrentUser,
) : ViewModel() {

    private val uid: String? = currentUser.uid

    private val _state = MutableStateFlow(BudgetUiState())

    /** Transaksi bulan berjalan — sumber tunggal untuk semua perhitungan. */
    private val monthTransactions = MutableStateFlow<List<Transaction>>(emptyList())

    private val budgetsFlow: Flow<List<Budget>> =
        uid?.let { budgetRepository.observeBudgets(it) } ?: flowOf(emptyList())

    val uiState: StateFlow<BudgetUiState> = combine(
        _state,
        budgetsFlow,
        monthTransactions,
    ) { state, budgets, transactions ->
        val anchor = DateUtils.today()
        state.copy(
            loading = false,
            notLoggedIn = uid == null,
            items = budgets.filter { it.isActive }.map { budget ->
                val spent = BudgetEvaluator.spentForBudget(transactions, budget, anchor)
                BudgetDisplay(
                    budget = budget,
                    spent = spent,
                    percent = percentOf(spent, budget.amountLimit),
                )
            },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BudgetUiState(loading = true),
    )

    init {
        loadMonthTransactions()
    }

    /** Muat ulang transaksi bulan berjalan (dipakai juga tombol "Coba Lagi"). */
    fun loadMonthTransactions() {
        val uid = this.uid ?: return
        viewModelScope.launch {
            val anchor = DateUtils.today()
            val result = transactionRepository.getTransactionsBetween(
                uid = uid,
                from = DateUtils.monthStart(anchor),
                to = DateUtils.monthEnd(anchor),
            )
            when (result) {
                is AppResult.Success<*> -> {
                    result.dataOrNull()?.let { monthTransactions.value = it }
                    _state.update { it.copy(error = null) }
                }
                is AppResult.Failure ->
                    _state.update { it.copy(error = result.message) }
            }
        }
    }

    /** Hapus anggaran (selalu setelah konfirmasi pengguna). */
    fun deleteBudget(budgetId: String) {
        val uid = this.uid ?: return
        viewModelScope.launch {
            when (val result = budgetRepository.deleteBudget(uid, budgetId)) {
                is AppResult.Success<*> ->
                    _state.update { it.copy(message = "Anggaran dihapus") }
                is AppResult.Failure ->
                    _state.update { it.copy(message = result.message) }
            }
        }
    }

    /** Snackbar sudah terbaca pengguna. */
    fun onMessageShown() {
        _state.update { it.copy(message = null) }
    }

    private fun percentOf(spent: Long, limit: Long): Int =
        if (limit <= 0L) 0
        else ((spent * 100f) / limit).toInt().coerceIn(0, 100)
}
