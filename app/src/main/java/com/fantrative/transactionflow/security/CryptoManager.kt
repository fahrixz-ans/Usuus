package com.fantrative.transactionflow.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Kriptografi aplikasi (AES-256-GCM):
 * - PIN di-hash dengan PBKDF2 (salt acak) — tidak pernah disimpan plaintext;
 * - Enkripsi backup memakai kunci turunan passphrase PBKDF2;
 * - Konstanta waktu aman untuk membandingkan hash.
 */
@Singleton
class CryptoManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    companion object {
        private const val PBKDF2_ITERATIONS = 120_000
        private const val KEY_BITS = 256
        private const val GCM_TAG_BITS = 128
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FORMAT_V1: Byte = 0x01
    }

    fun randomSalt(bytes: Int = 16): ByteArray =
        ByteArray(bytes).also { SecureRandom().nextBytes(it) }

    // -------------------------------------------------------------- PIN

    fun hashPin(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var result = 0
        for (i in a.indices) result = result or (a[i].toInt() xor b[i].toInt())
        return result == 0
    }

    // -------------------------------------------------------------- AES-GCM

    /** Enkripsi data dengan passphrase (untuk backup file). */
    fun encryptWithPassword(plain: ByteArray, password: CharArray): ByteArray {
        val salt = randomSalt()
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(plain)
        // format: [magic(1)][salt(16)][iv(12)][ciphertext]
        return byteArrayOf(FORMAT_V1) + salt + iv + encrypted
    }

    fun decryptWithPassword(payload: ByteArray, password: CharArray): ByteArray {
        require(payload.size > 1 + 16 + 12 && payload[0] == FORMAT_V1) {
            "Format berkas backup tidak dikenali."
        }
        val salt = payload.copyOfRange(1, 17)
        val iv = payload.copyOfRange(17, 29)
        val encrypted = payload.copyOfRange(29, payload.size)
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(encrypted)
    }

    private fun deriveKey(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, PBKDF2_ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    /** Integritas berkas backup: SHA-256 sederhana. */
    fun sha256(data: ByteArray): ByteArray =
        java.security.MessageDigest.getInstance("SHA-256").digest(data)

    fun sha256Hex(data: ByteArray): String =
        sha256(data).joinToString("") { "%02x".format(it) }

    // --------------------------------------------------------- keystore (cadangan penggunaan masa depan)

    /**
     * Kunci simetris di Android Keystore (perangkat ini). Dipakai untuk
     * fitur yang memerlukan kunci perangkat, bukan backup portabel.
     */
    @Suppress("unused")
    fun getOrCreateKeystoreKey(alias: String = "tf_master"): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let {
            return it.secretKey
        }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
        )
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_BITS)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    setUnlockedDeviceRequired(false)
                }
            }
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    @Suppress("unused")
    fun isDeviceSupportsKeystore(): Boolean = true
}
