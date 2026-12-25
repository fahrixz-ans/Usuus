package com.fantrative.transactionflow.core

/**
 * Format mata uang Rupiah yang deterministik (tidak bergantung pada locale perangkat)
 * agar tampilan konsisten di semua perangkat.
 */
object CurrencyUtils {

    /**
     * Batas nominal wajar: setengah dari Long.MAX_VALUE agar operasi penjumlahan
     * aritmetika saldo tidak pernah meluap (overflow).
     */
    const val MAX_SANE_AMOUNT: Long = Long.MAX_VALUE / 2

    /** 12500 -> "Rp12.500" ; -12500 -> "-Rp12.500" */
    fun formatRupiah(amount: Long): String {
        val sign = if (amount < 0) "-" else ""
        val digits = kotlin.math.abs(amount).toString()
        val grouped = buildString {
            val first = digits.length % 3
            if (first > 0) append(digits.substring(0, first))
            var i = first
            while (i < digits.length) {
                if (isNotEmpty()) append('.')
                append(digits.substring(i, i + 3))
                i += 3
            }
        }
        return sign + "Rp" + grouped
    }

    /** Versi ringkas untuk grafik: 1.250.000 -> "1,25 jt". */
    fun formatCompact(amount: Long): String {
        val abs = kotlin.math.abs(amount)
        return when {
            abs >= 1_000_000_000 -> trimDecimal(abs / 1_000_000_000.0) + " M"
            abs >= 1_000_000 -> trimDecimal(abs / 1_000_000.0) + " jt"
            abs >= 1_000 -> trimDecimal(abs / 1_000.0) + " rb"
            else -> abs.toString()
        }
    }

    private fun trimDecimal(value: Double): String {
        val rounded = Math.round(value * 100.0) / 100.0
        val s = rounded.toString()
        return if (s.endsWith(".0")) s.dropLast(2) else s.replace('.', ',')
    }

    /** "12.500" / "12500" / "Rp 12.500" -> 12500. Null bila tidak valid/kosong/nol. */
    fun parseAmount(input: String): Long? {
        val cleaned = input.filter { it.isDigit() }
        if (cleaned.isEmpty()) return null
        return cleaned.toLongOrNull()?.takeIf { it in 1..MAX_SANE_AMOUNT }
    }
}
