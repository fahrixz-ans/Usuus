package com.fantrative.transactionflow.domain.repository

import com.fantrative.transactionflow.domain.model.AppSettings
import com.fantrative.transactionflow.domain.model.NotificationSettings
import com.fantrative.transactionflow.domain.model.SmartRule
import kotlinx.coroutines.flow.Flow

/**
 * Pengaturan aplikasi: DataStore (perangkat) + cerminan ke Firestore
 * agar nyambung antar perangkat. PIN & biometrik hanya tersimpan lokal.
 */
interface SettingsRepository {

    val settings: Flow<AppSettings>

    val notificationSettings: Flow<NotificationSettings>

    val smartRules: Flow<List<SmartRule>>

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings)

    suspend fun updateNotificationSettings(transform: (NotificationSettings) -> NotificationSettings)

    suspend fun setOnboardingDone()

    suspend fun saveSmartRules(rules: List<SmartRule>)

    /** Ambil pengaturan dari cloud (sekali per instalasi, dipanggil sync engine). */
    suspend fun pullCloudSettings(uid: String)

    /** Kirim cerminan pengaturan ke cloud (dipanggil sync engine saat online). */
    suspend fun pushCloudSettingsNow(uid: String)
}
