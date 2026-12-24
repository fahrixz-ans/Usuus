package com.fantrative.transactionflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pengujian format Rupiah deterministik dan validasi input. */
class CoreUtilsTest {

    // ---------------- CurrencyUtils ----------------

    @Test
    fun `format rupiah dengan pemisah ribuan titik`() {
        assertEquals("Rp0", CurrencyUtils.formatRupiah(0))
        assertEquals("Rp500", CurrencyUtils.formatRupiah(500))
        assertEquals("Rp12.500", CurrencyUtils.formatRupiah(12_500))
        assertEquals("Rp1.234.567", CurrencyUtils.formatRupiah(1_234_567))
        assertEquals("-Rp25.000", CurrencyUtils.formatRupiah(-25_000))
    }

    @Test
    fun `format ringkas untuk grafik`() {
        assertEquals("1,2 jt", CurrencyUtils.formatCompact(1_200_000))
        assertEquals("25 rb", CurrencyUtils.formatCompact(25_000))
        assertEquals("500", CurrencyUtils.formatCompact(500))
        assertEquals("1,5 M", CurrencyUtils.formatCompact(1_500_000_000))
    }

    @Test
    fun `parse nominal dari berbagai bentuk`() {
        assertEquals(12_500L, CurrencyUtils.parseAmount("12500"))
        assertEquals(12_500L, CurrencyUtils.parseAmount("12.500"))
        assertEquals(12_500L, CurrencyUtils.parseAmount("Rp 12.500"))
        assertNull(CurrencyUtils.parseAmount(""))
        assertNull(CurrencyUtils.parseAmount("abc"))
    }

    // ---------------- InputValidator ----------------

    @Test
    fun `validasi email`() {
        assertTrue(InputValidator.isValidEmail("budi@example.com"))
        assertTrue(InputValidator.isValidEmail("budi.adi+tag@kantor.co.id"))
        assertFalse(InputValidator.isValidEmail("budi@"))
        assertFalse(InputValidator.isValidEmail("budi"))
        assertFalse(InputValidator.isValidEmail("budi@domain"))
    }

    @Test
    fun `validasi password minimal 8 huruf dan angka`() {
        assertEquals(
            InputValidator.PasswordValidation.Valid,
            InputValidator.validatePassword("rahasia123"),
        )
        assertEquals(
            InputValidator.PasswordValidation.TooShort,
            InputValidator.validatePassword("abc12"),
        )
        assertEquals(
            InputValidator.PasswordValidation.MissingLetterOrDigit,
            InputValidator.validatePassword("rahasiapanjang"),
        )
        assertEquals(
            InputValidator.PasswordValidation.MissingLetterOrDigit,
            InputValidator.validatePassword("12345678"),
        )
    }

    @Test
    fun `validasi nama dan nominal`() {
        assertTrue(InputValidator.isValidName("Rekening Utama"))
        assertFalse(InputValidator.isValidName("   "))
        assertFalse(InputValidator.isValidName("x".repeat(61)))
        assertTrue(InputValidator.isValidAmount(1))
        assertFalse(InputValidator.isValidAmount(0))
        assertFalse(InputValidator.isValidAmount(-10))
    }
}
