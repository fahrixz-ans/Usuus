package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.domain.model.PeriodType
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionFilter
import com.fantrative.transactionflow.domain.model.TransactionType
import java.time.LocalDate

/** Hasil agregasi laporan. */
data class PeriodSummary(
    val key: String,
    val label: String,
    val income: Long,
    val expense: Long,
) {
    val net: Long get() = income - expense
}

data class CategoryTotal(
    val categoryId: String,
    val categoryName: String,
    val total: Long,
    val percentage: Float,
)

data class AccountTotal(
    val accountId: String,
    val accountName: String,
    val income: Long,
    val expense: Long,
)

data class ReportResult(
    val period: PeriodType,
    val from: LocalDate,
    val to: LocalDate,
    val income: Long,
    val expense: Long,
    val previousIncome: Long,
    val previousExpense: Long,
    val byCategory: List<CategoryTotal>,
    val byAccount: List<AccountTotal>,
    val series: List<PeriodSummary>,
) {
    val net: Long get() = income - expense
    val previousNet: Long get() = previousIncome - previousExpense

    /** Perbandingan periode; null bila periode sebelumnya kosong. */
    val incomeChangePct: Float?
        get() = pctChange(previousIncome, income)
    val expenseChangePct: Float?
        get() = pctChange(previousExpense, expense)

    private fun pctChange(old: Long, new: Long): Float? =
        if (old == 0L) null else (new - old).toFloat() / old * 100f
}

/**
 * Agregator laporan: harian, mingguan, bulanan, tahunan, per kategori, per akun.
 * Murni dan bebas side-effect sehingga mudah diuji.
 */
object ReportAggregator {

    fun periodKeyOf(date: LocalDate, period: PeriodType): String = when (period) {
        PeriodType.DAILY -> date.toString()
        PeriodType.WEEKLY -> DateUtils.dateKey(DateUtils.weekStart(date))
        PeriodType.MONTHLY -> "%04d-%02d".format(date.year, date.monthValue)
        PeriodType.YEARLY -> date.year.toString()
    }

    fun periodLabelOf(date: LocalDate, period: PeriodType): String = when (period) {
        PeriodType.DAILY -> DateUtils.formatForDisplay(date)
        PeriodType.WEEKLY -> {
            val ws = DateUtils.weekStart(date)
            val we = DateUtils.weekEnd(date)
            "${DateUtils.formatForDisplay(ws)} – ${DateUtils.formatForDisplay(we)}"
        }
        PeriodType.MONTHLY -> DateUtils.formatMonthYear(date)
        PeriodType.YEARLY -> date.year.toString()
    }

    fun rangeOf(anchor: LocalDate, period: PeriodType): Pair<LocalDate, LocalDate> =
        when (period) {
            PeriodType.DAILY -> anchor to anchor
            PeriodType.WEEKLY -> DateUtils.weekStart(anchor) to DateUtils.weekEnd(anchor)
            PeriodType.MONTHLY -> DateUtils.monthStart(anchor) to DateUtils.monthEnd(anchor)
            PeriodType.YEARLY -> DateUtils.yearStart(anchor) to DateUtils.yearEnd(anchor)
        }

    fun previousRange(from: LocalDate, to: LocalDate): Pair<LocalDate, LocalDate> {
        val length = DateUtils.daysBetween(from, to) + 1
        val prevEnd = from.minusDays(1)
        val prevStart = prevEnd.minusDays(length - 1)
        // Rentang bulan penuh dibandingkan dengan bulan penuh sebelumnya
        // (kalender), bukan rentang hari yang sama panjang.
        if (from.dayOfMonth == 1 && to == from.plusMonths(1).minusDays(1)) {
            return prevEnd.withDayOfMonth(1) to prevEnd
        }
        return prevStart to prevEnd
    }

    private fun inRange(tx: Transaction, from: LocalDate, to: LocalDate): Boolean =
        !tx.date.isBefore(from) && !tx.date.isAfter(to)

    /** Deret ringkasan per periode dalam rentang. */
    fun series(
        transactions: List<Transaction>,
        from: LocalDate,
        to: LocalDate,
        period: PeriodType,
    ): List<PeriodSummary> {
        val grouped = transactions
            .filter { inRange(it, from, to) }
            .groupBy { periodKeyOf(it.date, period) }
        return grouped.keys.sorted().map { key ->
            val items = grouped[key].orEmpty()
            val (income, expense) = BalanceEngine.incomeExpenseTotals(items)
            val sample = items.first().date
            PeriodSummary(key, periodLabelOf(sample, period), income, expense)
        }
    }

