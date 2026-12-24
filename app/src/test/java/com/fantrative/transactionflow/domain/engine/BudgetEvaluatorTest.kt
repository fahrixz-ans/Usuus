package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.Budget
import com.fantrative.transactionflow.domain.model.BudgetAlertLevel
import com.fantrative.transactionflow.domain.model.BudgetPeriod
import com.fantrative.transactionflow.domain.model.SplitPart
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Pengujian level peringatan anggaran 75/90/100 dan anti-notifikasi ganda. */
class BudgetEvaluatorTest {

    private val anchor = LocalDate.of(2025, 12, 15)
    private fun expense(amount: Long, date: LocalDate, categoryId: String = "c1") =
        Transaction(
            id = "e-$amount-$date", type = TransactionType.EXPENSE, amount = amount,
            categoryId = categoryId, accountId = "a", date = date, time = LocalTime.NOON,
        )

    @Test
    fun `level peringatan sesuai persentase`() {
        assertEquals(BudgetAlertLevel.NONE, BudgetEvaluator.alertLevel(74, 100))
        assertEquals(BudgetAlertLevel.P75, BudgetEvaluator.alertLevel(75, 100))
        assertEquals(BudgetAlertLevel.P75, BudgetEvaluator.alertLevel(89, 100))
        assertEquals(BudgetAlertLevel.P90, BudgetEvaluator.alertLevel(90, 100))
        assertEquals(BudgetAlertLevel.P90, BudgetEvaluator.alertLevel(99, 100))
        assertEquals(BudgetAlertLevel.P100, BudgetEvaluator.alertLevel(100, 100))
        assertEquals(BudgetAlertLevel.P100, BudgetEvaluator.alertLevel(150, 100))
        assertEquals(BudgetAlertLevel.NONE, BudgetEvaluator.alertLevel(50, 0))
    }

    @Test
    fun `pengeluaran dihitung dalam rentang periode`() {
        val budget = Budget(id = "b1", period = BudgetPeriod.MONTHLY, amountLimit = 500_000)
        val transactions = listOf(
            expense(200_000, anchor),              // dalam bulan
            expense(300_000, anchor.plusDays(1)),  // dalam bulan
            expense(999_999, anchor.plusMonths(1)), // luar bulan
            expense(100, LocalDate.of(2025, 11, 20)), // luar bulan
        )
        assertEquals(500_000, BudgetEvaluator.spentForBudget(transactions, budget, anchor))
    }

    @Test
    fun `anggaran per kategori hanya menghitung kategori tsb`() {
        val budget = Budget(
            id = "b2", period = BudgetPeriod.MONTHLY, amountLimit = 100_000,
            categoryId = "c1",
        )
        val transactions = listOf(
            expense(60_000, anchor, categoryId = "c1"),
            expense(70_000, anchor, categoryId = "c2"),
        )
        assertEquals(60_000, BudgetEvaluator.spentForBudget(transactions, budget, anchor))
    }

    @Test
    fun `split pengeluaran dihitung per bagian`() {
        val budget = Budget(
            id = "b3", period = BudgetPeriod.MONTHLY, amountLimit = 200_000,
            categoryId = "c1",
        )
        val split = Transaction(
            id = "s1", type = TransactionType.EXPENSE, amount = 150_000,
            categoryId = "c-lama", accountId = "a",
            date = anchor, time = LocalTime.NOON,
            splits = listOf(
                SplitPart(categoryId = "c1", categoryName = "Makanan", amount = 90_000),
                SplitPart(categoryId = "c2", categoryName = "Transport", amount = 60_000),
            ),
        )
        assertEquals(90_000, BudgetEvaluator.spentForBudget(listOf(split), budget, anchor))
    }

    @Test
    fun `notifikasi hanya saat level naik atau periode baru`() {
        val budget = Budget(
            id = "b4", period = BudgetPeriod.MONTHLY, amountLimit = 100_000,
            lastAlertPeriodKey = BudgetEvaluator.periodKey(BudgetPeriod.MONTHLY, anchor),
            lastAlertLevel = BudgetAlertLevel.P75,
        )
        // Level sama -> jangan beri tahu lagi.
        assertFalse(BudgetEvaluator.shouldNotify(BudgetAlertLevel.P75, budget, anchor))
        // Level naik -> beri tahu.
        assertTrue(BudgetEvaluator.shouldNotify(BudgetAlertLevel.P90, budget, anchor))
        // Periode baru (kunci beda) -> boleh beri tahu lagi.
        val nextMonth = anchor.plusMonths(1)
        assertTrue(BudgetEvaluator.shouldNotify(BudgetAlertLevel.P75, budget, nextMonth))
    }

    @Test
    fun `kunci periode harian mingguan bulanan berbeda`() {
        val weekStartKey = BudgetEvaluator.periodKey(BudgetPeriod.WEEKLY, anchor)
        val monthKey = BudgetEvaluator.periodKey(BudgetPeriod.MONTHLY, anchor)
        val dayKey = BudgetEvaluator.periodKey(BudgetPeriod.DAILY, anchor)
        assertTrue(weekStartKey.startsWith("W:"))
        assertTrue(monthKey.startsWith("M:"))
        assertTrue(dayKey.startsWith("D:"))
    }
}
