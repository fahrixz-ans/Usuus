package com.fantrative.transactionflow.domain.model

import java.time.LocalDate

enum class Frequency { DAILY, WEEKLY, MONTHLY }

enum class DebtStatus { ACTIVE, PAID }

/**
 * Utang (kewajiban saya kepada pihak lain).
 * Penerimaan pinjaman BUKAN pemasukan biasa; pencatatan pembayaran
 * memakai transaksi tersendiri agar tidak ada penghitungan ganda.
 */
data class Debt(
    val id: String = "",
    val ownerId: String = "",
    val personName: String = "",
    val amountOriginal: Long = 0L,
    val amountRemaining: Long = 0L,
    val dueDate: LocalDate? = null,
    /** Cicilan: nominal per cicilan dan frekuensinya; 0 = tanpa cicilan. */
    val installmentAmount: Long = 0L,
    val installmentFrequency: Frequency = Frequency.MONTHLY,
    val status: DebtStatus = DebtStatus.ACTIVE,
    val note: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

data class DebtPayment(
    val id: String = "",
    val debtId: String = "",
    val amount: Long = 0L,
    val date: LocalDate = LocalDate.now(),
    val note: String = "",
    /** ID transaksi pengeluaran nyata yang tercatat saat membayar. */
    val linkedTransactionId: String = "",
    val createdAt: Long = 0L,
)
