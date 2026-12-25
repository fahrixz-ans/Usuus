package com.fantrative.transactionflow.data.sync

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.syncStore by preferencesDataStore(name = "tf_sync")

/** Metadata sinkronisasi (DataStore lokal, tidak pernah dikirim ke cloud). */
@Singleton
class SyncPrefs @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val LAST_SYNC_AT = longPreferencesKey("last_sync_at")
        val LAST_ERROR = stringPreferencesKey("last_error")
        val SETTINGS_DIRTY = booleanPreferencesKey("settings_dirty")
        val SETTINGS_PULLED = booleanPreferencesKey("settings_pulled")
    }

    val lastSyncAt: Flow<Long> = context.syncStore.data.map { it[Keys.LAST_SYNC_AT] ?: 0L }

    val lastError: Flow<String> = context.syncStore.data.map { it[Keys.LAST_ERROR] ?: "" }

    suspend fun setLastSyncNow() {
        context.syncStore.edit { it[Keys.LAST_SYNC_AT] = System.currentTimeMillis() }
    }

    suspend fun setLastError(message: String?) {
        context.syncStore.edit {
            if (message.isNullOrBlank()) it.remove(Keys.LAST_ERROR) else it[Keys.LAST_ERROR] = message
        }
    }

    /** Ditandai oleh SettingsRepository setiap kali pengaturan berubah. */
    suspend fun markSettingsDirty() {
        context.syncStore.edit { it[Keys.SETTINGS_DIRTY] = true }
    }

    suspend fun isSettingsDirty(): Boolean =
        context.syncStore.data.first()[Keys.SETTINGS_DIRTY] ?: false

    suspend fun clearSettingsDirty() {
        context.syncStore.edit { it[Keys.SETTINGS_DIRTY] = false }
    }

    /** Pengaturan cloud hanya ditarik sekali per instalasi (bila cloud tersedia). */
    suspend fun isSettingsPulled(): Boolean =
        context.syncStore.data.first()[Keys.SETTINGS_PULLED] ?: false

    suspend fun setSettingsPulled() {
        context.syncStore.edit { it[Keys.SETTINGS_PULLED] = true }
    }
}
