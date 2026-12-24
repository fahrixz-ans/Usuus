package com.fantrative.transactionflow.core

/** Validasi input murni (mudah diuji unit test). */
object InputValidator {

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun isValidEmail(email: String): Boolean = EMAIL_REGEX.matches(email.trim())

    sealed interface PasswordValidation {
        data object Valid : PasswordValidation
        data object TooShort : PasswordValidation
        data object MissingLetterOrDigit : PasswordValidation
    }

    /** Minimal 8 karakter, minimal satu huruf dan satu angka. */
    fun validatePassword(password: String): PasswordValidation = when {
        password.length < 8 -> PasswordValidation.TooShort
        password.none { it.isLetter() } || password.none { it.isDigit() } ->
            PasswordValidation.MissingLetterOrDigit
        else -> PasswordValidation.Valid
    }

    /** Nama umum: tidak kosong, tidak lebih dari 60 karakter. */
    fun isValidName(name: String): Boolean = name.trim().length in 1..60

    /** Nominal transaksi: lebih dari 0. */
    fun isValidAmount(amount: Long): Boolean = amount > 0

    /** Batas minimum per akun: 0 berarti peringatan dimatikan, nilai lain harus > 0. */
    fun isValidThreshold(amount: Long): Boolean = amount >= 0
}
