package com.fantrative.transactionflow.statement

import com.fantrative.transactionflow.domain.statement.ColumnMapping
import com.fantrative.transactionflow.domain.statement.DuplicateMatcher
import com.fantrative.transactionflow.domain.statement.ImportedStatementRow
import com.fantrative.transactionflow.domain.statement.RowParseStatus
import com.fantrative.transactionflow.domain.statement.StatementColumnDetector
import com.fantrative.transactionflow.domain.statement.StatementDirection
import com.fantrative.transactionflow.domain.statement.StatementLineParser
import com.fantrative.transactionflow.domain.statement.StatementTableParser
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Pengujian: deteksi kolom otomatis, parser tabel (arah debit/kredit TIDAK
 * boleh terbalik — addendum E), parser baris PDF/OCR, dan deteksi duplikat
 * berlapis (addendum F).
 */
class StatementTableAndDuplicateTest {

    // ---------------------------------------------------- deteksi kolom

    @Test
    fun `deteksi kolom dari header indonesia`() {
        val header = listOf("Tanggal", "Keterangan", "Debit", "Kredit", "Saldo")
        val samples = listOf(
            listOf("01/12/2026", "TRANSFER TOKO B", "150.000", "", "350.000"),
            listOf("02/12/2026", "GAJI DESEMBER", "", "5.000.000", "5.350.000"),
            listOf("03/12/2026", "BELANJA ONLINE", "75.500", "", "5.274.500"),
        )
        val mapping = StatementColumnDetector.detect(header, samples)
        assertNotNull(mapping)
        assertEquals(0, mapping!!.date)
        assertEquals(1, mapping.description)
        assertEquals(2, mapping.debit)
        assertEquals(3, mapping.credit)
    }

    @Test
    fun `deteksi kolom dari header inggris`() {
        val header = listOf("Transaction Date", "Description", "Amount", "Type", "Reference")
        val samples = listOf(
            listOf("2026-12-01", "Coffee shop", "-45.50", "DB", "REF-001"),
            listOf("2026-12-02", "Salary", "5.000.000", "CR", "REF-002"),
            listOf("2026-12-03", "Groceries", "-120.000", "DB", "REF-003"),
        )
        val mapping = StatementColumnDetector.detect(header, samples)
        assertNotNull(mapping)
        assertEquals(0, mapping!!.date)
        assertEquals(1, mapping.description)
        assertEquals(2, mapping.amount)
        assertEquals(3, mapping.type)
    }

    @Test
    fun `header tak dikenal dengan data jelas tetap terdeteksi via sniffing`() {
        val header = listOf("Kolom A", "Kolom B", "Kolom C", "Kolom D")
        val samples = listOf(
            listOf("01/12/2026", "TRANSFER TOKO B", "", "150.000"),
            listOf("02/12/2026", "GAJI DESEMBER", "", "5.000.000"),
            listOf("03/12/2026", "BELANJA ONLINE", "", "75.500"),
            listOf("04/12/2026", "KOPIDAR WARKOP", "", "18.000"),
        )
        val mapping = StatementColumnDetector.detect(header, samples)
        assertNotNull(mapping)
        assertEquals(0, mapping!!.date)
        assertTrue(mapping.amount == 3 || mapping.credit == 3)
    }

    @Test
    fun `kolom acak tanpa pola menghasilkan null agar pakai pemetaan manual`() {
        val header = listOf("Alpha", "Beta", "Gamma")
        val samples = listOf(
            listOf("merah", "kuning", "hijau"),
            listOf("biru", "jingga", "ungu"),
        )
        assertNull(StatementColumnDetector.detect(header, samples))
    }

    // --------------------------------------------------- parser tabel

