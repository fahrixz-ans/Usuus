package com.fantrative.transactionflow.data.export

import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pembuat berkas .xlsx minimalis TANPA library eksternal (Apache POI dsb.):
 * berkas xlsx adalah arsip ZIP berisi XML. Kolom memakai inline string
 * sehingga tidak perlu tabel sharedStrings. Kompatibel dengan Microsoft
 * Excel, Google Sheets, dan WPS Office.
 */
@Singleton
class XlsxExporter @Inject constructor() {

    /** Nilai satu sel: teks ATAU angka. */
    private sealed interface CellValue {
        data class Text(val value: String) : CellValue
        data class Number(val value: Long) : CellValue
    }

    fun transactionsXlsx(transactions: List<Transaction>): ByteArray {
        val header = listOf(
            "Tanggal", "Waktu", "Jenis", "Nama", "Kategori",
            "Akun", "Nominal", "Catatan", "Tag",
        ).map { CellValue.Text(it) }

        val dataRows = transactions.map { tx ->
            listOf(
                CellValue.Text(tx.date.toString()),
                CellValue.Text(DateUtils.formatTime(tx.time)),
                CellValue.Text(typeLabel(tx.type)),
                CellValue.Text(tx.name.ifBlank { "-" }),
                CellValue.Text(tx.categoryName.ifBlank { "-" }),
                CellValue.Text(tx.accountName.ifBlank { "-" }),
                CellValue.Number(tx.amount),
                CellValue.Text(tx.note.ifBlank { "-" }),
                CellValue.Text(tx.tags.joinToString(",")),
            )
        }

        val rowsXml = buildString {
            append(rowXml(1, header))
            dataRows.forEachIndexed { index, cells -> append(rowXml(index + 2, cells)) }
        }

        val sheet = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
            <sheetData>$rowsXml</sheetData>
            </worksheet>
        """.trimIndent()

        val contentTypes = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
            <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
            <Default Extension="xml" ContentType="application/xml"/>
            <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
            <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
            </Types>
        """.trimIndent()

        val rootRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
            </Relationships>
        """.trimIndent()

        val workbook = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
            <sheets><sheet name="Transaksi" sheetId="1" r:id="rId1"/></sheets>
            </workbook>
        """.trimIndent()

        val workbookRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
            </Relationships>
        """.trimIndent()

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }
            entry("[Content_Types].xml", contentTypes)
            entry("_rels/.rels", rootRels)
            entry("xl/workbook.xml", workbook)
            entry("xl/_rels/workbook.xml.rels", workbookRels)
            entry("xl/worksheets/sheet1.xml", sheet)
        }
        return out.toByteArray()
    }

    private fun rowXml(rowIndex: Int, cells: List<CellValue>): String =
        "<row r=\"$rowIndex\">" + cells.mapIndexed { col, cell ->
            val ref = "${colIndexToLetter(col + 1)}$rowIndex"
            when (cell) {
                is CellValue.Text ->
                    "<c r=\"$ref\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${escapeXml(cell.value)}</t></is></c>"
                is CellValue.Number ->
                    "<c r=\"$ref\"><v>${cell.value}</v></c>"
            }
        }.joinToString("") + "</row>"

    private fun colIndexToLetter(index: Int): String {
        var i = index
        val sb = StringBuilder()
        while (i > 0) {
            val rem = (i - 1) % 26
            sb.insert(0, ('A' + rem))
            i = (i - 1) / 26
        }
        return sb.toString()
    }

    private fun escapeXml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
        .replace("\n", " ")

    private fun typeLabel(type: TransactionType): String = when (type) {
        TransactionType.INCOME -> "Pemasukan"
        TransactionType.EXPENSE -> "Pengeluaran"
        TransactionType.TRANSFER -> "Transfer"
    }
}
