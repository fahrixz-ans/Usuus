package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/**
 * Pengujian gerbang pengingat 21.00:
 * pengingat TIDAK boleh tampil bila sudah ada transaksi pada tanggal lokal.
 */
class ReminderGateTest {

    private val today = LocalDate.of(2025, 12, 24)
    private fun tx(date: LocalDate, type: TransactionType = TransactionType.EXPENSE) =
        Transaction(
            id = "tx-$date-$type", type = type, amount = 10_000,
            accountId = "a", date = date, time = LocalTime.of(8, 0),
        )

    @Test
    fun `belum ada transaksi - kirim pengingat`() {
        assertEquals(true, ReminderGate.shouldSendDailyReminder(emptyList(), today))
    }

    @Test
    fun `sudah ada transaksi hari ini - JANGAN kirim pengingat`() {
        val transactions = listOf(tx(today))
        assertEquals(false, ReminderGate.shouldSendDailyReminder(transactions, today))
    }

    @Test
    fun `transaksi transfer hari ini juga dianggap sudah mencatat`() {
        val transactions = listOf(tx(today, TransactionType.TRANSFER))
        assertEquals(false, ReminderGate.shouldSendDailyReminder(transactions, today))
    }

    @Test
    fun `transaksi kemarin saja tetap mengirim pengingat hari ini`() {
        val transactions = listOf(tx(today.minusDays(1)))
        assertEquals(true, ReminderGate.shouldSendDailyReminder(transactions, today))
    }

    @Test
    fun `versi data mentah konsisten`() {
        val raw = listOf(tx(today.minusDays(1)), tx(today.minusDays(2)))
        assertEquals(true, ReminderGate.shouldSendDailyReminderFrom(raw, today))
        assertNull(raw.firstOrNull { it.date == today })
    }
}
