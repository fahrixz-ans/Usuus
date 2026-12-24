package com.fantrative.transactionflow.domain.model

import java.time.LocalDate

enum class SavingsReminder { NONE, WEEKLY, MONTHLY, CUSTOM }

/**
 * Target tabungan. Ini data PERENCANAAN: tidak mengurangi saldo aktual
 * kecuali pengguna benar-benar mencatat perpindahan uang (transfer) sendiri.
 */
data class SavingsGoal(
    val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val targetAmount: Long = 0L,
    val savedAmount: Long = 0L,
    val targetDate: LocalDate? = null,
    val reminder: SavingsReminder = SavingsReminder.NONE,
    /** Hari ke-N untuk pengingat kustom (1-28). */
    val customDay: Int = 1,
    val isActive: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    val isCompleted: Boolean get() = targetAmount > 0 && savedAmount >= targetAmount
}

/** Riwayat kontribusi target tabungan. */
data class SavingsContribution(
    val id: String = "",
    val goalId: String = "",
    val amount: Long = 0L,
    val date: LocalDate = LocalDate.now(),
    val note: String = "",
    /** ID transaksi nyata bila kontribusi diikuti pencatatan transfer ke akun. */
    val linkedTransactionId: String = "",
    val createdAt: Long = 0L,
)
