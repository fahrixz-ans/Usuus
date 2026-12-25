package com.fantrative.transactionflow.statement

import com.fantrative.transactionflow.data.statement.CsvStatementReader
import com.fantrative.transactionflow.data.statement.CsvStatementParser
import com.fantrative.transactionflow.data.statement.ExcelStatementParser
import com.fantrative.transactionflow.data.statement.NeedsManualMappingException
import com.fantrative.transactionflow.data.statement.OcrStatementParser
import com.fantrative.transactionflow.data.statement.PdfStatementParser
import com.fantrative.transactionflow.data.statement.PdfTextExtractor
import com.fantrative.transactionflow.data.statement.StatementFileValidator
import com.fantrative.transactionflow.data.statement.XlsxStatementReader
import com.fantrative.transactionflow.domain.statement.RowParseStatus
import com.fantrative.transactionflow.domain.statement.StatementDirection
import com.fantrative.transactionflow.domain.statement.StatementImportException
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Pengujian ujung-ke-ujung parser berkas (addendum I skenario 8–16, 19–21):
 * CSV bank gaya Indonesia & gaya internasional, XLSX, PDF digital, OCR,
 * format tak dikenal → pemetaan manual, berkas rusak/terlalu besar/tanpa data.
 */
class StatementFileParsersTest {

    // ------------------------------------------------------------ CSV dasar

    @Test
    fun `csv pembatas titik koma dengan kutip ganda`() {
        val text = "Tanggal;Keterangan;Nominal\n" +
            "\"01/12/2026\";\"TRANSFER, TOKO B\";\"150.000\"\n" +
            "02/12/2026;GAJI;5.000.000\n"
        val rows = CsvStatementReader.read(text)
        assertEquals(3, rows.size) // header + 2 data
        assertEquals("TRANSFER, TOKO B", rows[1][1])
        assertEquals("5.000.000", rows[2][2])
    }

    @Test
    fun `csv deteksi pembatas koma dan tab`() {
        assertEquals(',', CsvStatementReader.detectDelimiter("a,b,c\n1,2,3"))
        assertEquals(';', CsvStatementReader.detectDelimiter("a;b;c\n1;2;3"))
        assertEquals('\t', CsvStatementReader.detectDelimiter("a\tb\tc"))
    }

    @Test
    fun `csv bom utf8 dibuang`() {
        val rows = CsvStatementReader.read("﻿Tanggal,Nominal\n01/12/2026,1000")
        assertEquals("Tanggal", rows.first().first())
    }

    @Test
    fun `csv baris kosong dilewati`() {
        val rows = CsvStatementReader.read("A,B\n\n\n1,2\n")
        assertEquals(2, rows.size)
    }

    // ------------------------------------------------------ CSV e-statement

    @Test
    fun `csv gaya bank indonesia debit kredit`() {
        val csv = "Tanggal;Keterangan;Debit;Kredit;Saldo\n" +
            "01/12/2026;TRANSFER KE TOKO B;150.000;;350.000\n" +
            "02/12/2026;GAJI DESEMBER;;5.000.000;5.350.000\n" +
            "03/12/2026;BELANJA ONLINE;75.500;;5.274.500\n"
        val out = CsvStatementParser().parse(csv.toByteArray(), "mutasi.csv")
        assertEquals(3, out.rows.size)
        assertEquals(StatementDirection.OUT, out.rows[0].direction)
        assertEquals(150000L, out.rows[0].amount)
        assertEquals(StatementDirection.IN, out.rows[1].direction)
        assertEquals(5000000L, out.rows[1].amount)
        assertEquals("Debit", out.headerRow[2])
    }

    @Test
    fun `csv gaya internasional amount bertanda`() {
        val csv = "Date,Description,Amount,Type\n" +
            "2026-12-01,Coffee shop,-45.50,DB\n" +
            "2026-12-02,Salary,5.000.000,CR\n"
        val out = CsvStatementParser().parse(csv.toByteArray(), "history.csv")
        assertEquals(2, out.rows.size)
        assertEquals(StatementDirection.OUT, out.rows[0].direction)
        assertEquals(StatementDirection.IN, out.rows[1].direction)
    }

    @Test
    fun `csv format tak dikenal minta pemetaan manual`() {
        val csv = "Alpha,Beta,Gamma\nmerah,kuning,hijau\nbiru,jingga,ungu\n"
        try {
            CsvStatementParser().parse(csv.toByteArray(), "aneh.csv")
            fail("Seharusnya melempar NeedsManualMappingException")
        } catch (e: NeedsManualMappingException) {
            assertEquals(3, e.headerRow.size)
            assertTrue(e.sampleRows.isNotEmpty())
        }
    }

    @Test
    fun `csv hanya header tanpa data ditolak`() {
        try {
            CsvStatementParser().parse("Tanggal,Nominal\n".toByteArray(), "kosong.csv")
            fail("Seharusnya ditolak")
        } catch (e: StatementImportException) {
            assertTrue(e.message!!.contains("tanpa data"))
        }
    }

