package com.fantrative.transactionflow.domain.model

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Pengaturan aplikasi (perangkat lokal, tersimpan di DataStore dan
 * dicerminkan ke Firestore agar nyambung antar perangkat).
 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val hideBalance: Boolean = false,
    /** Menit sebelum kunci otomatis; 0 = nonaktif. */
    val autoLockMinutes: Int = 0,
    val pinEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    /** PIN tambahan untuk tindakan sensitif (hapus, restore, backup). */
    val pinForSensitiveActions: Boolean = false,
    /** Jendela deteksi duplikat dalam jam. */
    val duplicateWindowHours: Int = 48,
    val onboardingDone: Boolean = false,
    /** Ekspor laporan terakhir memakai koma desimal Indonesia. */
    val useThousandSeparatorExport: Boolean = true,
)
