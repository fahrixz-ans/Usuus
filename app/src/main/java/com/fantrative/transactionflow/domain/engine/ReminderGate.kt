package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.Transaction
import java.time.LocalDate

/**
 * Gerbang pengingat harian pukul 21.00:
 * pengingat HANYA dikirim bila belum ada transaksi pada tanggal lokal hari itu.
 * Jika sudah ada transaksi (termasuk transfer), pengingat tidak boleh tampil.
 */
object ReminderGate {

    fun shouldSendDailyReminder(
        transactionsOnDate: List<Transaction>,
        localDate: LocalDate,
    ): Boolean = transactionsOnDate.none { it.date == localDate }

    /** Versi aman untuk data yang belum difilter per tanggal. */
    fun shouldSendDailyReminderFrom(
        allRecentTransactions: List<Transaction>,
        localDate: LocalDate,
    ): Boolean = allRecentTransactions.none { it.date == localDate }
}