    @Test
    fun `kolom debit dan kredit menentukan arah dengan benar`() {
        val mapping = ColumnMapping(
            date = 0, description = 1, debit = 2, credit = 3,
        )
        val rows = listOf(
            listOf("01/12/2026", "TRANSFER TOKO B", "150.000", ""),
            listOf("02/12/2026", "GAJI DESEMBER", "", "5.000.000"),
            listOf("03/12/2026", "BELANJA ONLINE", "75.500", ""),
        )
        val parsed = StatementTableParser.parse(rows, mapping)

        assertEquals(3, parsed.size)
        // Pengeluaran (debit) tidak boleh terbalik jadi pemasukan.
        assertEquals(StatementDirection.OUT, parsed[0].direction)
        assertEquals(150000L, parsed[0].amount)
        assertEquals(StatementDirection.IN, parsed[1].direction)
        assertEquals(5000000L, parsed[1].amount)
        assertEquals(StatementDirection.OUT, parsed[2].direction)
        assertEquals(RowParseStatus.OK, parsed[0].status)
        assertEquals(RowParseStatus.OK, parsed[1].status)
    }

    @Test
    fun `nominal tunggal bertanda minus jadi pengeluaran`() {
        val mapping = ColumnMapping(date = 0, description = 1, amount = 2, type = 3)
        val rows = listOf(
            listOf("01/12/2026", "Coffee shop", "-45.50", "DB"),
            listOf("02/12/2026", "Salary", "5.000.000", "CR"),
        )
        val parsed = StatementTableParser.parse(rows, mapping)
        assertEquals(StatementDirection.OUT, parsed[0].direction)
        assertEquals(46L, parsed[0].amount) // 45.50 dibulatkan half-up
        assertEquals(StatementDirection.IN, parsed[1].direction)
    }

    @Test
    fun `baris tanggal hilang ditandai perlu diperiksa bukan disembunyikan`() {
        val mapping = ColumnMapping(date = 0, description = 1, amount = 2)
        val rows = listOf(
            listOf("", "TRANSFER TANPA TANGGAL", "150.000"),
            listOf("01/12/2026", "NORMAL", "1000"),
        )
        val parsed = StatementTableParser.parse(rows, mapping)
        assertEquals(RowParseStatus.NEEDS_ATTENTION, parsed[0].status)
        assertTrue(parsed[0].statusReason.contains("Tanggal"))
        assertEquals(RowParseStatus.OK, parsed[1].status)
    }

    @Test
    fun `baris tanpa nominal gagal terbaca dengan alasan`() {
        val mapping = ColumnMapping(date = 0, description = 1, amount = 2)
        val rows = listOf(listOf("01/12/2026", "TANPA NOMINAL", "bukan angka"))
        val parsed = StatementTableParser.parse(rows, mapping)
        assertEquals(RowParseStatus.NEEDS_ATTENTION, parsed[0].status)
        assertTrue(parsed[0].statusReason.isNotBlank())
    }

    @Test
    fun `baris kosong total dilewati`() {
        val mapping = ColumnMapping(date = 0, description = 1, amount = 2)
        val rows = listOf(
            listOf("", "", ""),
            listOf("01/12/2026", "ISI", "5000"),
        )
        assertEquals(1, StatementTableParser.parse(rows, mapping).size)
    }

    // -------------------------------------------------- parser baris teks

    @Test
    fun `baris teks pdf dengan tanggal dan nominal terbaca`() {
        val lines = listOf(
            "31/12/2026  Belanja bulanan  Rp1.250.000",
            "30/12/2026  Gaji desember  Rp5.000.000",
        )
        val rows = StatementLineParser.parse(lines)
        assertEquals(2, rows.size)
        assertEquals(LocalDate.of(2026, 12, 31), rows[0].date)
        assertEquals(1250000L, rows[0].amount)
        assertEquals(LocalDate.of(2026, 12, 30), rows[1].date)
        assertEquals(5000000L, rows[1].amount)
    }

    @Test
    fun `baris lanjutan digabung ke deskripsi`() {
        val lines = listOf(
            "31/12/2026  Pembayaran listrik bulan ini Rp500.000",
            "menunggak dua bulan",
        )
        val rows = StatementLineParser.parse(lines)
        assertEquals(1, rows.size)
        assertTrue(rows[0].description.contains("listrik"))
    }

    // -------------------------------------------------- deteksi duplikat

    private fun localTx(
        id: String,
        date: LocalDate,
        amount: Long,
        name: String = "Toko A",
        accountId: String = "akun-1",
        externalId: String = "",
        reference: String = "",
    ) = Transaction(
        id = id,
        type = TransactionType.EXPENSE,
        amount = amount,
        name = name,
        accountId = accountId,
        accountName = "Akun",
        date = date,
        externalId = externalId,
        referenceNumber = reference,
    )

