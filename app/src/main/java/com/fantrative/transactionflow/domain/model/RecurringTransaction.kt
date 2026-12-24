package com.fantrative.transactionflow.domain.model

import java.time.LocalDate

/**
 * Transaksi berulang (template). TIDAK PERNAH memengaruhi saldo sebelum
 * pengguna mengonfirmasi realisasinya (sesuai kebijakan: transaksi terjadwal
 * bukan transaksi aktual).
 */
data class RecurringTransaction(
    val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val type: TransactionType = TransactionType.EXPENSE,
    val amount: Long = 0L,
    val categoryId: String = "",
    val categoryName: String = "",
    val accountId: String = "",
    val accountName: String = "",
    val note: String = "",
    val frequency: Frequency = Frequency.MONTHLY,
    val nextRunDate: LocalDate = LocalDate.now(),
    val lastRunDate: LocalDate? = null,
    val isActive: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    fun nextDateAfter(date: LocalDate): LocalDate = when (frequency) {
        Frequency.DAILY -> date.plusDays(1)
        Frequency.WEEKLY -> date.plusWeeks(1)
        Frequency.MONTHLY -> date.plusMonths(1)
    }
}
