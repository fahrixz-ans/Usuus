package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.Debt
import com.fantrative.transactionflow.domain.model.DebtStatus
import com.fantrative.transactionflow.domain.model.Frequency
import com.fantrative.transactionflow.domain.model.Receivable
import com.fantrative.transactionflow.domain.model.ReceivableStatus
import java.time.LocalDate

/** Kalkulator utang, piutang, dan cicilan. */
object DebtCalculator {

    fun statusOf(amountRemaining: Long): DebtStatus =
        if (amountRemaining <= 0L) DebtStatus.PAID else DebtStatus.ACTIVE

    fun remainingAfter(amountOriginal: Long, paid: Long): Long =
        (amountOriginal - paid).coerceAtLeast(0L)

    /** Tanggal cicilan berikutnya (relatif terhadap tanggal jatuh tempo / hari ini). */
    fun nextInstallmentDate(debt: Debt, today: LocalDate): LocalDate? {
        if (debt.installmentAmount <= 0L || debt.amountRemaining <= 0L) return null
        val base = debt.dueDate
        var next = base ?: today
        while (next.isBefore(today)) {
            next = when (debt.installmentFrequency) {
                Frequency.DAILY -> next.plusDays(1)
                Frequency.WEEKLY -> next.plusWeeks(1)
                Frequency.MONTHLY -> next.plusMonths(1)
            }
        }
        return next
    }

    /** Jadwal pelunasan cicilan yang disarankan. */
    fun suggestSchedule(debt: Debt, today: LocalDate): List<Pair<LocalDate, Long>> {
        if (debt.installmentAmount <= 0L || debt.amountRemaining <= 0L) return emptyList()
        val schedule = mutableListOf<Pair<LocalDate, Long>>()
        var remaining = debt.amountRemaining
        var date = debt.dueDate ?: today
        while (date.isBefore(today)) {
            date = when (debt.installmentFrequency) {
                Frequency.DAILY -> date.plusDays(1)
                Frequency.WEEKLY -> date.plusWeeks(1)
                Frequency.MONTHLY -> date.plusMonths(1)
            }
        }
        while (remaining > 0L) {
            val pay = minOf(debt.installmentAmount, remaining)
            schedule.add(date to pay)
            remaining -= pay
            date = when (debt.installmentFrequency) {
                Frequency.DAILY -> date.plusDays(1)
                Frequency.WEEKLY -> date.plusWeeks(1)
                Frequency.MONTHLY -> date.plusMonths(1)
            }
        }
        return schedule
    }

    fun totalOutstandingDebt(debts: List<Debt>): Long =
        debts.filter { it.status == DebtStatus.ACTIVE }.sumOf { it.amountRemaining }

    fun totalOutstandingReceivable(receivables: List<Receivable>): Long =
        receivables.filter { it.status == ReceivableStatus.ACTIVE }
            .sumOf { it.amountRemaining }
}
