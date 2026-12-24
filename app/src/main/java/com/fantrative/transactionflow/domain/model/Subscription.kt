package com.fantrative.transactionflow.domain.model

import java.time.LocalDate

enum class BillingCycle { WEEKLY, MONTHLY, YEARLY }

/** Langganan berbayar berulang (pelacak langganan + pengingat perpanjangan). */
data class Subscription(
    val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val amount: Long = 0L,
    val cycle: BillingCycle = BillingCycle.MONTHLY,
    val nextBillingDate: LocalDate = LocalDate.now(),
    val remindDaysBefore: Int = 3,
    val categoryId: String = "",
    val isActive: Boolean = true,
    val note: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    fun nextDateAfter(date: LocalDate): LocalDate = when (cycle) {
        BillingCycle.WEEKLY -> date.plusWeeks(1)
        BillingCycle.MONTHLY -> date.plusMonths(1)
        BillingCycle.YEARLY -> date.plusYears(1)
    }
}
