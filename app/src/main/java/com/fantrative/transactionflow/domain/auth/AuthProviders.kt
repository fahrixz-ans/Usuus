package com.fantrative.transactionflow.domain.auth

/**
 * Konfigurasi ketersediaan penyedia autentikasi — dikelola developer,
 * BUKAN diasumsikan bisa dibaca otomatis oleh Firebase Client SDK.
 *
 * Prinsip: penyedia yang tidak aktif TIDAK ditampilkan sebagai tombol login
 * yang tampak bisa dipakai. Perubahan nilai harus disertai verifikasi di
 * Firebase Console (Authentication → Sign-in method).
 */
object AuthProviders {

    // ID penyedia Firebase (providerData[i].providerId).
    const val PASSWORD = "password"
    const val PHONE = "phone"
    const val GOOGLE = "google.com"
    const val APPLE = "apple.com"
    const val FIREBASE = "firebase"

    // ------------------------------ flag developer ------------------------

    /** Email + kata sandi (aktif; butuh Email/Password diaktifkan di console). */
    const val EMAIL_PASSWORD_ENABLED: Boolean = true

    /** Nomor telepon OTP (aktif; butuh Phone diaktifkan di console). */
    const val PHONE_AUTH_ENABLED: Boolean = true

    /**
     * Login Google. Tambahan syarat runtime: resource `default_web_client_id`
     * harus ada di google-services.json (muncul setelah SHA-1 + download ulang).
     * [googleConfigured] dihitung di UI dari resource tersebut.
     */
    const val GOOGLE_AUTH_ENABLED: Boolean = true

    /**
     * Login Apple. NONAKTIF sampai konfigurasi berikut selesai:
     * 1. Apple Developer Program: buat Services ID + key.
     * 2. Firebase Console → Authentication → Apple → aktifkan (isi Services ID,
     *    Team ID, key ID, private key, redirect URI).
     * 3. Setelah semua siap, ubah nilai ini menjadi true.
     * Tombol Apple sengaja disembunyikan selama false — tidak ada tombol palsu.
     */
    const val APPLE_AUTH_ENABLED: Boolean = false

    /** Mode tamu (Firebase Anonymous Authentication). */
    const val ANONYMOUS_AUTH_ENABLED: Boolean = true
}

/** Status ketersediaan kelima metode untuk satu tampilan. */
data class ProviderAvailability(
    val emailPassword: Boolean,
    val phone: Boolean,
    val google: Boolean,
    val apple: Boolean,
    val anonymous: Boolean,
) {
    val anyAlternative: Boolean get() = phone || google || apple || anonymous
}

/** Resolusi ketersediaan dari flag developer + cek runtime. */
object AuthProviderRegistry {

    /**
     * Menghitung ketersediaan untuk ditampilkan.
     *
     * @param googleWebClientIdConfigured hasil cek resource default_web_client_id
     *        (true bila google-services.json memuat OAuth client web).
     */
    fun resolve(googleWebClientIdConfigured: Boolean): ProviderAvailability =
        ProviderAvailability(
            emailPassword = AuthProviders.EMAIL_PASSWORD_ENABLED,
            phone = AuthProviders.PHONE_AUTH_ENABLED,
            google = AuthProviders.GOOGLE_AUTH_ENABLED && googleWebClientIdConfigured,
            apple = AuthProviders.APPLE_AUTH_ENABLED,
            anonymous = AuthProviders.ANONYMOUS_AUTH_ENABLED,
        )

    /** Label ramah untuk ID penyedia Firebase. */
    fun labelOf(providerId: String): String = when (providerId) {
        AuthProviders.PASSWORD -> "Email & Kata Sandi"
        AuthProviders.PHONE -> "Nomor Telepon"
        AuthProviders.GOOGLE -> "Google"
        AuthProviders.APPLE -> "Apple"
        else -> providerId
    }
}
