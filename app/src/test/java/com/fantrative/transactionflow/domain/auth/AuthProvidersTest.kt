package com.fantrative.transactionflow.domain.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pengujian kebijakan OTP dan registry ketersediaan penyedia autentikasi.
 */
class OtpPolicyTest {

    @Test
    fun `kirim ulang hanya boleh setelah hitung mundur selesai`() {
        assertFalse(OtpPolicy.canResend(secondsRemaining = 60))
        assertFalse(OtpPolicy.canResend(secondsRemaining = 1))
        assertTrue(OtpPolicy.canResend(secondsRemaining = 0))
    }

    @Test
    fun `batas percobaan verifikasi tercapai pada maksimum`() {
        assertFalse(OtpPolicy.isAttemptLimitReached(attempts = 4))
        assertTrue(OtpPolicy.isAttemptLimitReached(attempts = 5))
        assertTrue(OtpPolicy.isAttemptLimitReached(attempts = 10))
    }

    @Test
    fun `konstanta OTP sesuai standar Firebase`() {
        assertEquals(6, OtpPolicy.OTP_LENGTH)
        assertEquals(60, OtpPolicy.RESEND_SECONDS)
        assertEquals(60L, OtpPolicy.VERIFICATION_TIMEOUT_SECONDS)
    }
}

class AuthProviderRegistryTest {

    @Test
    fun `google tampil hanya bila flag aktif dan web client id ada`() {
        val tersedia = AuthProviderRegistry.resolve(googleWebClientIdConfigured = true)
        assertTrue(tersedia.google)

        val tidakTersedia = AuthProviderRegistry.resolve(googleWebClientIdConfigured = false)
        assertFalse(tidakTersedia.google)
    }

    @Test
    fun `email telepon dan tamu aktif secara default`() {
        val availability = AuthProviderRegistry.resolve(googleWebClientIdConfigured = false)
        assertTrue(availability.emailPassword)
        assertTrue(availability.phone)
        assertTrue(availability.anonymous)
        // Apple belum dikonfigurasi → tombol disembunyikan.
        assertFalse(availability.apple)
    }

    @Test
    fun `ada metode alternatif selama telepon atau tamu aktif`() {
        val availability = AuthProviderRegistry.resolve(googleWebClientIdConfigured = false)
        assertTrue(availability.anyAlternative)
    }

    @Test
    fun `label penyedia ramah pengguna`() {
        assertEquals("Email & Kata Sandi", AuthProviderRegistry.labelOf("password"))
        assertEquals("Nomor Telepon", AuthProviderRegistry.labelOf("phone"))
        assertEquals("Google", AuthProviderRegistry.labelOf("google.com"))
        assertEquals("Apple", AuthProviderRegistry.labelOf("apple.com"))
        assertEquals("custom", AuthProviderRegistry.labelOf("custom"))
    }
}
