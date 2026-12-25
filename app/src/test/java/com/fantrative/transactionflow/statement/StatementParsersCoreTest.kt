package com.fantrative.transactionflow.statement

import com.fantrative.transactionflow.domain.statement.StatementAmountParser
import com.fantrative.transactionflow.domain.statement.StatementDateParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/**
 * Pengujian parser nominal & tanggal e-statement (addendum E):
 * nominal TIDAK boleh berubah karena perbedaan format desimal/pemisah/tanda.
 */
class StatementParsersCoreTest {

    // ---------------------------------------------- nominal: format Indonesia

    @Test
    fun `nominal format indonesia dengan pemisah titik`() {
        assertEquals(1250000L, StatementAmountParser.parseSigned("1.250.000"))
        assertEquals(1500L, StatementAmountParser.parseSigned("1.500"))
        assertEquals(500L, StatementAmountParser.parseSigned("500"))
    }

    @Test
    fun `nominal format internasional koma ribuan`() {
        assertEquals(1234567L, StatementAmountParser.parseSigned("1,234,567"))
        assertEquals(1500L, StatementAmountParser.parseSigned("1,500"))
    }

    @Test
    fun `nominal desimal id — koma desimal`() {
        assertEquals(1501L, StatementAmountParser.parseSigned("1500,50")) // .50 → half-up
        assertEquals(1500L, StatementAmountParser.parseSigned("1500,00"))
        assertEquals(1234568L, StatementAmountParser.parseSigned("1.234.567,89"))
    }

    @Test
    fun `nominal desimal en — titik desimal`() {
        assertEquals(1501L, StatementAmountParser.parseSigned("1500.50"))
        assertEquals(1500L, StatementAmountParser.parseSigned("1500.00"))
        assertEquals(1234568L, StatementAmountParser.parseSigned("1,234,567.89"))
    }

    @Test
    fun `tanda negatif tiga gaya`() {
        assertEquals(-12500L, StatementAmountParser.parseSigned("-12.500"))
        assertEquals(-12500L, StatementAmountParser.parseSigned("(12.500)"))
        assertEquals(-12500L, StatementAmountParser.parseSigned("12.500-"))
        assertEquals(12500L, StatementAmountParser.parseSigned("12.500"))
    }

    @Test
    fun `simbol mata uang dibuang`() {
        assertEquals(12500L, StatementAmountParser.parseSigned("Rp 12.500"))
        assertEquals(12500L, StatementAmountParser.parseSigned("Rp12.500"))
        assertEquals(12500L, StatementAmountParser.parseSigned("IDR 12.500"))
        assertEquals(12500L, StatementAmountParser.parseSigned("12.500 Rp"))
        // NBSP antara simbol & angka.
        assertEquals(12500L, StatementAmountParser.parseSigned("Rp\u00A012.500"))
    }

    @Test
    fun `teks bukan angka menghasilkan null`() {
        assertNull(StatementAmountParser.parseSigned(""))
        assertNull(StatementAmountParser.parseSigned("Rp"))
        assertNull(StatementAmountParser.parseSigned("abc"))
        assertNull(StatementAmountParser.parseSigned("---"))
        assertNull(StatementAmountParser.parseSigned("( )"))
    }

    @Test
    fun `kolom debit kredit memakai nilai absolut`() {
        assertEquals(150000L, StatementAmountParser.parseAbsolute("-150.000"))
        assertNull(StatementAmountParser.parseAbsolute("0"))
        assertNull(StatementAmountParser.parseAbsolute("teks"))
    }

    // ------------------------------------------------------- tanggal & waktu

    @Test
    fun `tanggal numerik format umum`() {
        assertEquals(LocalDate.of(2026, 12, 31), StatementDateParser.parseDate("31/12/2026"))
        assertEquals(LocalDate.of(2026, 12, 31), StatementDateParser.parseDate("31-12-2026"))
        assertEquals(LocalDate.of(2026, 12, 31), StatementDateParser.parseDate("2026-12-31"))
        assertEquals(LocalDate.of(2026, 12, 31), StatementDateParser.parseDate("2026/12/31"))
    }

    @Test
    fun `tahun dua digit dipetakan wajar`() {
        assertEquals(LocalDate.of(2026, 1, 5), StatementDateParser.parseDate("05/01/26"))
        assertEquals(LocalDate.of(1998, 7, 1), StatementDateParser.parseDate("01/07/98"))
    }

    @Test
    fun `tanggal nama bulan indonesia dan inggris`() {
        assertEquals(
            LocalDate.of(2026, 12, 31),
            StatementDateParser.parseDate("31 Des 2026"),
        )
        assertEquals(
            LocalDate.of(2026, 12, 31),
            StatementDateParser.parseDate("31 Desember 2026"),
        )
        assertEquals(
            LocalDate.of(2026, 12, 31),
            StatementDateParser.parseDate("31 Dec 2026"),
        )
        assertEquals(
            LocalDate.of(2026, 1, 2),
            StatementDateParser.parseDate("2 Jan 2026"),
        )
    }

    @Test
    fun `tanggal tidak dikenali menghasilkan null`() {
        assertNull(StatementDateParser.parseDate(""))
        assertNull(StatementDateParser.parseDate("bukan tanggal"))
        assertNull(StatementDateParser.parseDate("99/99/9999"))
    }

    @Test
    fun `waktu format jam menit dan detik`() {
        assertEquals(LocalTime.of(14, 5), StatementDateParser.parseTime("14:05"))
        assertEquals(LocalTime.of(9, 30, 45), StatementDateParser.parseTime("09:30:45"))
        assertEquals(LocalTime.of(8, 15), StatementDateParser.parseTime("08.15"))
        assertEquals(LocalTime.of(23, 59, 59), StatementDateParser.parseTime("235959"))
        assertNull(StatementDateParser.parseTime("25:00"))
    }

    @Test
    fun `tanggal jam gabungan`() {
        val dt = StatementDateParser.parseDateTime("31/12/2026 14:05")
        assertEquals(LocalDate.of(2026, 12, 31), dt?.toLocalDate())
        assertEquals(LocalTime.of(14, 5), dt?.toLocalTime())
    }

    @Test
    fun `serial excel ke tanggal`() {
        assertEquals(LocalDate.of(2026, 1, 1), StatementDateParser.fromExcelSerial(46023.0))
        assertNull(StatementDateParser.fromExcelSerial(1.0))
    }
}
