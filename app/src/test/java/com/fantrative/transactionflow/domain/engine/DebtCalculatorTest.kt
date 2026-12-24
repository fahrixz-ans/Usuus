package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.Debt
import com.fantrative.transactionflow.domain.model.DebtStatus
import com.fantrative.transactionflow.domain.model.Frequency
import com.fantrative.transactionflow.domain.model.Receivable
import com.fantrative.transactionflow.domain.model.ReceivableStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Pengujian kalkulator utang, piutang, dan cicilan. */
class DebtCalculatorTest {

    private val today = LocalDate.of(2025, 12, 24)

    @Test
    fun `status lunas saat sisa nol`() {
        assertEquals(DebtStatus.PAID, DebtCalculator.statusOf(0))
        assertEquals(DebtStatus.ACTIVE, DebtCalculator.statusOf(1))
    }

    @Test
    fun `sisa setelah pembayaran tidak negatif`() {
        assertEquals(0, DebtCalculator.remainingAfter(100_000, 150_000))
        assertEquals(40_000, DebtCalculator.remainingAfter(100_000, 60_000))
    }

    @Test
    fun `jadwal cicilan menutup seluruh sisa`() {
        val debt = Debt(
            id = "d1", personName = "Teman",
            amountOriginal = 1_000_000, amountRemaining = 1_000_000,
            dueDate = LocalDate.of(2025, 12, 25),
            installmentAmount = 300_000, installmentFrequency = Frequency.MONTHLY,
        )
        val schedule = DebtCalculator.suggestSchedule(debt, today)
        assertEquals(4, schedule.size) // 300+300+300+100
        assertEquals(1_000_000L, schedule.sumOf { it.second })
    }

    @Test
    fun `total piutang hanya status aktif`() {
        val receivables = listOf(
            Receivable(id = "r1", personName = "A", amountOriginal = 100, amountRemaining = 60),
            Receivable(
                id = "r2", personName = "B", amountOriginal = 100, amountRemaining = 0,
                status = ReceivableStatus.PAID,
            ),
        )
        assertEquals(60, DebtCalculator.totalOutstandingReceivable(receivables))
    }

    @Test
    fun `cicilan berikutnya tidak di masa lalu`() {
        val debt = Debt(
            id = "d2", personName = "Teman",
            amountOriginal = 900_000, amountRemaining = 900_000,
            dueDate = LocalDate.of(2025, 6, 25),
            installmentAmount = 300_000, installmentFrequency = Frequency.MONTHLY,
        )
        val next = DebtCalculator.nextInstallmentDate(debt, today)
        assertTrue(next != null && !next!!.isBefore(today))
    }
}