    /** Pengeluaran per kategori (memakai split bila ada, tanpa transfer). */
    fun byCategory(
        transactions: List<Transaction>,
        type: TransactionType,
    ): List<CategoryTotal> {
        val totals = LinkedHashMap<String, Pair<String, Long>>()
        var grand = 0L
        for (tx in transactions) {
            if (tx.type != type) continue
            if (tx.splits.isNotEmpty()) {
                for (split in tx.splits) {
                    val current = totals.getOrPut(split.categoryId) {
                        split.categoryName to 0L
                    }
                    totals[split.categoryId] = current.first to (current.second + split.amount)
                    grand += split.amount
                }
            } else {
                val current = totals.getOrPut(tx.categoryId) { tx.categoryName to 0L }
                totals[tx.categoryId] = current.first to (current.second + tx.amount)
                grand += tx.amount
            }
        }
        return totals.map { (id, pair) ->
            CategoryTotal(
                categoryId = id,
                categoryName = pair.first,
                total = pair.second,
                percentage = if (grand == 0L) 0f else pair.second.toFloat() / grand * 100f,
            )
        }.sortedByDescending { it.total }
    }

    /** Arus kas per akun (pemasukan & pengeluaran, tanpa transfer). */
    fun byAccount(transactions: List<Transaction>): List<AccountTotal> {
        val map = LinkedHashMap<String, Pair<String, Pair<Long, Long>>>()
        for (tx in transactions) {
            if (tx.type == TransactionType.TRANSFER) continue
            val entry = map.getOrPut(tx.accountId) {
                tx.accountName to (0L to 0L)
            }
            val (inc, exp) = entry.second
            map[tx.accountId] = entry.first to when (tx.type) {
                TransactionType.INCOME -> (inc + tx.amount) to exp
                TransactionType.EXPENSE -> inc to (exp + tx.amount)
                TransactionType.TRANSFER -> inc to exp
            }
        }
        return map.map { (id, value) ->
            AccountTotal(id, value.first, value.second.first, value.second.second)
        }
    }

    /** Laporan lengkap satu rentang + pembanding periode sebelumnya. */
    fun report(
        transactions: List<Transaction>,
        anchor: LocalDate,
        period: PeriodType,
    ): ReportResult {
        val (from, to) = rangeOf(anchor, period)
        val (pFrom, pTo) = previousRange(from, to)
        val current = transactions.filter { inRange(it, from, to) }
        val previous = transactions.filter { inRange(it, pFrom, pTo) }
        val (income, expense) = BalanceEngine.incomeExpenseTotals(current)
        val (pIncome, pExpense) = BalanceEngine.incomeExpenseTotals(previous)
        return ReportResult(
            period = period,
            from = from,
            to = to,
            income = income,
            expense = expense,
            previousIncome = pIncome,
            previousExpense = pExpense,
            byCategory = byCategory(current, TransactionType.EXPENSE),
            byAccount = byAccount(current),
            series = series(current, from, to, period),
        )
    }

    /** Terapkan filter lokal (pencarian & nominal) pada daftar transaksi. */
    fun applyFilter(
        transactions: List<Transaction>,
        filter: TransactionFilter,
    ): List<Transaction> = transactions.filter { filter.matches(it) }

    /** Kelompokkan transaksi per tanggal lokal (untuk riwayat & kalender). */
    fun groupByDate(transactions: List<Transaction>): List<DateGroup> {
        return transactions
            .groupBy { it.date }
            .toSortedMap(compareByDescending { it })
            .map { (date, items) ->
                val (income, expense) = BalanceEngine.incomeExpenseTotals(items)
                DateGroup(
                    dateKey = DateUtils.dateKey(date),
                    label = DateUtils.formatForDisplay(date),
                    income = income,
                    expense = expense,
                    items = items.sortedByDescending { it.time },
                )
            }
    }
}

/** Kelompok transaksi per tanggal (riwayat & kalender). */
data class DateGroup(
    val dateKey: String,
    val label: String,
    val income: Long,
    val expense: Long,
    val items: List<Transaction>,
)
