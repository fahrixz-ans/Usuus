package com.fantrative.transactionflow.domain.model

import java.time.LocalDate

enum class AccountType { BALANCE, CASH, BANK, E_WALLET, SAVINGS, OTHER }

/**
 * Akun keuangan pengguna. Dua akun default dibuat otomatis saat pertama kali
 * login: "Saldo" dan "Cash", keduanya dengan saldo awal Rp0.
 *
 * [balanceCurrent] adalah cache tampilan; sumber kebenaran saldo adalah
 * ledger transaksi (lihat BalanceEngine) sehingga dapat diaudit dan dihitung ulang.
 */
data class Account(
    val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val type: AccountType = AccountType.OTHER,
    val balanceStart: Long = 0L,
    val balanceCurrent: Long = 0L,
    val isActive: Boolean = true,
    /** Batas minimum saldo; 0 = peringatan saldo rendah dimatikan untuk akun ini. */
    val lowBalanceThreshold: Long = 0L,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    companion object {
        const val DEFAULT_BALANCE_NAME = "Saldo"
        const val DEFAULT_CASH_NAME = "Cash"
    }
}

/** Titik riwayat perubahan saldo akun (untuk grafik dan audit). */
data class BalancePoint(
    val dateKey: String,
    val date: LocalDate,
    val balance: Long,
    val transactionId: String = "",
)
