package com.fantrative.transactionflow.domain.model

import java.time.LocalDate

enum class BillStatus { UNPAID, PAID }

/**
 * Tagihan bulanan berulang berdasarkan tanggal jatuh tempo.
 * Pengingat dikirim sebelum jatuh tempo (default 3 hari, dapat diatur)
 * dan pada tanggal jatuh tempo.
 */
data class Bill(
    val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val amount: Long = 0L,
    /** Hari ke-N setiap bulan (1-31). */
    val dueDayOfMonth: Int = 1,
    val remindDaysBefore: Int = 3,
    val remindOnDueDate: Boolean = true,
    /** Akun & kategori opsional untuk pencatatan cepat saat tagihan dibayar. */
    val autoAccountId: String = "",
    val autoCategoryId: String = "",
    val isActive: Boolean = true,
    /** "yyyy-MM" periode terakhir yang sudah ditandai lunas. */
    val lastPaidPeriod: String = "",
    val note: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    fun dueDateForMonth(anchor: LocalDate): LocalDate {
        val yearMonth = java.time.YearMonth.from(anchor)
        val day = dueDayOfMonth.coerceIn(1, yearMonth.lengthOfMonth())
        return yearMonth.atDay(day)
    }

    fun statusForPeriod(anchor: LocalDate): BillStatus =
        if (lastPaidPeriod == anchor.year.toString() +
            "-%02d".format(anchor.monthValue)
        ) {
            BillStatus.PAID
        } else {
            BillStatus.UNPAID
        }
}
