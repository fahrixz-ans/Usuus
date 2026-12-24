package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import java.time.YearMonth

/** Ringkasan penutupan bulanan (snapshot yang bisa disimpan sebagai arsip). */
data class MonthCloseSnapshot(
    val monthKey: String,
    val label: String,
    val income: Long,
    val expense: Long,
    val net: Long,
    val endingBalances: Map<String, Long>,
    val topExpenseCategories: List<CategoryTotal>,
    val transactionCount: Int,
)

object MonthClose {

    fun snapshot(
        month: YearMonth,
        accounts: List<Account>,
        transactions: List<Transaction>,
    ): MonthCloseSnapshot {
        val scoped = transactions.filter {
            it.date.year == month.year && it.date.monthValue == month.monthValue
        }
        val (income, expense) = BalanceEngine.incomeExpenseTotals(scoped)
        val balances = BalanceEngine.computeBalances(accounts, transactions)
        return MonthCloseSnapshot(
            monthKey = "%04d-%02d".format(month.year, month.monthValue),
            label = "${com.fantrative.transactionflow.core.DateUtils.MONTH_NAMES_ID[month.monthValue - 1]} ${month.year}",
            income = income,
            expense = expense,
            net = income - expense,
            endingBalances = balances,
            topExpenseCategories = ReportAggregator.byCategory(scoped, TransactionType.EXPENSE)
                .take(5),
            transactionCount = scoped.size,
        )
    }
}