    @Test
    fun `csv tanpa transaksi sama sekali diberi status perlu diperiksa`() {
        val csv = "Tanggal,Keterangan,Nominal\n" +
            "01/12/2026,BAYAR LISTRIK,bukan angka\n"
        val out = CsvStatementParser().parse(csv.toByteArray(), "rusak.csv")
        assertEquals(1, out.rows.size)
        assertEquals(RowParseStatus.NEEDS_ATTENTION, out.rows[0].status)
    }

    // ---------------------------------------------------------------- XLSX

    /** Bangun berkas XLSX minimal (ZIP berisi XML) langsung di memori. */
    private fun buildXlsx(rows: List<List<String>>, useSharedStrings: Boolean = true): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
<Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
</Types>""".toByteArray(),
            )
            zip.closeEntry()

            val strings = mutableListOf<String>()
            fun cell(ref: String, value: String): String {
                val idx = strings.size
                strings.add(value)
                return """<c r="$ref" t="s"><v>$idx</v></c>"""
            }
            fun cellRaw(ref: String, value: String) =
                """<c r="$ref" t="str"><v>$value</v></c>"""

            val sheetBody = StringBuilder()
            rows.forEachIndexed { r, row ->
                sheetBody.append("""<row r="${r + 1}">""")
                row.forEachIndexed { c, value ->
                    val ref = ('A' + c) + "${r + 1}"
                    sheetBody.append(if (useSharedStrings) cell(ref, value) else cellRaw(ref, value))
                }
                sheetBody.append("</row>")
            }

            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zip.write(
                ("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<sheetData>$sheetBody</sheetData>
</worksheet>""").toByteArray(),
            )
            zip.closeEntry()

            if (useSharedStrings) {
                zip.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
                val sst = strings.joinStringsWithTags()
                zip.write(
                    ("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">$sst</sst>""").toByteArray(),
                )
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun List<String>.joinStringsWithTags(): String = joinToString("") {
        """<si><t>$it</t></si>"""
    }

    @Test
    fun `xlsx shared strings terbaca benar`() {
        val xlsx = buildXlsx(
            listOf(
                listOf("Tanggal", "Keterangan", "Debit", "Kredit"),
                listOf("01/12/2026", "TRANSFER TOKO B", "150.000", ""),
                listOf("02/12/2026", "GAJI DESEMBER", "", "5.000.000"),
                listOf("03/12/2026", "BELANJA", "75.000", ""),
            ),
        )
        val sheet = XlsxStatementReader.read(xlsx.inputStream())
        assertEquals(4, sheet.rows.size)
        assertEquals("Tanggal", sheet.rows[0][0])
        assertEquals("TRANSFER TOKO B", sheet.rows[1][1])
        assertEquals("5.000.000", sheet.rows[2][3])
    }

    @Test
    fun `xlsx end to end lewat excel parser`() {
        val xlsx = buildXlsx(
            listOf(
                listOf("Tanggal", "Keterangan", "Debit", "Kredit"),
                listOf("01/12/2026", "TRANSFER TOKO B", "150.000", ""),
                listOf("02/12/2026", "GAJI DESEMBER", "", "5.000.000"),
                listOf("03/12/2026", "BELANJA ONLINE", "75.500", ""),
            ),
        )
        val out = ExcelStatementParser().parse(xlsx, "mutasi.xlsx")
        assertEquals(3, out.rows.size)
        assertEquals(StatementDirection.OUT, out.rows[0].direction)
        assertEquals(150000L, out.rows[0].amount)
        assertEquals(StatementDirection.IN, out.rows[1].direction)
        assertEquals(5000000L, out.rows[1].amount)
    }

    @Test
    fun `xlsx bukan zip yang valid ditolak dengan pesan jelas`() {
        try {
            XlsxStatementReader.read("ini bukan xlsx".toByteArray().inputStream())
            fail("Seharusnya ditolak")
        } catch (e: StatementImportException) {
            assertTrue(e.message!!.contains("XLSX"))
        }
    }

    // ---------------------------------------------------------------- PDF

    /** Bangun PDF minimal dengan content stream terkompresi zlib. */
    private fun buildPdf(contentText: String): ByteArray {
        val content = buildString {
            append("BT /F1 10 Tf 50 700 Td ")
            append("(HEADER DUMMY) Tj T*\n")
            append("(REKENING KORAN BCA) Tj T*\n")
            contentText.lines().forEach { line ->
                if (line.isNotBlank()) append("($line) Tj T*\n")
            }
            append("ET")
        }.toByteArray()
        val deflater = Deflater()
        deflater.setInput(content)
        deflater.finish()
        val buf = ByteArray(8192)
        val compressed = ByteArrayOutputStream()
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            compressed.write(buf, 0, n)
        }
        val stream = compressed.toByteArray()

        return buildString {
            append("%PDF-1.4\n")
            append("1 0 obj\n<</Type /Catalog>>\nendobj\n")
            append("2 0 obj\n<</Type /Pages>>\nendobj\n")
            append("3 0 obj\n<</Type /Page>>\nendobj\n")
        }.toByteArray() +
            ("4 0 obj\n<</Length ${stream.size}>>\nstream\n").toByteArray() +
            stream +
            "\nendstream\nendobj\n%%EOF".toByteArray()
    }

    @Test
    fun `pdf digital terkstraksi barisnya`() {
        val pdf = buildPdf(
            "31/12/2026  Belanja bulanan  Rp1.250.000\n" +
                "30/12/2026  Gaji desember  Rp5.000.000",
        )
        val lines = PdfTextExtractor.extractLines(pdf.inputStream())
        assertTrue(lines.any { it.contains("1.250.000") })
        assertTrue(lines.any { it.contains("5.000.000") })
        assertTrue(lines.any { it.contains("31/12/2026") })
    }

    @Test
    fun `pdf terenkripsi ditolak dengan pesan jelas`() {
        val pdf = "%PDF-1.4\n1 0 obj\n<</Encrypt 4 0 R>>\nendobj\n%%EOF".toByteArray()
        try {
            PdfTextExtractor.extractLines(pdf.inputStream())
            fail("Seharusnya ditolak")
        } catch (e: StatementImportException) {
            assertTrue(e.message!!.contains("terenkripsi"))
        }
    }

    @Test
    fun `pdf rusak tanpa penanda ditolak`() {
        try {
            PdfTextExtractor.extractLines("bukan pdf sama sekali".toByteArray().inputStream())
            fail("Seharusnya ditolak")
        } catch (e: StatementImportException) {
            assertTrue(e.message!!.contains("bukan PDF"))
        }
    }

    @Test
    fun `pdf digital dengan tabel spasi rapat jadi tabel`() {
        // Kolom kosong diwakili "-" agar jumlah kolom konsisten 4.
        val pdf = buildPdf(
            "Tanggal  Keterangan  Debit  Kredit\n" +
                "31/12/2026  TRANSFER TOKO B  150.000  -\n" +
                "30/12/2026  GAJI DESEMBER  -  5.000.000\n" +
                "29/12/2026  BELANJA ONLINE  75.500  -",
        )
        val out = PdfStatementParser().parse(pdf, "rekening.pdf")
        assertEquals(3, out.rows.size)
        assertEquals(StatementDirection.OUT, out.rows[0].direction)
        assertEquals(150000L, out.rows[0].amount)
        assertEquals(StatementDirection.IN, out.rows[1].direction)
        assertEquals(5000000L, out.rows[1].amount)
    }

    // ---------------------------------------------------------------- OCR

    @Test
    fun `teks hasil ocr baris tunggal terbaca`() {
        val ocrText = listOf(
            "31/12/2026 Belanja bulanan Rp1.250.000",
            "30/12/2026 Gaji desember Rp5.000.000",
            "baris tanpa transaksi apa pun",
        ).joinToString("\n")
        val out = OcrStatementParser().parse(ocrText.toByteArray(), "foto.jpg")
        assertEquals(2, out.rows.size)
        assertEquals(1250000L, out.rows[0].amount)
    }

    // -------------------------------------------------------- validator

    @Test
    fun `validator menolak ekstensi asing`() {
        try {
            StatementFileValidator.validate("virus.exe", "application/x-msdownload", 100, "MZ".toByteArray())
            fail("Seharusnya ditolak")
        } catch (e: StatementImportException) {
            assertTrue(e.message!!.contains("belum didukung"))
        }
    }

    @Test
    fun `validator menolak ukuran berlebih`() {
        try {
            StatementFileValidator.validate(
                "besar.csv", "text/csv", 500L * 1024 * 1024,
                "a,b".toByteArray(),
                maxBytes = 20L * 1024 * 1024,
            )
            fail("Seharusnya ditolak")
        } catch (e: StatementImportException) {
            assertTrue(e.message!!.contains("melebihi batas"))
        }
    }

    @Test
    fun `validator menolak pdf palsu magic bytes salah`() {
        try {
            StatementFileValidator.validate("palsu.pdf", "application/pdf", 100, "GIF89a".toByteArray())
            fail("Seharusnya ditolak")
        } catch (e: StatementImportException) {
            assertTrue(e.message!!.contains("rusak"))
        }
    }

    @Test
    fun `validator menolak csv yang isinya pdf`() {
        try {
            StatementFileValidator.validate("curang.csv", "text/csv", 100, "%PDF-1.4".toByteArray())
            fail("Seharusnya ditolak")
        } catch (e: StatementImportException) {
            assertTrue(e.message!!.contains("ternyata berisi"))
        }
    }

    @Test
    fun `validator menerima csv xlsx pdf foto yang sah`() {
        StatementFileValidator.validate("a.csv", "text/csv", 500, "a;b;c".toByteArray())
        StatementFileValidator.validate("a.xlsx", null, 500, "PK".toByteArray())
        StatementFileValidator.validate("a.pdf", "application/pdf", 500, "%PDF-1.7".toByteArray())
        StatementFileValidator.validate(
            "a.jpg", "image/jpeg", 500,
            byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()),
        )
    }
}
