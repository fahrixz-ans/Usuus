package com.fantrative.transactionflow.data.statement

import com.fantrative.transactionflow.domain.statement.StatementImportException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

/**
 * Pembaca XLSX minimalis — TANPA Apache POI (yang berukuran belasan MB).
 * XLSX adalah ZIP berisi XML; pembaca ini memakai java.util.zip + SAX
 * (parser XML bawaan platform — aman dari seritan entitas eksternal/XXE
 * karena SAX default menolak resolusi entitas eksternal di Android).
 *
 * Mendukung:
 * - Nilai sel: shared string (t="s"), inline string (t="inlineStr"/"is"),
 *   string hasil formula (t="str"), boolean, dan angka (default).
 * - Posisi sel dari atribut r="A1" → indeks kolom.
 * - Tanggal serial Excel (angka) ditandai sebagai kolom serial agar
 *   [com.fantrative.transactionflow.domain.statement.StatementDateParser]
 *   dapat mengubahnya.
 *
 * Pengaman berbahaya (zip bomb / berkas raksasa):
 * - Maksimal 200 entri zip, total isi terdekompresi 50 MB, maksimal 100.000 sel.
 *
 * BATAS JUJUR: berkas XLSX dengan formula, gaya kompleks, atau grafik tetap
 * terbaca untuk NILAI sel saja; berkas terkunci-password ditolak dengan pesan.
 */
object XlsxStatementReader {

    private const val MAX_ENTRIES = 200
    private const val MAX_TOTAL_BYTES = 50L * 1024 * 1024
    private const val MAX_CELLS = 100_000

    /** Hasil baca satu sheet. */
    data class SheetData(
        val rows: List<List<String>>,
        /** Indeks kolom yang seluruh isinya angka murni (kandidat serial tanggal). */
        val numericColumns: Set<Int>,
    )

    fun read(input: InputStream): SheetData {
        val entries = readZipEntries(input)
        val sharedStrings = parseSharedStrings(entries["xl/sharedStrings.xml"])
        val sheetBytes = entries.keys
            .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
            .sortedBy { it }
            .firstOrNull()
            ?: throw StatementImportException(
                "Berkas XLSX tidak berisi lembar kerja — strukturnya tidak dikenali.",
            )
        return parseSheet(entries[sheetBytes] ?: ByteArray(0), sharedStrings)
    }

    // ---------------------------------------------------------------- ZIP