    @Test
    fun `id eksternal sama adalah duplikat kuat`() {
        val existing = listOf(localTx("tx1", LocalDate.of(2026, 12, 1), 150000, externalId = "BANK-001"))
        val row = ImportedStatementRow(
            date = LocalDate.of(2026, 12, 1),
            amount = 150000L,
            externalId = "BANK-001",
        )
        val verdict = DuplicateMatcher.match(row, existing, "akun-1")
        assertTrue(verdict.isDuplicate)
        assertEquals("tx1", verdict.matchedLocalId)
    }

    @Test
    fun `nomor referensi sama adalah duplikat`() {
        val existing = listOf(
            localTx("tx2", LocalDate.of(2026, 12, 2), 75000, reference = "REF-77"),
        )
        val row = ImportedStatementRow(
            date = LocalDate.of(2026, 12, 2),
            amount = 75000L,
            referenceNumber = "REF-77",
        )
        assertTrue(DuplicateMatcher.match(row, existing, "akun-1").isDuplicate)
    }

    @Test
    fun `tanggal nominal akun sama adalah duplikat`() {
        val existing = listOf(
            localTx("tx3", LocalDate.of(2026, 12, 3), 50000, accountId = "akun-1"),
        )
        val row = ImportedStatementRow(
            date = LocalDate.of(2026, 12, 3),
            amount = 50000L,
            description = "Toko A",
        )
        val verdict = DuplicateMatcher.match(row, existing, "akun-1")
        assertTrue(verdict.isDuplicate)
        assertFalse(verdict.needsReview)
    }

    @Test
    fun `tanggal nominal sama tapi akun beda perlu dicek bukan dihapus`() {
        val existing = listOf(
            localTx("tx4", LocalDate.of(2026, 12, 4), 50000, accountId = "akun-1"),
        )
        val row = ImportedStatementRow(
            date = LocalDate.of(2026, 12, 4),
            amount = 50000L,
            description = "Toko lain",
        )
        val verdict = DuplicateMatcher.match(row, existing, "akun-2")
        assertFalse(verdict.isDuplicate)
        assertTrue(verdict.needsReview)
    }

    @Test
    fun `deskripsi sangat mirip pada tanggal sama adalah duplikat`() {
        val existing = listOf(
            localTx("tx5", LocalDate.of(2026, 12, 5), 99900, name = "Kopi Kenangan Senja City"),
        )
        val row = ImportedStatementRow(
            date = LocalDate.of(2026, 12, 5),
            amount = 99900L,
            description = "Kopi Kenangan Senja City Mall",
        )
        assertTrue(DuplicateMatcher.match(row, existing, "akun-1").isDuplicate)
    }

    @Test
    fun `nominal sama tanggal beda jauh bukan duplikat`() {
        val existing = listOf(
            localTx("tx6", LocalDate.of(2026, 12, 6), 20000, name = "Parkir mall"),
        )
        val row = ImportedStatementRow(
            date = LocalDate.of(2026, 6, 6),
            amount = 20000L,
            description = "Parkir mall",
        )
        val verdict = DuplicateMatcher.match(row, existing, "akun-1")
        assertFalse(verdict.isDuplicate)
        assertFalse(verdict.needsReview)
    }

    @Test
    fun `statistik pratinjau lengkap`() {
        val rows = listOf(
            ImportedStatementRow(include = true, date = LocalDate.of(2026, 1, 1), amount = 1000L), // baru
            ImportedStatementRow(include = false, duplicateOfId = "tx", date = LocalDate.of(2026, 1, 1), amount = 1000L), // duplikat
            ImportedStatementRow(include = false, needsReview = true, date = LocalDate.of(2026, 1, 2), amount = 2000L), // review
            ImportedStatementRow(include = false, status = RowParseStatus.FAILED, statusReason = "gagal"), // gagal
        )
        val stats = DuplicateMatcher.stats(rows)
        assertEquals(4, stats.totalFound)
        assertEquals(1, stats.newCount)
        assertEquals(1, stats.duplicateCount)
        assertEquals(1, stats.needsReviewCount)
        assertEquals(1, stats.failedCount)
    }
}
