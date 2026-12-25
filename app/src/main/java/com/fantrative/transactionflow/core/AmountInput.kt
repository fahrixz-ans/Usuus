package com.fantrative.transactionflow.core

/**
 * Logika murni input nominal uang (Rupiah) untuk kolom formulir.
 * Semua fungsi deterministik dan tanpa dependensi Android agar mudah diuji.
 *
 * Konvensi:
 * - Nilai kanonis yang disimpan/dipancarkan komponen UI adalah STRING DIGIT SAJA,
 *   mis. "150000" (tanpa pemisah, tanpa "Rp", tanpa tanda minus).
 * - Nominal akhir adalah Long hasil [CurrencyUtils.parseAmount].
 *
 * Alasan pemisahan logika ini: input nominal harus kebal terhadap perbedaan
 * locale keyboard, separator desimal regional, dan paste teks acak.
 */
object AmountInput {

    /** Batas digit agar jauh dari batas Long (maks Rp999.999.999.999.999 = 15 digit). */
    const val MAX_DIGITS = 15

    /**
     * Saring masukan apa pun menjadi digit murni, maksimal [MAX_DIGITS] digit.
     * Menghapus: huruf, spasi, "Rp", pemisah ribuan/desimal, tanda minus,
     * karakter non-ASCII, dsb.
     */
    fun filter(raw: String): String {
        val digits = raw.filter { it in '0'..'9' }
        return if (digits.length > MAX_DIGITS) digits.take(MAX_DIGITS) else digits
    }

    /** "150000" -> "150.000" ; "" -> "" ; "500" -> "500". */
    fun group(digits: String): String {
        val d = filter(digits)
        if (d.isEmpty()) return ""
        val first = d.length % 3
        return buildString {
            if (first > 0) append(d.substring(0, first))
            var i = first
            while (i < d.length) {
                if (isNotEmpty()) append('.')
                append(d.substring(i, i + 3))
                i += 3
            }
        }
    }

    /**
     * Nilai Long dari string digit; null bila kosong, bukan angka valid, nol,
     * atau melebihi [CurrencyUtils.MAX_SANE_AMOUNT].
     * Nominal pemasukan/pengeluaran tidak boleh nol/negatif — nol ditolak.
     */
    fun parse(digits: String): Long? = CurrencyUtils.parseAmount(digits)

    /** Pesan galat standar untuk kolom nominal (null bila valid). */
    fun validate(digits: String): String? = when {
        digits.isBlank() -> "Nominal wajib diisi."
        parse(digits) == null -> "Nominal tidak valid — harus angka lebih dari 0."
        else -> null
    }
}
