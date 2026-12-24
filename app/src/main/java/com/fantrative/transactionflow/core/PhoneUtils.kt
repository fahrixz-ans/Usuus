package com.fantrative.transactionflow.core

/**
 * Utilitas nomor telepon murni: daftar kode negara, normalisasi ke format
 * internasional E.164 (+62xxxxxxxxxx), validasi, dan penyamaan (masking).
 * Semua fungsi murni sehingga mudah diuji unit test.
 */
object PhoneUtils {

    /** Satu pilihan kode negara pada pemilih. */
    data class CountryOption(
        val iso: String,
        val name: String,
        val dialCode: String,
    ) {
        val display: String get() = "$name ($dialCode)"
    }

    /** Kode negara tersedia (Indonesia paling depan karena pasar utama). */
    val COUNTRIES: List<CountryOption> = listOf(
        CountryOption("ID", "Indonesia", "+62"),
        CountryOption("MY", "Malaysia", "+60"),
        CountryOption("SG", "Singapura", "+65"),
        CountryOption("BN", "Brunei", "+673"),
        CountryOption("TH", "Thailand", "+66"),
        CountryOption("VN", "Vietnam", "+84"),
        CountryOption("PH", "Filipina", "+63"),
        CountryOption("IN", "India", "+91"),
        CountryOption("SA", "Arab Saudi", "+966"),
        CountryOption("AE", "UEA", "+971"),
        CountryOption("HK", "Hong Kong", "+852"),
        CountryOption("JP", "Jepang", "+81"),
        CountryOption("KR", "Korea Selatan", "+82"),
        CountryOption("CN", "Tiongkok", "+86"),
        CountryOption("AU", "Australia", "+61"),
        CountryOption("NL", "Belanda", "+31"),
        CountryOption("DE", "Jerman", "+49"),
        CountryOption("GB", "Inggris", "+44"),
        CountryOption("US", "Amerika Serikat", "+1"),
    )

    /** Negara default: Indonesia (+62). */
    val DEFAULT_COUNTRY: CountryOption = COUNTRIES.first()

    /** Digit nasional setelah kode negara: 6–13 digit. */
    private val NATIONAL_LENGTH = 6..13

    /**
     * Normalisasi input bebas menjadi E.164 atau null bila tidak valid.
     * Contoh: "0812-3456-7890" + Indonesia -> "+6281234567890".
     * Angka 0 depan (trunk prefix Indonesia) otomatis dibuang.
     */
    fun normalizeToE164(nationalInput: String, country: CountryOption): String? {
        val digits = nationalInput.filter { it.isDigit() }
        if (digits.isEmpty()) return null
        val national = digits.dropWhile { it == '0' }
        if (national.length !in NATIONAL_LENGTH) return null
        val dialDigits = country.dialCode.filter { it.isDigit() }
        // E.164: maksimum 15 digit termasuk kode negara.
        if (national.length + dialDigits.length > 15) return null
        return "+$dialDigits$national"
    }

    /** Validasi nomor sudah dalam format E.164 penuh. */
    fun isValidE164(e164: String): Boolean {
        if (!e164.startsWith("+")) return false
        val digits = e164.drop(1)
        if (digits.length !in 8..15) return false
        if (digits.any { !it.isDigit() }) return false
        return COUNTRIES.any { digits.startsWith(it.dialCode.filter { c -> c.isDigit() }) }
    }

    /**
     * Samarkan nomor untuk ditampilkan di layar OTP:
     * "+6281234567890" -> "+62 •••• •67890" (awalan & akhiran terlihat).
     */
    fun maskPhone(e164: String): String {
        if (!isValidE164(e164)) return e164.map { '•' }.joinToString("")
        val keepStart = 4  // "+62" + 1 digit berikutnya
        val keepEnd = 3
        if (e164.length <= keepStart + keepEnd) return e164
        val start = e164.take(keepStart)
        val end = e164.takeLast(keepEnd)
        val middle = e164.length - keepStart - keepEnd
        return "$start ${repeatChar('•', middle)} $end"
    }

    private fun repeatChar(c: Char, times: Int): String = buildString {
        repeat(times) { append(c) }
    }
}
