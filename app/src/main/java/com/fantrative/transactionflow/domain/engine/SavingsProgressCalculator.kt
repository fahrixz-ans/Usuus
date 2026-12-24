package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.SavingsGoal
import java.time.LocalDate

/** Kalkulator progres target tabungan (data perencanaan, bukan saldo nyata). */
object SavingsProgressCalculator {

    fun progressPercent(goal: SavingsGoal): Int {
        if (goal.targetAmount <= 0L) return 0
        return ((goal.savedAmount * 100f) / goal.targetAmount).toInt().coerceIn(0, 100)
    }

    fun remaining(goal: SavingsGoal): Long =
        (goal.targetAmount - goal.savedAmount).coerceAtLeast(0L)

    fun isCompleted(goal: SavingsGoal): Boolean =
        goal.targetAmount > 0L && goal.savedAmount >= goal.targetAmount

    /** Estimasi tanggal tercapai berdasarkan rata-rata kontribusi per minggu. */
    fun projectedDate(
        goal: SavingsGoal,
        weeklyContribution: Long,
        today: LocalDate,
    ): LocalDate? {
        if (weeklyContribution <= 0L) return null
        val remaining = remaining(goal)
        if (remaining == 0L) return today
        val weeks = (remaining + weeklyContribution - 1) / weeklyContribution
        return today.plusWeeks(weeks)
    }
}
