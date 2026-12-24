package com.fantrative.transactionflow.security

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.pinDataStore by preferencesDataStore(name = "tf_pin")

/**
 * Manajer PIN aplikasi: hash PBKDF2 + salt acak tersimpan di DataStore lokal
 * (dikecualikan dari backup otomatis Android). Tidak pernah plaintext.
 */
@Singleton
class PinManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val crypto: CryptoManager,
) {

    private object Keys {
        val SALT = byteArrayPreferencesKey("pin_salt")
        val HASH = byteArrayPreferencesKey("pin_hash")
        val FAIL_COUNT = intPreferencesKey("pin_fail_count")
        val LOCKED_UNTIL = intPreferencesKey("pin_locked_until")
        val SENSITIVE_ENABLED = booleanPreferencesKey("pin_sensitive_enabled")
    }

    val isPinSet: Flow<Boolean> = context.pinDataStore.data.map { it[Keys.HASH] != null }

    val sensitivePinEnabled: Flow<Boolean> =
        context.pinDataStore.data.map { it[Keys.SENSITIVE_ENABLED] ?: false }

    val failedAttempts: Flow<Int> =
        context.pinDataStore.data.map { it[Keys.FAIL_COUNT] ?: 0 }

    /** 5 percobaan gagal -> terkunci 60 detik. */
    val isLocked: Flow<Boolean> = context.pinDataStore.data.map { p ->
        val until = p[Keys.LOCKED_UNTIL] ?: 0
        until > System.currentTimeMillis() / 1000
    }

    suspend fun setPin(pin: String) {
        require(pin.length in 4..6 && pin.all { it.isDigit() }) {
            "PIN harus 4-6 angka."
        }
        val salt = crypto.randomSalt()
        val hash = crypto.hashPin(pin, salt)
        context.pinDataStore.edit { p ->
            p[Keys.SALT] = salt
            p[Keys.HASH] = hash
            p[Keys.FAIL_COUNT] = 0
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val p = context.pinDataStore.data.first()
        val salt = p[Keys.SALT] ?: return false
        val hash = p[Keys.HASH] ?: return false
        val ok = crypto.constantTimeEquals(crypto.hashPin(pin, salt), hash)
        context.pinDataStore.edit { prefs ->
            if (ok) {
                prefs[Keys.FAIL_COUNT] = 0
                prefs.remove(Keys.LOCKED_UNTIL)
            } else {
                val fails = (prefs[Keys.FAIL_COUNT] ?: 0) + 1
                prefs[Keys.FAIL_COUNT] = fails
                if (fails >= 5) {
                    prefs[Keys.LOCKED_UNTIL] = (System.currentTimeMillis() / 1000 + 60).toInt()
                }
            }
        }
        return ok
    }

    suspend fun setSensitivePinEnabled(enabled: Boolean) {
        context.pinDataStore.edit { it[Keys.SENSITIVE_ENABLED] = enabled }
    }

    suspend fun clearPin() {
        context.pinDataStore.edit { prefs ->
            prefs.remove(Keys.SALT)
            prefs.remove(Keys.HASH)
            prefs.remove(Keys.FAIL_COUNT)
            prefs.remove(Keys.LOCKED_UNTIL)
            prefs.remove(Keys.SENSITIVE_ENABLED)
        }
    }
}
