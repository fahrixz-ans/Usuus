package com.fantrative.transactionflow.data.statement

import com.fantrative.transactionflow.domain.statement.ColumnMapping
import com.fantrative.transactionflow.domain.statement.ImportedStatementRow
import com.fantrative.transactionflow.domain.statement.StatementColumnDetector
import com.fantrative.transactionflow.domain.statement.StatementFileType
import com.fantrative.transactionflow.domain.statement.StatementImportException
import com.fantrative.transactionflow.domain.statement.StatementLineParser
import com.fantrative.transactionflow.domain.statement.StatementTableParser
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Kontrak parser e-statement (addendum persyaratan D).
 *
 * Setiap parser bertanggung jawab atas SATU keluarga format:
 * - [CsvStatementParser] — CSV/TSV
 * - [ExcelStatementParser] — XLSX
 * - [PdfStatementParser] — PDF digital (lapisan teks)
 * - [OcrStatementParser] — teks hasil OCR (PDF scan/foto)
 *
 * Parser spesifik bank/e-wallet dapat ditambahkan lewat adapter yang
 * mengimplementasikan interface ini dan didaftarkan ke
 * [StatementParserRegistry] TANPA mengubah seluruh sistem impor.
 */
interface StatementParser {
    /** Jenis berkas yang sanggup ditangani parser ini. */
    val supportedTypes: Set<StatementFileType>

    /**
     * Parse isi berkas menjadi baris pratinjau.
     * @param bytes isi berkas (sudah lolos validasi).
     * @param manualMapping pemetaan kolom manual dari pengguna (bila deteksi
     * otomatis gagal / pengguna mengoreksi).
     * @throws NeedsManualMappingException bila parser tabel membutuhkan
     * pemetaan kolom manual dari pengguna (header + contoh baris disertakan).
     */
    fun parse(
        bytes: ByteArray,
        fileName: String,
        manualMapping: ColumnMapping? = null,
    ): StatementParserOutput
}

/** Keluaran standar semua parser. */
data class StatementParserOutput(
    val rows: List<ImportedStatementRow>,
    val detectedMapping: ColumnMapping?,
    val headerRow: List<String>,
    val sampleRows: List<List<String>>,
    val rawRowCount: Int,
    val warnings: List<String> = emptyList(),
    val textSample: String = "",
)

/** Parser tabel meminta pemetaan kolom manual (syarat D: fallback wajib ada). */
class NeedsManualMappingException(
    val headerRow: List<String>,
    val sampleRows: List<List<String>>,
    message: String = "Format kolom belum dikenali — petakan kolom secara manual.",
) : StatementImportException(message)

// ---------------------------------------------------------------------- CSV

/** Parser CSV/TSV dengan deteksi kolom otomatis + fallback pemetaan manual. */
class CsvStatementParser : StatementParser {

    override val supportedTypes = setOf(StatementFileType.CSV)

    override fun parse(
        bytes: ByteArray,
        fileName: String,
        manualMapping: ColumnMapping?,
    ): StatementParserOutput {
        val text = decodeText(bytes)
        val rows = CsvStatementReader.read(text)
        if (rows.isEmpty()) {
            throw StatementImportException("CSV tidak berisi baris data.")
        }
        val headerRow = rows.first()
        val dataRows = rows.drop(1)
        if (dataRows.isEmpty()) {
            throw StatementImportException("CSV hanya berisi judul kolom tanpa data transaksi.")
        }

        val mapping = manualMapping ?: StatementColumnDetector.detect(
            headerRow, dataRows.take(30),
        ) ?: throw NeedsManualMappingException(headerRow, dataRows.take(5))

        val parsed = StatementTableParser.parse(dataRows, mapping)
        return StatementParserOutput(
            rows = parsed,
            detectedMapping = mapping,
            headerRow = headerRow,
            sampleRows = dataRows.take(5),
            rawRowCount = dataRows.size,
            textSample = headerRow.joinToString(" | "),
        )
    }

