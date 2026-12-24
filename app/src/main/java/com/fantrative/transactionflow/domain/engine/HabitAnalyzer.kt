package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import java.time.LocalDate

/** Hasil analisis kebiasaan keuangan. */
data class HabitReport(
    val topExpenseCategories: List<CategoryTotal>,
    val averageDailyExpense: Long,
    val busiestWeekday: String?,
    val expenseTrendPct: Int?,
    val transactionCount: Int,
    val biggestSingleExpense: Transaction?,
)

/**
 * Analisis kebiasaan keuangan: kategori terbesar, rata-rata belanja harian,
 * pola hari, dan tren dibanding periode sebelumnya.
 */
object HabitAnalyzer {

    fun analyze(
        transactions: List<Transaction>,
        from: LocalDate,
        to: LocalDate,
    ): HabitReport {
        val scoped = transactions.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
        val expenses = scoped.filter { it.type == TransactionType.EXPENSE }
        val days = DateUtils.daysBetween(from, to).coerceAtLeast(1L) + 1L
        val (prevIncome, prevExpense) = run {
            val (pf, pt) = ReportAggregator.previousRange(from, to)
            val prev = transactions.filter { !it.date.isBefore(pf) && !it.date.isAfter(pt) }
            BalanceEngine.incomeExpenseTotals(prev)
        }
        val (_, currentExpense) = BalanceEngine.incomeExpenseTotals(scoped)
        val trend = if (prevExpense == 0L) null
        else ((currentExpense - prevExpense) * 100.0 / prevExpense).toInt()
        val weekdayIdx = expenses.groupBy { it.date.dayOfWeek.value - 1 }
            .maxByOrNull { it.value.sumOf { t -> t.amount } }?.key
        return HabitReport(
            topExpenseCategories = ReportAggregator.byCategory(expenses, TransactionType.EXPENSE)
                .take(5),
            averageDailyExpense = expenses.sumOf { it.amount } / days,
            busiestWeekday = weekdayIdx?.let { DateUtils.DAY_NAMES_ID[it] },
            expenseTrendPct = trend,
            transactionCount = scoped.size,
            biggestSingleExpense = expenses.maxByOrNull { it.amount },
        )
    }
}
