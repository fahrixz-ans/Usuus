package com.fantrative.transactionflow.domain.model

import java.time.LocalDate

enum class ReceivableStatus { ACTIVE, PAID }

/** Piutang (uang saya yang dipinjam pihak lain), mendukung pembayaran sebagian. */
data class Receivable(
    val id: String = "",
    val ownerId: String = "",
    val personName: String = "",
    val amountOriginal: Long = 0L,
    val amountRemaining: Long = 0L,
    val dueDate: LocalDate? = null,
    val status: ReceivableStatus = ReceivableStatus.ACTIVE,
    val note: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

data class ReceivablePayment(
    val id: String = "",
    val receivableId: String = "",
    val amount: Long = 0L,
    val date: LocalDate = LocalDate.now(),
    val note: String = "",
    /** ID transaksi pemasukan nyata saat piutang diterima. */
    val linkedTransactionId: String = "",
    val createdAt: Long = 0L,
)
