package com.fantrative.transactionflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pengujian indikator kekuatan kata sandi. */
class PasswordStrengthTest {

    @Test
    fun `kata sandi di bawah syarat minimum selalu lemah`() {
        assertEquals(
            PasswordStrength.Level.WEAK,
            PasswordStrength.evaluate("abc123"), // terlalu pendek
        )
        assertEquals(
            PasswordStrength.Level.WEAK,
            PasswordStrength.evaluate("abcdefgh"), // tanpa angka
        )
        assertEquals(
            PasswordStrength.Level.WEAK,
            PasswordStrength.evaluate("12345678"), // tanpa huruf
        )
    }

    @Test
    fun `kata sandi minimum yang sah bisa sedang atau kuat`() {
        // 8 karakter huruf+angka tanpa variasi lain → skor rendah.
        val level = PasswordStrength.evaluate("abc12345")
        assertTrue(level != PasswordStrength.Level.WEAK)
    }

    @Test
    fun `kata sandi panjang campuran menjadi kuat`() {
        assertEquals(
            PasswordStrength.Level.STRONG,
            PasswordStrength.evaluate("KataSandi2024!"),
        )
    }

    @Test
    fun `skor naik seiring kompleksitas`() {
        val weak = PasswordStrength.score("abcdefgh")
        val medium = PasswordStrength.score("abcd1234")
        val strong = PasswordStrength.score("Abcd1234!xyz")
        assertTrue(strong > medium)
        assertTrue(medium >= weak)
    }

    @Test
    fun `kata sandi kosong skor nol`() {
        assertEquals(0, PasswordStrength.score(""))
    }
}
