package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.PeriodType
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Pengujian agregasi laporan harian/mingguan/bulanan/tahunan dan perbandingan. */
class ReportAggregatorTest {

    private fun tx(amount: Long, type: TransactionType, date: LocalDate, categoryId: String = "c1") =
        Transaction(
            id = "tx-$amount-$type-$date", type = type, amount = amount,
            categoryId = categoryId, categoryName = "Kategori", accountId = "a",
            accountName = "Saldo", date = date, time = LocalTime.NOON,
        )

    @Test
    fun `rentang periode benar`() {
        val anchor = LocalDate.of(2025, 12, 15)
        val (dailyFrom, dailyTo) = ReportAggregator.rangeOf(anchor, PeriodType.DAILY)
        assertEquals(anchor, dailyFrom)
        assertEquals(anchor, dailyTo)

        val (weeklyFrom, weeklyTo) = ReportAggregator.rangeOf(anchor, PeriodType.WEEKLY)
        assertEquals(LocalDate.of(2025, 12, 15), weeklyFrom) // Senin
        assertEquals(LocalDate.of(2025, 12, 21), weeklyTo)   // Minggu

        val (monthlyFrom, monthlyTo) = ReportAggregator.rangeOf(anchor, PeriodType.MONTHLY)
        assertEquals(LocalDate.of(2025, 12, 1), monthlyFrom)
        assertEquals(LocalDate.of(2025, 12, 31), monthlyTo)
    }

    @Test
    fun `laporan bulanan menghitung pemasukan pengeluaran dan pembanding`() {
        val anchor = LocalDate.of(2025, 12, 15)
        val transactions = listOf(
            tx(1_000_000, TransactionType.INCOME, LocalDate.of(2025, 12, 5)),
            tx(300_000, TransactionType.EXPENSE, LocalDate.of(2025, 12, 10)),
            tx(200_000, TransactionType.EXPENSE, LocalDate.of(2025, 12, 20)),
            // November (periode pembanding)
            tx(900_000, TransactionType.INCOME, LocalDate.of(2025, 11, 5)),
            tx(100_000, TransactionType.EXPENSE, LocalDate.of(2025, 11, 6)),
        )
        val report = ReportAggregator.report(transactions, anchor, PeriodType.MONTHLY)
        assertEquals(1_000_000, report.income)
        assertEquals(500_000, report.expense)
        assertEquals(500_000, report.net)
        assertEquals(900_000, report.previousIncome)
        assertEquals(100_000, report.previousExpense)
    }

    @Test
    fun `pengeluaran per kategori terurut menurun`() {
        val anchor = LocalDate.of(2025, 12, 15)
        val transactions = listOf(
            tx(100_000, TransactionType.EXPENSE, anchor, "c1"),
            tx(300_000, TransactionType.EXPENSE, anchor, "c2"),
            tx(200_000, TransactionType.EXPENSE, anchor, "c2"),
        )
        val totals = ReportAggregator.byCategory(transactions, TransactionType.EXPENSE)
        assertEquals("c2", totals.first().categoryId)
        assertEquals(500_000, totals.first().total)
        assertEquals(83.33, totals.first().percentage.toDouble(), 0.01)
        assertEquals(16.67, totals[1].percentage.toDouble(), 0.01)
    }

    @Test
    fun `pengelompokan per tanggal menurun`() {
        val groups = ReportAggregator.groupByDate(
            listOf(
                tx(50, TransactionType.EXPENSE, LocalDate.of(2025, 12, 1)),
                tx(70, TransactionType.INCOME, LocalDate.of(2025, 12, 2)),
                tx(30, TransactionType.EXPENSE, LocalDate.of(2025, 12, 1)),
            )
        )
        assertEquals(2, groups.size)
        val first = groups.first()
        assertEquals("2025-12-02", first.dateKey)
        assertEquals(70, first.income)
        assertEquals(0, first.expense)
        assertEquals(80, groups[1].income + groups[1].expense)
    }

    @Test
    fun `perbandingan periode sebelumnya benar`() {
        val (pFrom, pTo) = ReportAggregator.previousRange(
            LocalDate.of(2025, 12, 1), LocalDate.of(2025, 12, 31)
        )
        assertEquals(LocalDate.of(2025, 11, 1), pFrom)
        assertEquals(LocalDate.of(2025, 11, 30), pTo)
    }
}
