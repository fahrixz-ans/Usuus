package com.fantrative.transactionflow.domain.statement

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Parser nominal uang dari teks e-statement (addendum persyaratan E).
 *
 * Menangani variasi format nyata antar bank/e-wallet:
 * - Simbol mata uang: "Rp", "Rp.", "IDR", "rupiah" (huruf besar/kecil).
 * - Pemisah ribuan & desimal campuran: "1.234.567" (id), "1,234,567" (en),
 *   "1.234.567,89" (id dengan sen), "1,234,567.89" (en dengan sen).
 * - Tanda negatif: "-1.234", "(1.234)", "1.234-" (akuntansi).
 * - Spasi biasa & non-breaking (U+00A0).
 *
 * Jaminan:
 * - Nominal yang dikembalikan adalah SATU nilai Long Rupiah BULAT.
 * - Pemisah ribuan/desimal tidak mengubah nilai nominal sama sekali.
 * - Desimal dibulatkan HALF-AWAY-FROM-ZERO ke Rupiah terdekat, konsisten
 *   untuk nilai positif maupun negatif.
 */
object StatementAmountParser {

    private val CURRENCY_TOKENS = listOf(
        "Rupiah", "rupiah", "Rpiah", "Rp.", "Rp", "IDR", "RP",
    )

    /**
     * Parse teks nominal menjadi Long Rupiah bertanda
     * (negatif = uang keluar). Null bila teks bukan angka yang berarti.
     */
    fun parseSigned(raw: String): Long? {
        var text = raw
            .replace("\u00A0", " ") // non-breaking space
            .replace("\u200E", "") // LTR mark
            .replace("\u200B", "") // zero-width space
            .trim()
        if (text.isEmpty()) return null

        // Tanda negatif gaya akuntansi: (1.234)
        val parenNegative = text.startsWith("(") && text.endsWith(")")
        if (parenNegative) text = text.removeSurrounding("(", ")").trim()

        // Buang simbol mata uang (di awal maupun akhir).
        // PENTING: token di-quote agar '.' pada "Rp." tidak berarti "karakter apa pun".
        for (token in CURRENCY_TOKENS.sortedByDescending { it.length }) {
            val q = Regex.escape(token)
            text = text.replaceFirst("(?i)^$q".toRegex(), "")
                .replaceFirst("(?i)^\\s*$q".toRegex(), "")
                .replaceFirst("(?i)$q$".toRegex(), "")
                .trim()
        }
        if (text.isEmpty()) return null

        var negative = parenNegative
        if (text.startsWith("-")) {
            negative = true
            text = text.removePrefix("-").trim()
        }
        if (text.startsWith("+")) {
            text = text.removePrefix("+").trim()
        }
        if (text.endsWith("-")) {
            negative = true
            text = text.removeSuffix("-").trim()
        }
        if (text.isEmpty()) return null

        // Ambil hanya karakter angka, pemisah, dan tanda.
        val allowed = text.filter { (it in '0'..'9') || it == '.' || it == ',' }
        if (allowed.isEmpty() || allowed.none { it in '0'..'9' }) return null

        val (integerPart, fractionPart) = splitIntFraction(allowed) ?: return null
        if (integerPart.length > 15) return null // anti-overflow

        val whole = integerPart.ifEmpty { "0" }.toLongOrNull() ?: return null
        val cents = fractionPart
            .padEnd(fractionPart.length.coerceAtMost(2), '0')
            .take(2)
            .toIntOrNull() ?: 0

        // Nilai dalam sen, lalu dibulatkan ke Rupiah (half away from zero).
        val wholes = whole * 100
        val totalSen = if (negative) -(abs(wholes) + cents) else (wholes + cents)
        val sign = if (totalSen < 0) -1L else 1L
        val rupiah = sign * (abs(totalSen).toDouble() / 100.0).roundToLong()
        return rupiah
    }

    /**
     * Pisahkan string "1.234.567,89" menjadi ("1234567", "89").
     * Aturan:
     * - Titik & koma BERSAMAAN → pemisah TERAKHIR adalah desimal, sisanya ribuan.
     * - HANYA satu jenis, muncul > 1 kali → SEMUA adalah pemisah ribuan
     *   (mis. "1.250.000" = 1250000, bukan desimal!).
     * - Hanya satu jenis, tepat satu kali, diikuti 3 digit → pemisah ribuan
     *   (konvensi Indonesia: "1.500" = 1500).
     * - Hanya satu jenis, tepat satu kali, diikuti 1–2 digit → desimal.
     */
    internal fun splitIntFraction(text: String): Pair<String, String>? {
        val hasDot = text.contains('.')
        val hasComma = text.contains(',')
        if (!hasDot && !hasComma) return Pair(text, "")

        val lastDot = text.lastIndexOf('.')
        val lastComma = text.lastIndexOf(',')

        // Satu jenis separator, muncul berulang → semua ribuan.
        if (!hasComma && text.count { it == '.' } > 1) {
            return Pair(text.replace(".", "").replace(",", ""), "")
        }
        if (!hasDot && text.count { it == ',' } > 1) {
            return Pair(text.replace(".", "").replace(",", ""), "")
        }

        val decimalChar: Char? = when {
            hasDot && hasComma -> if (lastDot > lastComma) '.' else ','
            else -> null // satu separator tunggal: cek jumlah digit sesudahnya
        }

        if (decimalChar == null) {
            val sepIdx = if (hasDot) lastDot else lastComma
            val after = text.substring(sepIdx + 1)
            val before = text.substring(0, sepIdx)
            return when {
                after.length == 3 && before.isNotEmpty() ->
                    Pair(text.replace(".", "").replace(",", ""), "")

                after.length in 1..2 -> Pair(before, after) // desimal: "1500,50"

                else -> Pair(text.replace(".", "").replace(",", ""), "")
            }
        }

        val sepIdx = if (decimalChar == '.') lastDot else lastComma
        val intPart = text.substring(0, sepIdx)
        val fracPart = text.substring(sepIdx + 1)
        if (fracPart.any { it == '.' || it == ',' }) return null // struktur tak masuk akal
        return Pair(intPart.replace(".", "").replace(",", ""), fracPart)
    }

    /** Parse absolut (nilai tanpa tanda) — untuk kolom debit/kredit terpisah. */
    fun parseAbsolute(raw: String): Long? =
        parseSigned(raw)?.let { if (it == 0L) null else abs(it) }
}
