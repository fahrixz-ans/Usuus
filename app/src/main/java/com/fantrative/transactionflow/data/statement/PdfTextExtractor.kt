package com.fantrative.transactionflow.data.statement

import com.fantrative.transactionflow.domain.statement.StatementImportException
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.Inflater

/**
 * Ekstraktor teks PDF minimalis untuk e-statement DIGITAL — tanpa dependensi
 * luar (pdfbox dkk. berukuran besar). Memakai pembacaan struktur berkas PDF
 * secara langsung: stream terkompresi FlateDecode + operator teks
 * (BT/ET, Td/TD/T*, Tj, TJ, ', ").
 *
 * ASUMSI JUJUR (disebut di pesan ke pengguna bila gagal):
 * - Encoding teks Latin/WinAnsi (standar untuk dokumen perbankan Indonesia).
 * - PDF terenkripsi/rusak/tidak berisi lapisan teks → gagal dengan pesan jelas;
 *   PDF hasil scan otomatis dialihkan ke jalur OCR oleh koordinator impor.
 *
 * Pengaman: maksimum 40 MB stream, 60 halaman.
 */
object PdfTextExtractor {

    private const val MAX_STREAM_BYTES = 40L * 1024 * 1024
    private const val MAX_PAGES = 60

    /** true bila teks bisa diekstrak (≥ [minChars] karakter). */
    fun hasTextLayer(input: InputStream): Boolean = try {
        extractLines(input).sumOf { it.length } >= 40
    } catch (e: StatementImportException) {
        false
    }

    /**
     * Ekstrak baris teks dari PDF digital.
     * @throws StatementImportException bila terenkripsi/rusak/tidak berlapis teks.
     */
    fun extractLines(input: InputStream): List<String> {
        val bytes = input.readBytes()
        if (bytes.size < 8 || !String(bytes.copyOfRange(0, 5), Charsets.US_ASCII).startsWith("%PDF")) {
            throw StatementImportException("Berkas bukan PDF yang valid.")
        }
        if (containsEncryptionDict(bytes)) {
            throw StatementImportException(
                "PDF terenkripsi/kata sandi — tidak dapat dibaca. " +
                    "Ekspor ulang tanpa kata sandi.",
            )
        }
        val pageCount = countPages(bytes)
        if (pageCount > MAX_PAGES) {
            throw StatementImportException(
                "PDF memiliki $pageCount halaman — maksimum $MAX_PAGES halaman.",
            )
        }

        val text = buildString {
            var i = 0
            while (i < bytes.size - 6) {
                val isStreamKeyword = bytes[i] == 's'.code.toByte() &&
                    bytes[i + 1] == 't'.code.toByte() &&
                    bytes[i + 2] == 'r'.code.toByte() &&
                    bytes[i + 3] == 'e'.code.toByte() &&
                    bytes[i + 4] == 'a'.code.toByte() &&
                    bytes[i + 5] == 'm'.code.toByte()
                if (isStreamKeyword) {
                    var j = i + 6
                    // Lewati EOL setelah kata "stream".
                    while (j < bytes.size && (bytes[j] == '\r'.code.toByte() || bytes[j] == '\n'.code.toByte())) j++
                    val endIdx = findKeyword(bytes, j, "endstream") ?: bytes.size
                    val streamBytes = bytes.copyOfRange(j, endIdx)
                    append(decompressBestEffort(streamBytes))
                }
                i++
            }
        }

        val lines = textToLines(text)
        if (lines.isEmpty()) {
            throw StatementImportException(
                "PDF ini tidak memiliki lapisan teks yang bisa dibaca " +
                    "(kemungkinan hasil pindaian). Gunakan jalur OCR.",
            )
        }
        return lines
    }

    // ---------------------------------------------------------- dekompresi

    private fun decompressBestEffort(data: ByteArray): String {
        if (data.isEmpty()) return ""
        // Coba zlib/FlateDecode.
        val inflated = tryInflate(data) ?: return ""
        return decodeContentStream(inflated)
    }

    private fun tryInflate(data: ByteArray): ByteArray? {
        if (data.isEmpty()) return null
        val attempts = listOf(
            // zlib standar (PDF FlateDecode umumnya ber-header).
            { Inflater(false) },
            // raw deflate tanpa header zlib.
            { Inflater(true) },
        )
        for (factory in attempts) {
            try {
                val inflater = factory()
                inflater.setInput(data)
                val out = ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (!inflater.finished()) {
                    val n = inflater.inflate(buf)
                    if (n > 0) {
                        out.write(buf, 0, n)
                        total += n
                        if (total > MAX_STREAM_BYTES) return null
                    } else {
                        // n == 0: habis input / butuh dictionary / data macet —
                        // pengaman agar tidak berputar tanpa akhir.
                        break
                    }
                }
                inflater.end()
                if (out.size() > 0) return out.toByteArray()
            } catch (e: Exception) {
                continue
            }
        }
        return null
    }

