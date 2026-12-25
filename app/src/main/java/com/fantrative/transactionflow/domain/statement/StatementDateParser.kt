package com.fantrative.transactionflow.domain.statement

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Parser tanggal/waktu teks e-statement (addendum persyaratan E).
 * Mendukung format umum perbankan Indonesia + internasional:
 * - 31/12/2026, 31-12-2026, 31/12/26, 31-12-26
 * - 2026-12-31, 2026/12/31
 * - 31 Des 2026, 31 Desember 2026, 31 Dec 2026, 31 December 2026
 * - 31Des2026 / 31-Des-2026 / 31 Des, 2026
 * - Serial Excel (double hari sejak 1899-12-30) untuk kolom XLSX bertipe angka.
 *
 * Waktu: HH:mm, HH:mm:ss, HH.mm (bank kadang pakai titik), HHmmss.
 */
object StatementDateParser {

    private val MONTHS = mapOf(
        // Indonesia
        "jan" to 1, "januari" to 1, "feb" to 2, "februari" to 2, "mar" to 3,
        "maret" to 3, "apr" to 4, "april" to 4, "mei" to 5, "jun" to 6,
        "juni" to 6, "jul" to 7, "juli" to 7, "agu" to 8, "agustus" to 8,
        "ags" to 8, "aug" to 8, "sep" to 9, "september" to 9, "okt" to 10,
        "oktober" to 10, "oct" to 10, "nov" to 11, "november" to 11,
        "des" to 12, "desember" to 12, "dec" to 12, "december" to 12,
        // Inggris
        "may" to 5, "june" to 6, "july" to 7,
    )

    private val NUMERIC_PATTERNS = listOf(
        DateTimeFormatter.ofPattern("d/M/yyyy"),
        DateTimeFormatter.ofPattern("d-M-yyyy"),
        DateTimeFormatter.ofPattern("d/M/yy"),
        DateTimeFormatter.ofPattern("d-M-yy"),
        DateTimeFormatter.ofPattern("yyyy-M-d"),
        DateTimeFormatter.ofPattern("yyyy/M/d"),
    )

    /**
     * Parse tanggal dari teks bebas. Null bila tidak dikenali.
     * Tanggal tahun 2 digit: ≥51 dianggap 19xx, selain itu 20xx.
     */
    fun parseDate(raw: String): LocalDate? {
        val text = raw.trim()
        if (text.isEmpty()) return null

        // Coba pola numerik dulu (paling umum).
        for (pattern in NUMERIC_PATTERNS) {
            runCatching {
                var d = LocalDate.parse(text, pattern)
                if (d.year < 100) {
                    val fullYear = if (d.year >= 51) 1900 + d.year else 2000 + d.year
                    d = d.withYear(fullYear)
                }
                // Pola "yy" milik java.time memetakan 98 → 2098; kembalikan ke 1998.
                if (d.year in 2051..2099) d = d.withYear(d.year - 100)
                if (d.year in 1970..2100) return d
            }
        }

        // Pola nama bulan: dd MMM yyyy — bulan boleh huruf besar/kecil.
        val monthRegex = Regex("""(\d{1,2})\s*[-/ ]?\s*([A-Za-z]{3,9})\.?,?\s*[-/ ]?\s*(\d{2,4})""")
        monthRegex.find(text)?.let { m ->
            val day = m.groupValues[1].toIntOrNull() ?: return null
            val month = MONTHS[m.groupValues[2].lowercase()] ?: return null
            var year = m.groupValues[3].toIntOrNull() ?: return null
            if (year < 100) year = if (year >= 51) 1900 + year else 2000 + year
            return runCatching { LocalDate.of(year, month, day) }.getOrNull()
        }
        // Pola yyyy MMM dd (lebih jarang).
        val yearFirstRegex = Regex("""(\d{4})\s*[-/ ]\s*([A-Za-z]{3,9})\.?,?\s*[-/ ]\s*(\d{1,2})""")
        yearFirstRegex.find(text)?.let { m ->
            val year = m.groupValues[1].toIntOrNull() ?: return null
            val month = MONTHS[m.groupValues[2].lowercase()] ?: return null
            val day = m.groupValues[3].toIntOrNull() ?: return null
            return runCatching { LocalDate.of(year, month, day) }.getOrNull()
        }

        return null
    }

    /** Parse waktu HH:mm / HH:mm:ss / HH.mm / HHmmss. Null bila tidak dikenali. */
    fun parseTime(raw: String): LocalTime? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        listOf(
            Regex("""^(\d{1,2}):(\d{2}):(\d{2})$"""),
            Regex("""^(\d{1,2})[.](\d{2})[.](\d{2})$"""),
        ).forEach { regex ->
            regex.find(text)?.let { m ->
                val h = m.groupValues[1].toIntOrNull() ?: return@forEach
                val min = m.groupValues[2].toIntOrNull() ?: return@forEach
                val s = m.groupValues[3].toIntOrNull() ?: return@forEach
                return runCatching { LocalTime.of(h, min, s) }.getOrNull()
            }
        }
        Regex("""^(\d{1,2}):(\d{2})$""").find(text)?.let { m ->
            val h = m.groupValues[1].toIntOrNull() ?: return null
            val min = m.groupValues[2].toIntOrNull() ?: return null
            return runCatching { LocalTime.of(h, min) }.getOrNull()
        }
        // Format HH.mm dua bagian (beberapa bank memakai titik).
        Regex("""^(\d{1,2})[.](\d{2})$""").find(text)?.let { m ->
            val h = m.groupValues[1].toIntOrNull() ?: return null
            val min = m.groupValues[2].toIntOrNull() ?: return null
            return runCatching { LocalTime.of(h, min) }.getOrNull()
        }
        Regex("""^(\d{6})$""").find(text)?.let { m ->
            val v = m.groupValues[1]
            return runCatching {
                LocalTime.of(v.substring(0, 2).toInt(), v.substring(2, 4).toInt(), v.substring(4, 6).toInt())
            }.getOrNull()
        }
        return null
    }

    /**
     * Kolom tanggal+waktu sering digabung: "31/12/2026 14:05".
     * Mengembalikan LocalDateTime bila keduanya ada.
     */
    fun parseDateTime(raw: String): LocalDateTime? {
        val parts = raw.trim().split(Regex("\\s+"), limit = 2)
        if (parts.isEmpty()) return null
        val date = parseDate(parts[0]) ?: return null
        val time = if (parts.size > 1) parseTime(parts[1]) else null
        return LocalDateTime.of(date, time ?: LocalTime.MIDNIGHT)
    }

    /** Serial tanggal Excel (hari sejak 1899-12-30, double). */
    fun fromExcelSerial(serial: Double): LocalDate? {
        if (serial < 60.0 || serial > 90000.0) return null
        return runCatching { LocalDate.of(1899, 12, 30).plusDays(serial.toLong()) }.getOrNull()
    }

    /** Cek cepat apakah teks MIRIP tanggal (dipakai deteksi kolom otomatis). */
    fun looksLikeDate(raw: String): Boolean = parseDate(raw) != null

    /** Cek cepat apakah teks mirip waktu. */
    fun looksLikeTime(raw: String): Boolean = parseTime(raw) != null
}
