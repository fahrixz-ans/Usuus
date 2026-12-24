package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Pengujian deteksi kemungkinan transaksi duplikat dalam jendela waktu. */
class DuplicateDetectorTest {

    private val now = LocalDateTime.of(2025, 12, 24, 20, 0)
    private fun tx(
        id: String,
        amount: Long,
        type: TransactionType = TransactionType.EXPENSE,
        categoryId: String = "c1",
        name: String = "Kopi",
        date: LocalDate = LocalDate.of(2025, 12, 24),
    ) = Transaction(
        id = id, type = type, amount = amount, categoryId = categoryId,
        name = name, accountId = "a", date = date, time = LocalTime.of(10, 0),
        createdAt = date.atTime(10, 0).atZone(ZoneId.systemDefault())
            .toInstant().toEpochMilli(),
    )

    @Test
    fun `nominal dan kategori sama dalam jendela - duplikat terdeteksi`() {
        val existing = listOf(tx("old", 25_000))
        val candidate = tx("new", 25_000)
        assertNotNull(
            DuplicateDetector.findPossibleDuplicate(candidate, existing, 48, now)
        )
    }

    @Test
    fun `di luar jendela waktu - bukan duplikat`() {
        val existing = listOf(tx("old", 25_000, date = LocalDate.of(2025, 12, 20)))
        val candidate = tx("new", 25_000)
        assertNull(DuplicateDetector.findPossibleDuplicate(candidate, existing, 48, now))
    }

    @Test
    fun `nominal berbeda - bukan duplikat`() {
        val existing = listOf(tx("old", 25_000))
        val candidate = tx("new", 26_000)
        assertNull(DuplicateDetector.findPossibleDuplicate(candidate, existing, 48, now))
    }

    @Test
    fun `transfer tidak pernah ditandai duplikat`() {
        val existing = listOf(tx("old", 25_000, type = TransactionType.TRANSFER))
        val candidate = tx("new", 25_000, type = TransactionType.TRANSFER)
        assertNull(DuplicateDetector.findPossibleDuplicate(candidate, existing, 48, now))
    }

    @Test
    fun `id sama diabaik`() {
        val existing = listOf(tx("same", 25_000))
        val candidate = tx("same", 25_000)
        assertNull(DuplicateDetector.findPossibleDuplicate(candidate, existing, 48, now))
    }
}
