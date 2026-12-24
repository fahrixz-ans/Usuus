package com.fantrative.transactionflow.domain.auth

/**
 * Kebijakan OTP Firebase Phone Authentication (murni, mudah diuji).
 * Batas tambahan sisi klien selain anti-abuse bawaan Firebase.
 */
object OtpPolicy {

    /** Detik hitung mundur sebelum tombol "Kirim Ulang" aktif lagi. */
    const val RESEND_SECONDS: Int = 60

    /** Waktu tunggu (timeout) verifikasi Firebase dalam detik. */
    const val VERIFICATION_TIMEOUT_SECONDS: Long = 60L

    /** Percobaan memasukkan kode sebelum pengguna diminta kirim ulang. */
    const val MAX_VERIFY_ATTEMPTS: Int = 5

    /** Panjang kode OTP Firebase standar. */
    const val OTP_LENGTH: Int = 6

    /** Boleh kirim ulang hanya bila hitung mundur selesai. */
    fun canResend(secondsRemaining: Int): Boolean = secondsRemaining <= 0

    /** Kunci verifikasi terblokir setelah terlalu banyak percobaan gagal. */
    fun isAttemptLimitReached(attempts: Int): Boolean = attempts >= MAX_VERIFY_ATTEMPTS
}
