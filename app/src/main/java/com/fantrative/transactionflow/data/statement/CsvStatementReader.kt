package com.fantrative.transactionflow.data.statement

import com.fantrative.transactionflow.domain.statement.StatementImportException

/**
 * Pembaca CSV untuk e-statement — murni JVM (tanpa dependensi) sehingga mudah
 * diuji unit test dan aman dipakai di semua perangkat.
 *
 * Menangani variasi nyata:
 * - Pembatas: `;`, `,`, atau TAB (di-cek otomatis dari isi baris pertama).
 * - Kutip ganda `"` dengan escape `""`.
 * - BOM UTF-8 di awal berkas.
 * - Baris kosong dilewati.
 * - Jumlah kolom boleh tidak seragam antar baris.
 */
object CsvStatementReader {

    /** Batas ukuran teks yang dibaca (anti file raksasa). */
    private const val MAX_CHARS = 5_000_000

    fun read(text: String): List<List<String>> {
        val cleaned = removeBom(text)
        if (cleaned.isBlank()) return emptyList()
        val delimiter = detectDelimiter(cleaned)
        val rows = mutableListOf<List<String>>()
        val current = StringBuilder()
        val row = mutableListOf<String>()
        var inQuotes = false
        var i = 0

        fun endCell() {
            row.add(current.toString())
            current.clear()
        }

        fun endRow() {
            endCell()
            if (row.any { it.isNotBlank() }) rows.add(row.toList())
            row.clear()
        }

        while (i < cleaned.length && rows.size < 20_000) {
            if (cleaned.length > MAX_CHARS) {
                throw StatementImportException("Berkas CSV terlalu besar untuk diproses.")
            }
            val c = cleaned[i]
            when {
                c == '"' && i + 1 < cleaned.length && cleaned[i + 1] == '"' && inQuotes -> {
                    current.append('"')
                    i += 2
                    continue
                }
                c == '"' -> inQuotes = !inQuotes
                !inQuotes && c == delimiter -> endCell()
                !inQuotes && (c == '\n') -> endRow()
                !inQuotes && c == '\r' -> Unit // CRLF: abaikan \r
                else -> current.append(c)
            }
            i++
        }
        // Baris terakhir tanpa newline.
        if (current.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    /** Deteksi pembatas yang paling sering muncul pada baris pertama berisi teks. */
    fun detectDelimiter(text: String): Char {
        val firstMeaningful = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return ';'
        val candidates = listOf(';', ',', '\t')
        return candidates.maxByOrNull { sep -> firstMeaningful.count { it == sep } } ?: ';'
    }

    private val BOM = '\uFEFF'

    private fun removeBom(text: String): String =
        if (text.startsWith(BOM)) text.substring(1) else text
}