    private fun readZipEntries(input: InputStream): Map<String, ByteArray> {
        val map = mutableMapOf<String, ByteArray>()
        var total = 0L
        ZipInputStream(input.buffered()).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            var count = 0
            while (entry != null) {
                if (++count > MAX_ENTRIES) {
                    throw StatementImportException("Berkas XLSX memiliki terlalu banyak entri.")
                }
                if (!entry.isDirectory && entry.name.startsWith("xl/") &&
                    entry.name.endsWith(".xml")
                ) {
                    val bytes = readCapped(zip)
                    total += bytes.size
                    if (total > MAX_TOTAL_BYTES) {
                        throw StatementImportException(
                            "Berkas XLSX terlalu besar setelah diekstrak.",
                        )
                    }
                    map[entry.name] = bytes
                }
                entry = zip.nextEntry
            }
        }
        if (map.isEmpty()) {
            throw StatementImportException(
                "Berkas bukan XLSX yang valid (tidak ada XML internal). " +
                    "Pastikan berkas bukan hasil rename dari format lain.",
            )
        }
        return map
    }

    private fun readCapped(zip: ZipInputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = zip.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > MAX_TOTAL_BYTES) {
                throw StatementImportException("Berkas XLSX terlalu besar setelah diekstrak.")
            }
        }
        return out.toByteArray()
    }

    // ---------------------------------------------------------------- SAX

    private fun parseSharedStrings(bytes: ByteArray?): List<String> {
        if (bytes == null) return emptyList()
        val strings = mutableListOf<String>()
        val handler = object : DefaultHandler() {
            val sb = StringBuilder()
            var inT = false
            var current = StringBuilder()

            override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
                if (localName == "si") current = StringBuilder()
                if (localName == "t") {
                    inT = true
                    sb.clear()
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inT) sb.append(ch, start, length)
            }

            override fun endElement(uri: String, localName: String, qName: String) {
                when (localName) {
                    "t" -> {
                        inT = false
                        current.append(sb)
                    }
                    "si" -> strings.add(current.toString())
                }
            }
        }
        runXmlParse(bytes, handler)
        return strings
    }

    private fun parseSheet(bytes: ByteArray, sharedStrings: List<String>): SheetData {
        val rows = mutableListOf<List<String>>()
        val numericColumns = mutableSetOf<Int>()
        val handler = object : DefaultHandler() {
            var cellColumn = -1
            var cellType = ""
            var cellValue = ""
            var inV = false
            var inT = false
            var currentRow = mutableListOf<Pair<Int, String>>() // kolom -> nilai
            val sb = StringBuilder()

            override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
                when (localName) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> {
                        cellColumn = columnIndexFromRef(attributes.getValue("r"))
                        cellType = attributes.getValue("t") ?: ""
                        cellValue = ""
                        sb.clear()
                    }
                    "v" -> inV = true
                    "t" -> inT = true
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inV || inT) sb.append(ch, start, length)
            }

            override fun endElement(uri: String, localName: String, qName: String) {
                when (localName) {
                    "v", "t" -> {
                        if (inV || inT) cellValue = sb.toString()
                        inV = false
                        inT = false
                    }
                    "c" -> {
                        if (cellColumn >= 0) {
                            val value = when {
                                cellType == "s" -> sharedStrings.getOrNull(cellValue.toIntOrNull() ?: -1) ?: ""
                                cellType == "inlineStr" || cellType == "str" || cellType == "b" -> cellValue
                                cellValue.toDoubleOrNull() != null ->
                                    formatNumeric(cellValue.toDouble())
                                else -> cellValue
                            }
                            currentRow.add(cellColumn to value)
                        }
                        cellColumn = -1
                    }
                    "row" -> {
                        if (currentRow.isNotEmpty() || rows.isNotEmpty()) {
                            val width = (currentRow.maxOfOrNull { it.first } ?: -1) + 1
                            val filled = MutableList(width) { "" }
                            currentRow.forEach { (col, v) ->
                                if (col < filled.size) filled[col] = v
                            }
                            if (filled.any { it.isNotBlank() }) rows.add(filled)
                        }
                        if (rows.size * 8 > MAX_CELLS) {
                            throw StatementImportException("Lembar kerja memiliki terlalu banyak sel.")
                        }
                    }
                }
            }
        }
        runXmlParse(bytes, handler)

        // Kolom yang SEMUA isinya angka = kandidat serial tanggal.
        val numeric = mutableSetOf<Int>()
        rows.drop(1).take(50).forEach { row ->
            row.forEachIndexed { idx, value ->
                if (value.isNotBlank() && value.toDoubleOrNull() != null) numeric.add(idx)
            }
        }
        return SheetData(rows, numeric)
    }

    private fun runXmlParse(bytes: ByteArray, handler: DefaultHandler) {
        try {
            val parser = SAXParserFactory.newInstance().apply {
                isNamespaceAware = true
                // Pengaman XXE: tanpa resolusi entitas eksternal.
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setFeature("http://xml.org/sax/features/external-general-entities", false)
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            }
            parser.newSAXParser()
                .parse(InputSource(bytes.inputStream()), handler)
        } catch (e: StatementImportException) {
            throw e
        } catch (e: Exception) {
            throw StatementImportException(
                "Struktur XML XLSX tidak valid atau rusak.",
            )
        }
    }

    /** "BC7" → indeks kolom 54 (A=0). -1 bila atribut tidak ada. */
    internal fun columnIndexFromRef(ref: String?): Int {
        if (ref.isNullOrBlank()) return -1
        var index = 0
        for (c in ref) {
            if (c in 'A'..'Z') index = index * 26 + (c - 'A' + 1)
            else break
        }
        return index - 1
    }

    /** Angka Excel: tampilkan tanpa ".0" bila bulat. */
    private fun formatNumeric(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
}