    private fun decodeText(bytes: ByteArray): String {
        // UTF-8 utama; BOM UTF-16 ditangani pula.
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        return String(bytes, Charsets.UTF_8)
    }
}

// --------------------------------------------------------------------- XLSX

/** Parser XLSX: [XlsxStatementReader] + deteksi kolom + parser tabel. */
class ExcelStatementParser : StatementParser {

    override val supportedTypes = setOf(StatementFileType.XLSX)

    override fun parse(
        bytes: ByteArray,
        fileName: String,
        manualMapping: ColumnMapping?,
    ): StatementParserOutput {
        val sheet = XlsxStatementReader.read(bytes.inputStream())
        val rows = sheet.rows
        if (rows.isEmpty()) {
            throw StatementImportException("Lembar kerja XLSX kosong.")
        }
        // Baris header bisa bukan baris pertama (ban) — cari baris yang paling
        // mirip header: mengandung ≥ 2 kata kunci kolom, ATAU baris pertama.
        val headerIdx = findHeaderIndex(rows)
        val headerRow = rows.getOrNull(headerIdx) ?: emptyList()
        val dataRows = rows.drop(headerIdx + 1)
        if (dataRows.isEmpty()) {
            throw StatementImportException("XLSX hanya berisi judul kolom tanpa data transaksi.")
        }

        val mapping = manualMapping ?: StatementColumnDetector.detect(
            headerRow, dataRows.take(30),
        ) ?: throw NeedsManualMappingException(headerRow, dataRows.take(5))

        val parsed = StatementTableParser.parse(dataRows, mapping, sheet.numericColumns)
        return StatementParserOutput(
            rows = parsed,
            detectedMapping = mapping,
            headerRow = headerRow,
            sampleRows = dataRows.take(5),
            rawRowCount = dataRows.size,
            textSample = headerRow.joinToString(" | "),
        )
    }

    private fun findHeaderIndex(rows: List<List<String>>): Int {
        val keywords = listOf(
            "tanggal", "date", "keterangan", "description", "nominal", "amount",
            "debit", "kredit", "credit", "ref", "jenis", "type",
        )
        rows.take(15).forEachIndexed { idx, row ->
            val matches = row.count { cell ->
                val n = cell.trim().lowercase()
                keywords.any { n.contains(it) }
            }
            if (matches >= 2) return idx
        }
        return 0
    }
}

// ---------------------------------------------------------------------- PDF

/**
 * Parser PDF digital. Bila PDF ternyata hasil pindaian (tanpa lapisan teks),
 * melempar penanda agar koordinator beralih ke jalur OCR — persyaratan B.4.
 */
class PdfStatementParser : StatementParser {

    override val supportedTypes = setOf(StatementFileType.PDF_DIGITAL)

    override fun parse(
        bytes: ByteArray,
        fileName: String,
        manualMapping: ColumnMapping?,
    ): StatementParserOutput {
        val lines = PdfTextExtractor.extractLines(bytes.inputStream())
        return parseTextLines(lines)
    }

