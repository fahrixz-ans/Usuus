package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.domain.model.Budget
import com.fantrative.transactionflow.domain.model.BudgetAlertLevel
import com.fantrative.transactionflow.domain.model.BudgetPeriod
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import java.time.LocalDate

/**
 * Evaluasi anggaran: pengeluaran dalam periode, level peringatan 75/90/100,
 * dan pencegahan notifikasi berulang (hanya saat level NAIK atau periode baru).
 */
object BudgetEvaluator {

    /** Kunci periode aktif (menjadi bagian dari identitas peringatan). */
    fun periodKey(period: BudgetPeriod, anchor: LocalDate): String = when (period) {
        BudgetPeriod.DAILY -> "D:${anchor}"
        BudgetPeriod.WEEKLY -> "W:${DateUtils.dateKey(DateUtils.weekStart(anchor))}"
        BudgetPeriod.MONTHLY -> "M:%04d-%02d".format(anchor.year, anchor.monthValue)
    }

    /** Total pengeluaran untuk anggaran pada periode yang memuat [anchor]. */
    fun spentForBudget(
        transactions: List<Transaction>,
        budget: Budget,
        anchor: LocalDate,
    ): Long {
        val (from, to) = when (budget.period) {
            BudgetPeriod.DAILY -> anchor to anchor
            BudgetPeriod.WEEKLY -> DateUtils.weekStart(anchor) to DateUtils.weekEnd(anchor)
            BudgetPeriod.MONTHLY -> DateUtils.monthStart(anchor) to DateUtils.monthEnd(anchor)
        }
        return transactions
            .filter { tx ->
                tx.type == TransactionType.EXPENSE &&
                    !tx.date.isBefore(from) && !tx.date.isAfter(to)
            }
            .sumOf { tx ->
                if (tx.splits.isNotEmpty()) {
                    // Pembagian pengeluaran: kategori dihitung per bagian,
                    // bukan dari kategori induk transaksi.
                    tx.splits
                        .filter { budget.categoryId == null || it.categoryId == budget.categoryId }
                        .sumOf { it.amount }
                } else if (budget.categoryId == null || tx.categoryId == budget.categoryId) {
                    tx.amount
                } else {
                    0L
                }
            }
    }

    /** Level berdasarkan persentase terpakai. */
    fun alertLevel(spent: Long, limit: Long): BudgetAlertLevel = when {
        limit <= 0L -> BudgetAlertLevel.NONE
        spent >= limit -> BudgetAlertLevel.P100
        spent >= limit * 9 / 10 -> BudgetAlertLevel.P90
        spent >= limit * 3 / 4 -> BudgetAlertLevel.P75
        else -> BudgetAlertLevel.NONE
    }

    /**
     * Apakah peringatan perlu dikirim? Hanya bila:
     * level baru lebih tinggi dari level terakhir, ATAU periode berganti
     * dan level sudah melewati ambang. Mencegah notifikasi ganda.
     */
    fun shouldNotify(
        newLevel: BudgetAlertLevel,
        budget: Budget,
        anchor: LocalDate,
    ): Boolean {
        if (newLevel == BudgetAlertLevel.NONE) return false
        val currentPeriodKey = periodKey(budget.period, anchor)
        val isNewPeriod = budget.lastAlertPeriodKey != currentPeriodKey
        if (isNewPeriod) return true
        return newLevel.ordinal > budget.lastAlertLevel.ordinal
    }
}
