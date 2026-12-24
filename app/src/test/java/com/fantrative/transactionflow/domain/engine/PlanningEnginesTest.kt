package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Debt
import com.fantrative.transactionflow.domain.model.Receivable
import com.fantrative.transactionflow.domain.model.SavingsGoal
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Pengujian kalkulator tabungan, rekomendasi anggaran, dan net worth. */
class PlanningEnginesTest {

    // ---------------- SavingsProgressCalculator ----------------

    @Test
    fun `progres tabungan dan sisa`() {
        val goal = SavingsGoal(
            id = "g1", name = "Laptop",
            targetAmount = 10_000_000, savedAmount = 2_500_000,
        )
        assertEquals(25, SavingsProgressCalculator.progressPercent(goal))
        assertEquals(7_500_000, SavingsProgressCalculator.remaining(goal))
        assertEquals(false, SavingsProgressCalculator.isCompleted(goal))
        assertEquals(true, SavingsProgressCalculator.isCompleted(goal.copy(savedAmount = 10_000_000)))
        // Tidak pernah melebihi 100%.
        assertEquals(100, SavingsProgressCalculator.progressPercent(goal.copy(savedAmount = 99_000_000)))
    }

    @Test
    fun `estimasi tanggal tercapai`() {
        val goal = SavingsGoal(targetAmount = 1_000_000, savedAmount = 400_000)
        val projected = SavingsProgressCalculator.projectedDate(
            goal, weeklyContribution = 100_000, today = LocalDate.of(2025, 12, 1),
        )
        // Sisa 600rb / 100rb per minggu = 6 minggu.
        assertEquals(LocalDate.of(2026, 1, 12), projected)
        assertNull(
            SavingsProgressCalculator.projectedDate(goal, weeklyContribution = 0, today = LocalDate.now())
        )
    }

    // ---------------- BudgetRecommender ----------------

    @Test
    fun `rekomendasi anggaran rata-rata ditambah margin`() {
        fun expense(amount: Long, month: Int) = Transaction(
            id = "e-$amount-$month", type = TransactionType.EXPENSE, amount = amount,
            accountId = "a", date = LocalDate.of(2025, month, 10), time = LocalTime.NOON,
        )
        val transactions = listOf(
            expense(1_000_000, 10), expense(2_000_000, 11), expense(3_000_000, 12),
        )
        // Rata-rata 2jt x 1,1 = 2,2jt -> dibulatkan ke 10.000.
        assertEquals(
            2_200_000L,
            BudgetRecommender.recommendMonthlyLimit(
                transactions, anchor = LocalDate.of(2025, 12, 25)
            ),
        )
    }

    @Test
    fun `tanpa data - tidak ada rekomendasi`() {
        assertNull(BudgetRecommender.recommendMonthlyLimit(emptyList()))
    }

    // ---------------- NetWorthCalculator ----------------

    @Test
    fun `net worth = aset - utang, piutang terpisah`() {
        val accounts = listOf(
            Account(id = "a1", name = "Saldo", balanceCurrent = 5_000_000, isActive = true),
            Account(id = "a2", name = "Cash", balanceCurrent = 500_000, isActive = true),
            Account(id = "a3", name = "Lama", balanceCurrent = 999_999, isActive = false),
        )
        val debts = listOf(
            Debt(id = "d1", personName = "A", amountOriginal = 2_000_000, amountRemaining = 1_000_000),
            Debt(id = "d2", personName = "B", amountOriginal = 500, amountRemaining = 0), // lunas
        )
        val receivables = listOf(
            Receivable(id = "r1", personName = "C", amountOriginal = 700, amountRemaining = 300),
        )
        val result = NetWorthCalculator.compute(
            accounts,
            accounts.associate { it.id to it.balanceCurrent },
            debts,
            receivables,
        )
        assertEquals(5_500_000, result.assets)     // akun nonaktif tidak dihitung
        assertEquals(1_000_000, result.liabilities) // utang lunas tidak dihitung
        assertEquals(300, result.receivables)
        assertEquals(4_500_000, result.netWorth)
        assertEquals(4_500_300, result.netPosition)
    }
}
