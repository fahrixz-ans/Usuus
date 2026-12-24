package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import java.time.LocalDate

/**
 * Rekomendasi anggaran berdasarkan riwayat pengeluaran:
 * rata-rata pengeluaran bulanan × 1,1 (margin 10%), dibulatkan ke 10.000 terdekat.
 */
object BudgetRecommender {

    fun recommendMonthlyLimit(
        transactions: List<Transaction>,
        monthsLookback: Int = 3,
        anchor: LocalDate = LocalDate.now(),
    ): Long? {
        require(monthsLookback > 0) { "monthsLookback harus > 0" }
        val months = (0 until monthsLookback).map { anchor.minusMonths(it.toLong()) }
        val monthlyExpenses = months.map { month ->
            transactions
                .filter {
                    it.type == TransactionType.EXPENSE &&
                        it.date.year == month.year &&
                        it.date.monthValue == month.monthValue
                }
                .sumOf { it.amount }
        }.filter { it > 0L }
        if (monthlyExpenses.isEmpty()) return null
        val average = monthlyExpenses.average()
        val withMargin = (average * 1.1).toLong()
        return (withMargin / 10_000L) * 10_000L
    }
}
