package com.fantrative.transactionflow.ui.screens.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.engine.BalanceEngine
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/** Ringkasan aktivitas satu hari pada kalender. */
data class DaySummary(
    val income: Long,
    val expense: Long,
    val count: Int,
)

/** State UI layar kalender (kunci [dayData]: "yyyy-MM-dd"). */
data class CalendarUiState(
    val month: YearMonth = YearMonth.from(DateUtils.today()),
    val dayData: Map<String, DaySummary> = emptyMap(),
    val selectedDate: LocalDate? = null,
    val selectedItems: List<Transaction> = emptyList(),
    val loading: Boolean = false,
    val hideBalance: Boolean = false,
)

/**
 * ViewModel kalender: ringkasan pemasukan/pengeluaran per tanggal pada bulan
 * aktif dan daftar transaksi untuk tanggal yang dipilih.
 */
@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    settingsRepository: SettingsRepository,
    private val currentUser: CurrentUser,
) : ViewModel() {

    /** State internal; seluruh transaksi bulan tidak diekspos ke UI. */
    private data class CalendarState(
        val month: YearMonth = YearMonth.from(DateUtils.today()),
        val monthItems: List<Transaction> = emptyList(),
        val dayData: Map<String, DaySummary> = emptyMap(),
        val selectedDate: LocalDate? = null,
        val loading: Boolean = false,
    )

    private val _state = MutableStateFlow(CalendarState())
    private var loadJob: Job? = null

    val uiState: StateFlow<CalendarUiState> = combine(
        _state,
        settingsRepository.settings,
    ) { state, settings ->
        // Daftar tanggal terpilih diturunkan dari data bulan aktif agar selalu
        // konsisten dengan hasil pemuatan terakhir.
        CalendarUiState(
            month = state.month,
            dayData = state.dayData,
            selectedDate = state.selectedDate,
            selectedItems = state.selectedDate?.let { date ->
                state.monthItems
                    .filter { it.date == date }
                    .sortedByDescending { it.time }
            } ?: emptyList(),
            loading = state.loading,
            hideBalance = settings.hideBalance,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CalendarUiState(loading = true),
    )

    init {
        loadMonth(_state.value.month)
    }

    /** Pindah bulan: muat seluruh transaksi bulan tersebut. */
    fun onMonthChange(newMonth: YearMonth) {
        if (newMonth == _state.value.month) return
        _state.update { it.copy(month = newMonth, selectedDate = null) }
        loadMonth(newMonth)
    }

    /** Pilih tanggal pada grid; bagian bawah menampilkan transaksinya. */
    fun onDateClick(date: LocalDate) {
        _state.update { it.copy(selectedDate = date) }
    }

    private fun loadMonth(month: YearMonth) {
        val uid = currentUser.uid ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                _state.update { it.copy(loading = true) }
                val result = transactionRepository.getTransactionsBetween(
                    uid = uid,
                    from = month.atDay(1),
                    to = month.atEndOfMonth(),
                )
                when (result) {
                    is AppResult.Success<*> -> {
                        val items = result.dataOrNull().orEmpty()
                        // Kelompokkan per tanggal menjadi ringkasan harian
                        // (kunci "yyyy-MM-dd" agar mudah dicari dari grid).
                        val dayData = items
                            .groupBy { it.date }
                            .mapKeys { (date, _) -> DateUtils.dateKey(date) }
                            .mapValues { (_, dayItems) ->
                                val (income, expense) =
                                    BalanceEngine.incomeExpenseTotals(dayItems)
                                DaySummary(income, expense, dayItems.size)
                            }
                        _state.update {
                            it.copy(monthItems = items, dayData = dayData)
                        }
                    }
                    is AppResult.Failure ->
                        // Kalender cukup tampil kosong bila gagal dimuat.
                        _state.update {
                            it.copy(monthItems = emptyList(), dayData = emptyMap())
                        }
                }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }
}
