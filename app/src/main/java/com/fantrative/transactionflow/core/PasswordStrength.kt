package com.fantrative.transactionflow.core

/**
 * Indikator kekuatan kata sandi (murni, mudah diuji).
 * Syarat minimum pendaftaran tetap dipegang InputValidator.validatePassword
 * (min. 8 karakter, huruf + angka); kelas ini hanya memberi umpan balik visual.
 */
object PasswordStrength {

    enum class Level(val label: String) {
        WEAK("Lemah"),
        MEDIUM("Sedang"),
        STRONG("Kuat"),
    }

    /**
     * Skor 0–5: panjang >= 8, panjang >= 12, ada huruf, ada angka,
     * campuran besar-kecil, ada simbol.
     */
    fun score(password: String): Int {
        var score = 0
        if (password.length >= 8) score++
        if (password.length >= 12) score++
        if (password.any { it.isLetter() }) score++
        if (password.any { it.isDigit() }) score++
        if (password.any { it.isLowerCase() } && password.any { it.isUpperCase() }) score++
        if (password.any { !it.isLetterOrDigit() } && password.isNotEmpty()) score++
        return score
    }

    /** Level dari skor; kata sandi di bawah syarat minimum selalu LEMAH. */
    fun evaluate(password: String): Level {
        val validation = InputValidator.validatePassword(password)
        if (validation != InputValidator.PasswordValidation.Valid) return Level.WEAK
        return when (score(password)) {
            in 0..2 -> Level.WEAK
            3 -> Level.MEDIUM
            else -> Level.STRONG
        }
    }
}
