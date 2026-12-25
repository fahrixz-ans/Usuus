package com.fantrative.transactionflow.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.data.sync.SyncPrefs
import com.fantrative.transactionflow.domain.model.AppSettings
import com.fantrative.transactionflow.domain.model.NotificationSettings
import com.fantrative.transactionflow.domain.model.SmartRule
import com.fantrative.transactionflow.domain.model.ThemeMode
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.tfDataStore by preferencesDataStore(name = "tf_settings")

/**
 * Pengaturan aplikasi perangkat (DataStore) + cerminan ke Firestore
 * (kecuali keamanan perangkat: PIN & biometrik TIDAK pernah disinkronkan).
 */
@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firebase: FirebaseProvider,
    private val syncPrefs: SyncPrefs,
) : SettingsRepository {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val HIDE_BALANCE = booleanPreferencesKey("hide_balance")
        val AUTO_LOCK_MINUTES = intPreferencesKey("auto_lock_minutes")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val PIN_SENSITIVE = booleanPreferencesKey("pin_sensitive")
        val DUP_HOURS = intPreferencesKey("duplicate_window_hours")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val EXPORT_SEPARATOR = booleanPreferencesKey("export_thousand_separator")
        val SMART_RULES_JSON = stringPreferencesKey("smart_rules_json")

        // Notifikasi (12 jenis + preferensi umum)
        val N_DAILY = booleanPreferencesKey("n_daily_reminder")
        val N_BILLS = booleanPreferencesKey("n_bills")
        val N_DEBTS = booleanPreferencesKey("n_debts")
        val N_LOW_BALANCE = booleanPreferencesKey("n_low_balance")
        val N_BUDGET = booleanPreferencesKey("n_budget")
        val N_SAVINGS = booleanPreferencesKey("n_savings")
        val N_RECURRING = booleanPreferencesKey("n_recurring")
        val N_SUBSCRIPTION = booleanPreferencesKey("n_subscription")
        val N_BACKUP = booleanPreferencesKey("n_backup")
        val N_SUMMARY = booleanPreferencesKey("n_summary")
        val N_DUPLICATE = booleanPreferencesKey("n_duplicate")
        val N_RECONCILIATION = booleanPreferencesKey("n_reconciliation")
        val N_SUMMARY_MINUTES = intPreferencesKey("n_summary_minutes")
        val N_RECON_DAY = intPreferencesKey("n_recon_day")
        val N_RECON_HOUR = intPreferencesKey("n_recon_hour")
        val N_SOUND = booleanPreferencesKey("n_sound")
        val N_VIBRATION = booleanPreferencesKey("n_vibration")
        val N_LOCK_PRIVACY = booleanPreferencesKey("n_lock_privacy")
    }

    // ------------------------------------------------------------- flows

    override val settings: Flow<AppSettings> = context.tfDataStore.data.map { p ->
        AppSettings(
            themeMode = p[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            hideBalance = p[Keys.HIDE_BALANCE] ?: false,
            autoLockMinutes = p[Keys.AUTO_LOCK_MINUTES] ?: 0,
            pinEnabled = p[Keys.PIN_ENABLED] ?: false,
            biometricEnabled = p[Keys.BIOMETRIC_ENABLED] ?: false,
            pinForSensitiveActions = p[Keys.PIN_SENSITIVE] ?: false,
            duplicateWindowHours = p[Keys.DUP_HOURS] ?: 48,
            onboardingDone = p[Keys.ONBOARDING_DONE] ?: false,
            useThousandSeparatorExport = p[Keys.EXPORT_SEPARATOR] ?: true,
        )
    }

    override val notificationSettings: Flow<NotificationSettings> =
        context.tfDataStore.data.map { p ->
            NotificationSettings(
                dailyReminder = p[Keys.N_DAILY] ?: true,
                bills = p[Keys.N_BILLS] ?: true,
                debts = p[Keys.N_DEBTS] ?: true,
                lowBalance = p[Keys.N_LOW_BALANCE] ?: true,
                budget = p[Keys.N_BUDGET] ?: true,
                savings = p[Keys.N_SAVINGS] ?: true,
                recurring = p[Keys.N_RECURRING] ?: true,
                subscription = p[Keys.N_SUBSCRIPTION] ?: true,
                backupStatus = p[Keys.N_BACKUP] ?: true,
                dailySummary = p[Keys.N_SUMMARY] ?: true,
                duplicateWarning = p[Keys.N_DUPLICATE] ?: true,
                reconciliation = p[Keys.N_RECONCILIATION] ?: true,
                dailySummaryMinutes = p[Keys.N_SUMMARY_MINUTES] ?: (20 * 60),
                reconciliationDay = p[Keys.N_RECON_DAY] ?: 7,
                reconciliationHour = p[Keys.N_RECON_HOUR] ?: 10,
                soundEnabled = p[Keys.N_SOUND] ?: true,
                vibrationEnabled = p[Keys.N_VIBRATION] ?: true,
                hideAmountOnLockScreen = p[Keys.N_LOCK_PRIVACY] ?: true,
            )
        }

    override val smartRules: Flow<List<SmartRule>> = context.tfDataStore.data.map { p ->
        p[Keys.SMART_RULES_JSON]?.let { raw ->
            runCatching {
                json.decodeFromString(ListSerializer(SmartRule.serializer()), raw)
            }.getOrNull()
        } ?: emptyList()
    }

    // ------------------------------------------------------------- update

    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.tfDataStore.edit { p ->
            val current = AppSettings(
                themeMode = p[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.SYSTEM,
                hideBalance = p[Keys.HIDE_BALANCE] ?: false,
                autoLockMinutes = p[Keys.AUTO_LOCK_MINUTES] ?: 0,
                pinEnabled = p[Keys.PIN_ENABLED] ?: false,
                biometricEnabled = p[Keys.BIOMETRIC_ENABLED] ?: false,
                pinForSensitiveActions = p[Keys.PIN_SENSITIVE] ?: false,
                duplicateWindowHours = p[Keys.DUP_HOURS] ?: 48,
                onboardingDone = p[Keys.ONBOARDING_DONE] ?: false,
                useThousandSeparatorExport = p[Keys.EXPORT_SEPARATOR] ?: true,
            )
            val next = transform(current)
            p[Keys.THEME] = next.themeMode.name
            p[Keys.HIDE_BALANCE] = next.hideBalance
            p[Keys.AUTO_LOCK_MINUTES] = next.autoLockMinutes
            p[Keys.PIN_ENABLED] = next.pinEnabled
            p[Keys.BIOMETRIC_ENABLED] = next.biometricEnabled
            p[Keys.PIN_SENSITIVE] = next.pinForSensitiveActions
            p[Keys.DUP_HOURS] = next.duplicateWindowHours
            p[Keys.ONBOARDING_DONE] = next.onboardingDone
            p[Keys.EXPORT_SEPARATOR] = next.useThousandSeparatorExport
        }
        syncPrefs.markSettingsDirty()
    }

    override suspend fun updateNotificationSettings(
        transform: (NotificationSettings) -> NotificationSettings,
    ) {
        context.tfDataStore.edit { p ->
            val current = NotificationSettings(
                dailyReminder = p[Keys.N_DAILY] ?: true,
                bills = p[Keys.N_BILLS] ?: true,
                debts = p[Keys.N_DEBTS] ?: true,
                lowBalance = p[Keys.N_LOW_BALANCE] ?: true,
                budget = p[Keys.N_BUDGET] ?: true,
                savings = p[Keys.N_SAVINGS] ?: true,
                recurring = p[Keys.N_RECURRING] ?: true,
                subscription = p[Keys.N_SUBSCRIPTION] ?: true,
                backupStatus = p[Keys.N_BACKUP] ?: true,
                dailySummary = p[Keys.N_SUMMARY] ?: true,
                duplicateWarning = p[Keys.N_DUPLICATE] ?: true,
                reconciliation = p[Keys.N_RECONCILIATION] ?: true,
                dailySummaryMinutes = p[Keys.N_SUMMARY_MINUTES] ?: (20 * 60),
                reconciliationDay = p[Keys.N_RECON_DAY] ?: 7,
                reconciliationHour = p[Keys.N_RECON_HOUR] ?: 10,
                soundEnabled = p[Keys.N_SOUND] ?: true,
                vibrationEnabled = p[Keys.N_VIBRATION] ?: true,
                hideAmountOnLockScreen = p[Keys.N_LOCK_PRIVACY] ?: true,
            )
            val next = transform(current)
            p[Keys.N_DAILY] = next.dailyReminder
            p[Keys.N_BILLS] = next.bills
            p[Keys.N_DEBTS] = next.debts
            p[Keys.N_LOW_BALANCE] = next.lowBalance
            p[Keys.N_BUDGET] = next.budget
            p[Keys.N_SAVINGS] = next.savings
            p[Keys.N_RECURRING] = next.recurring
            p[Keys.N_SUBSCRIPTION] = next.subscription
            p[Keys.N_BACKUP] = next.backupStatus
            p[Keys.N_SUMMARY] = next.dailySummary
            p[Keys.N_DUPLICATE] = next.duplicateWarning
            p[Keys.N_RECONCILIATION] = next.reconciliation
            p[Keys.N_SUMMARY_MINUTES] = next.dailySummaryMinutes
            p[Keys.N_RECON_DAY] = next.reconciliationDay
            p[Keys.N_RECON_HOUR] = next.reconciliationHour
            p[Keys.N_SOUND] = next.soundEnabled
            p[Keys.N_VIBRATION] = next.vibrationEnabled
            p[Keys.N_LOCK_PRIVACY] = next.hideAmountOnLockScreen
        }
        syncPrefs.markSettingsDirty()
    }

    override suspend fun setOnboardingDone() {
        updateSettings { it.copy(onboardingDone = true) }
    }

    override suspend fun saveSmartRules(rules: List<SmartRule>) {
        context.tfDataStore.edit { p ->
            p[Keys.SMART_RULES_JSON] = json.encodeToString(
                ListSerializer(SmartRule.serializer()), rules
            )
        }
        syncPrefs.markSettingsDirty()
    }

    // ------------------------------------------------------------- cloud

    /**
     * Pengaturan kini offline-first: perubahan hanya ditandai "dirty" di
     * DataStore; unggah cerminan dilakukan sync engine saat online.
     */
    override suspend fun pushCloudSettingsNow(uid: String) {
        val db = firebase.db ?: return
        runCatching {
            val app = settings.first()
            val notif = notificationSettings.first()
            val rules = smartRules.first()
            val batch = db.batch()
            batch.set(
                db.document(FirestorePaths.settingsDoc(uid)),
                mapOf(
                    "themeMode" to app.themeMode.name,
                    "hideBalance" to app.hideBalance,
                    "autoLockMinutes" to app.autoLockMinutes,
                    "duplicateWindowHours" to app.duplicateWindowHours,
                    "onboardingDone" to app.onboardingDone,
                    "smartRules" to rules.map {
                        mapOf(
                            "id" to it.id,
                            "keyword" to it.keyword,
                            "categoryId" to it.categoryId,
                            "categoryName" to it.categoryName,
                            "isActive" to it.isActive,
                        )
                    },
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                ),
                com.google.firebase.firestore.SetOptions.merge(),
            )
            batch.set(
                db.document(FirestorePaths.notificationSettingsDoc(uid)),
                mapOf(
                    "dailyReminder" to notif.dailyReminder,
                    "bills" to notif.bills,
                    "debts" to notif.debts,
                    "lowBalance" to notif.lowBalance,
                    "budget" to notif.budget,
                    "savings" to notif.savings,
                    "recurring" to notif.recurring,
                    "subscription" to notif.subscription,
                    "backupStatus" to notif.backupStatus,
                    "dailySummary" to notif.dailySummary,
                    "duplicateWarning" to notif.duplicateWarning,
                    "reconciliation" to notif.reconciliation,
                    "dailySummaryMinutes" to notif.dailySummaryMinutes,
                    "reconciliationDay" to notif.reconciliationDay,
                    "reconciliationHour" to notif.reconciliationHour,
                    "soundEnabled" to notif.soundEnabled,
                    "vibrationEnabled" to notif.vibrationEnabled,
                    "hideAmountOnLockScreen" to notif.hideAmountOnLockScreen,
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                ),
                com.google.firebase.firestore.SetOptions.merge(),
            )
            batch.commit().await()
        }
    }

    /** Ambil pengaturan dari cloud (dipakai saat login di perangkat baru). */
    override suspend fun pullCloudSettings(uid: String) {
        val db = firebase.db ?: return
        runCatching {
            val snap = db.document(FirestorePaths.settingsDoc(uid)).get().await()
            if (snap.exists()) {
                val rulesJson = (snap.get("smartRules") as? List<*>)?.mapNotNull { raw ->
                    (raw as? Map<*, *>)?.let { m ->
                        SmartRule(
                            id = (m["id"] as? String).orEmpty(),
                            keyword = (m["keyword"] as? String).orEmpty(),
                            categoryId = (m["categoryId"] as? String).orEmpty(),
                            categoryName = (m["categoryName"] as? String).orEmpty(),
                            isActive = (m["isActive"] as? Boolean) ?: true,
                        )
                    }
                }
                context.tfDataStore.edit { p ->
                    (snap.getString("themeMode"))?.let { p[Keys.THEME] = it }
                    (snap.getBoolean("hideBalance"))?.let { p[Keys.HIDE_BALANCE] = it }
                    (snap.getLong("autoLockMinutes")?.toInt())?.let {
                        p[Keys.AUTO_LOCK_MINUTES] = it
                    }
                    (snap.getLong("duplicateWindowHours")?.toInt())?.let {
                        p[Keys.DUP_HOURS] = it
                    }
                    (snap.getBoolean("onboardingDone"))?.let { p[Keys.ONBOARDING_DONE] = it }
                    rulesJson?.let {
                        p[Keys.SMART_RULES_JSON] = json.encodeToString(
                            ListSerializer(SmartRule.serializer()), it
                        )
                    }
                }
            }
            val notifSnap = db.document(FirestorePaths.notificationSettingsDoc(uid)).get().await()
            if (notifSnap.exists()) {
                context.tfDataStore.edit { p ->
                    (notifSnap.getBoolean("dailyReminder"))?.let { p[Keys.N_DAILY] = it }
                    (notifSnap.getBoolean("bills"))?.let { p[Keys.N_BILLS] = it }
                    (notifSnap.getBoolean("debts"))?.let { p[Keys.N_DEBTS] = it }
                    (notifSnap.getBoolean("lowBalance"))?.let { p[Keys.N_LOW_BALANCE] = it }
                    (notifSnap.getBoolean("budget"))?.let { p[Keys.N_BUDGET] = it }
                    (notifSnap.getBoolean("savings"))?.let { p[Keys.N_SAVINGS] = it }
                    (notifSnap.getBoolean("recurring"))?.let { p[Keys.N_RECURRING] = it }
                    (notifSnap.getBoolean("subscription"))?.let { p[Keys.N_SUBSCRIPTION] = it }
                    (notifSnap.getBoolean("backupStatus"))?.let { p[Keys.N_BACKUP] = it }
                    (notifSnap.getBoolean("dailySummary"))?.let { p[Keys.N_SUMMARY] = it }
                    (notifSnap.getBoolean("duplicateWarning"))?.let { p[Keys.N_DUPLICATE] = it }
                    (notifSnap.getBoolean("reconciliation"))?.let { p[Keys.N_RECONCILIATION] = it }
                    (notifSnap.getLong("dailySummaryMinutes")?.toInt())?.let {
                        p[Keys.N_SUMMARY_MINUTES] = it
                    }
                    (notifSnap.getLong("reconciliationDay")?.toInt())?.let {
                        p[Keys.N_RECON_DAY] = it
                    }
                    (notifSnap.getLong("reconciliationHour")?.toInt())?.let {
                        p[Keys.N_RECON_HOUR] = it
                    }
                    (notifSnap.getBoolean("soundEnabled"))?.let { p[Keys.N_SOUND] = it }
                    (notifSnap.getBoolean("vibrationEnabled"))?.let { p[Keys.N_VIBRATION] = it }
                    (notifSnap.getBoolean("hideAmountOnLockScreen"))?.let {
                        p[Keys.N_LOCK_PRIVACY] = it
                    }
                }
            }
        }
    }
}