    // ------------------------------------------------------ operator teks PDF

    /** Ubah isi content-stream menjadi teks; baris baru pada Td/TD/T*. */
    internal fun decodeContentStream(content: ByteArray): String {
        val sb = StringBuilder()
        var i = 0
        val n = content.size
        fun match(kw: String, at: Int): Boolean {
            if (at + kw.length > n) return false
            for (k in kw.indices) {
                if (content[at + k] != kw[k].code.toByte()) return false
            }
            return true
        }

        while (i < n) {
            when {
                content[i] == '('.code.toByte() -> {
                    // String literal (operand Tj/TJ/') — baca dengan escape.
                    val (text, next) = readLiteralString(content, i)
                    sb.append(text)
                    i = next
                }
                match("Tj", i) || match("TJ", i) -> {
                    sb.append(' ')
                    i += 2
                }
                // T* = pindah baris berikutnya (leading) → pemisah baris.
                match("T*", i) || match("Td", i) || match("TD", i) || match("ET", i) || match("Tm", i) -> {
                    sb.append('\n')
                    i += 2
                }
                content[i] == '<'.code.toByte() && i + 1 < n && content[i + 1] == '<'.code.toByte() -> {
                    // lewati dictionary << ... >>
                    var depth = 2
                    var j = i + 2
                    while (j < n && depth > 0) {
                        if (content[j] == '<'.code.toByte() && j + 1 < n &&
                            content[j + 1] == '<'.code.toByte()
                        ) depth += 2
                        if (content[j] == '>'.code.toByte() && j + 1 < n &&
                            content[j + 1] == '>'.code.toByte()
                        ) {
                            depth -= 2
                            j++
                        }
                        j++
                    }
                    i = j
                }
                else -> i++
            }
        }
        return sb.toString()
    }

    /** Baca ( ... ) dengan escape \\( \\) \\\\ \\\\n. */
    private fun readLiteralString(content: ByteArray, start: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var i = start + 1
        val n = content.size
        while (i < n) {
            val c = content[i].toInt().toChar()
            when {
                c == '\\' && i + 1 < n -> {
                    when (val e = content[i + 1].toInt().toChar()) {
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        '(' -> sb.append('(')
                        ')' -> sb.append(')')
                        '\\' -> sb.append('\\')
                        else -> sb.append(e)
                    }
                    i += 2
                }
                c == ')' -> return Pair(sb.toString(), i + 1)
                else -> {
                    if (c.code >= 32 || c == '\n') sb.append(c)
                    i++
                }
            }
        }
        return Pair(sb.toString(), i)
    }

    /**
     * Pecah teks kumulatif menjadi baris. Spasi rapat INTERNAL DIJAGA agar
     * deteksi tabel (kolom dipisah ≥ 2 spasi) di [PdfStatementParser]
     * tetap bekerja — hanya spasi pinggir yang dibersihkan.
     */
    private fun textToLines(raw: String): List<String> = raw
        .split('\n')
        .map { it.trim() }
        .filter { it.isNotBlank() && it.any { it.isLetterOrDigit() } }

    // ------------------------------------------------------ utilitas struktur

    private fun containsEncryptionDict(bytes: ByteArray): Boolean =
        findKeywordAll(bytes, "/Encrypt").isNotEmpty()

    private fun countPages(bytes: ByteArray): Int {
        val positions = findKeywordAll(bytes, "/Type")
        var pages = 0
        for (p in positions) {
            val window = String(bytes.copyOfRange(p, minOf(p + 24, bytes.size)), Charsets.US_ASCII)
            if (window.contains("/Page") && !window.contains("/Pages")) pages++
        }
        return pages
    }

    private fun findKeyword(bytes: ByteArray, from: Int, keyword: String): Int? {
        val kw = keyword.toByteArray(Charsets.US_ASCII)
        var i = from
        while (i <= bytes.size - kw.size) {
            var ok = true
            for (k in kw.indices) {
                if (bytes[i + k] != kw[k]) {
                    ok = false
                    break
                }
            }
            if (ok) return i
            i++
        }
        return null
    }

    private fun findKeywordAll(bytes: ByteArray, keyword: String): List<Int> {
        val kw = keyword.toByteArray(Charsets.US_ASCII)
        val result = mutableListOf<Int>()
        var i = 0
        while (i <= bytes.size - kw.size) {
            var ok = true
            for (k in kw.indices) {
                if (bytes[i + k] != kw[k]) {
                    ok = false
                    break
                }
            }
            if (ok) {
                result.add(i)
                i += kw.size
            } else {
                i++
            }
        }
        return result
    }
}
