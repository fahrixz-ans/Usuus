package com.fantrative.transactionflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pengujian normalisasi E.164, validasi, dan masking nomor telepon. */
class PhoneUtilsTest {

    private val indonesia = PhoneUtils.DEFAULT_COUNTRY

    @Test
    fun `nomor indonesia dengan nol depan dinormalisasi ke E164`() {
        assertEquals("+628123456789", PhoneUtils.normalizeToE164("0812-3456-789", indonesia))
    }

    @Test
    fun `nomor tanpa nol depan tetap valid`() {
        assertEquals("+628123456789", PhoneUtils.normalizeToE164("8123456789", indonesia))
    }

    @Test
    fun `spasi dan simbol dibuang`() {
        assertEquals("+6281234567890", PhoneUtils.normalizeToE164(" 812 3456 7890 ", indonesia))
    }

    @Test
    fun `kode negara lain dipakai sesuai pilihan`() {
        val malaysia = PhoneUtils.COUNTRIES.first { it.iso == "MY" }
        assertEquals("+60123456789", PhoneUtils.normalizeToE164("0123456789", malaysia))
    }

    @Test
    fun `nomor kosong ditolak`() {
        assertNull(PhoneUtils.normalizeToE164("", indonesia))
        assertNull(PhoneUtils.normalizeToE164("   ", indonesia))
    }

    @Test
    fun `nomor terlalu pendek ditolak`() {
        assertNull(PhoneUtils.normalizeToE164("123", indonesia))
    }

    @Test
    fun `nomor terlalu panjang ditolak`() {
        assertNull(PhoneUtils.normalizeToE164("123456789012345678", indonesia))
    }

    @Test
    fun `semua nol ditolak`() {
        assertNull(PhoneUtils.normalizeToE164("0000000", indonesia))
    }

    @Test
    fun `validasi E164 menerima format benar`() {
        assertTrue(PhoneUtils.isValidE164("+628123456789"))
    }

    @Test
    fun `validasi E164 menolak format salah`() {
        assertFalse(PhoneUtils.isValidE164("628123456789")) // tanpa +
        assertFalse(PhoneUtils.isValidE164("+62")) // terlalu pendek
        assertFalse(PhoneUtils.isValidE164("+62abc")) // bukan digit
        assertFalse(PhoneUtils.isValidE164("+99123456789")) // kode negara tak dikenal
    }

    @Test
    fun `masking menyembunyikan bagian tengah`() {
        val masked = PhoneUtils.maskPhone("+628123456789")
        assertNotNull(masked)
        assertTrue(masked.startsWith("+62"))
        assertTrue(masked.endsWith("789"))
        assertFalse(masked.contains("3456"))
    }

    @Test
    fun `masking nomor pendek tidak crash`() {
        // 9 karakter: tetap di-masking tanpa exception.
        assertEquals("+628 •• 345", PhoneUtils.maskPhone("+62812345"))
    }

    @Test
    fun `negara default adalah indonesia`() {
        assertEquals("ID", PhoneUtils.DEFAULT_COUNTRY.iso)
        assertEquals("+62", PhoneUtils.DEFAULT_COUNTRY.dialCode)
    }
}