    companion object {
        /**
         * Logika bersama PDF digital & OCR: coba model TABEL (baris dengan
         * pemisah spasi rapat) dulu; bila tidak konsisten, pakai parser baris
         * tunggal [StatementLineParser].
         */
        fun parseTextLines(lines: List<String>): StatementParserOutput {
            if (lines.isEmpty()) {
                throw StatementImportException("Tidak ada teks yang bisa dibaca dari dokumen.")
            }
            val tableAttempt = tryParseAsTable(lines)
            if (tableAttempt != null) return tableAttempt

            val rows = StatementLineParser.parse(lines)
            if (rows.isEmpty()) {
                throw StatementImportException(
                    "Teks dokumen terbaca, tetapi tidak ada baris transaksi " +
                        "(tanggal + nominal) yang dikenali.",
                )
            }
            return StatementParserOutput(
                rows = rows,
                detectedMapping = null,
                headerRow = emptyList(),
                sampleRows = emptyList(),
                rawRowCount = lines.size,
                warnings = listOf("Dokumen dibaca sebagai teks bebas — periksa hasilnya dengan teliti."),
                textSample = lines.firstOrNull().orEmpty(),
            )
        }

        /**
         * PDF digital sering berbentuk tabel dengan kolom dipisah ≥ 2 spasi.
         * Bila ≥ 40% baris punya jumlah kolom konsisten (≥ 3) → perlakukan tabel.
         */
        private fun tryParseAsTable(lines: List<String>): StatementParserOutput? {
            val candidateRows = lines.map { it.split(Regex("\\s{2,}|\\s*\\|\\s*")) }
            val columnCounts = candidateRows.groupingBy { it.size }.eachCount()
            val (dominantCount, dominantRows) = columnCounts.maxByOrNull { it.value }
                ?.let { it.key to it.value } ?: return null
            if (dominantCount < 3 || dominantRows < (lines.size * 0.4)) return null

            val filtered = candidateRows.filter { it.size == dominantCount }

            // Baris header: baris pertama yang tidak punya sel tanggal maupun nominal.
            val headerIdx = filtered.indexOfFirst { row ->
                val hasDate = row.any { c -> looksLikeDateCell(c) }
                val hasAmount = row.any { c ->
                    com.fantrative.transactionflow.domain.statement.StatementAmountParser
                        .parseAbsolute(c) != null
                }
                !hasDate && !hasAmount
            }
            val header = if (headerIdx >= 0) filtered[headerIdx] else emptyList()
            val data = if (headerIdx >= 0) filtered.drop(headerIdx + 1) else filtered
            if (data.isEmpty()) return null

            val mapping = com.fantrative.transactionflow.domain.statement
                .StatementColumnDetector.detect(header, data.take(30)) ?: return null
            val parsed = com.fantrative.transactionflow.domain.statement
                .StatementTableParser.parse(data, mapping)
            return StatementParserOutput(
                rows = parsed,
                detectedMapping = mapping,
                headerRow = header,
                sampleRows = data.take(5),
                rawRowCount = data.size,
                textSample = header.joinToString(" | "),
            )
        }

        private fun looksLikeDateCell(c: String): Boolean =
            com.fantrative.transactionflow.domain.statement.StatementDateParser
                .looksLikeDate(c.trim())
    }
}

// ---------------------------------------------------------------------- OCR

/**
 * Parser OCR: menerima TEKS hasil OCR (dari foto atau PDF pindaian via
 * PdfRenderer + ML Kit) dan memakai logika bersama PDF.
 */
class OcrStatementParser : StatementParser {

    override val supportedTypes = setOf(StatementFileType.PDF_SCAN, StatementFileType.IMAGE)

    override fun parse(
        bytes: ByteArray,
        fileName: String,
        manualMapping: ColumnMapping?,
    ): StatementParserOutput {
        val text = String(bytes, Charsets.UTF_8)
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) {
            throw StatementImportException("OCR tidak menghasilkan teks yang bisa dibaca.")
        }
        return PdfStatementParser.parseTextLines(lines)
    }
}

// ------------------------------------------------------------------ registry

/**
 * Registry parser — penyedia baru cukup mendaftarkan adapter tambahan
 * (persyaratan D) tanpa mengubah seluruh sistem.
 */
@Singleton
class StatementParserRegistry @Inject constructor() {
    private val parsers = mutableListOf<StatementParser>()

    init {
        register(CsvStatementParser())
        register(ExcelStatementParser())
        register(PdfStatementParser())
        register(OcrStatementParser())
    }

    fun register(parser: StatementParser) {
        parsers.add(parser)
    }

    fun resolve(fileType: StatementFileType): StatementParser =
        parsers.firstOrNull { fileType in it.supportedTypes }
            ?: throw StatementImportException(
                "Belum ada parser untuk jenis berkas ini.",
            )
}
