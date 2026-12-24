package com.fantrative.transactionflow.domain.model

import java.time.LocalDate

/**
 * Pengaturan 12 jenis notifikasi. Toggle per jenis + preferensi umum.
 * Pengingat harian 21.00 adalah fitur inti: selalu menyesuaikan tanggal lokal.
 */
data class NotificationSettings(
    // Toggle per jenis
    val dailyReminder: Boolean = true,       // #1 pukul 21.00
    val bills: Boolean = true,               // #2 tagihan
    val debts: Boolean = true,               // #3 utang & piutang
    val lowBalance: Boolean = true,          // #4 saldo rendah
    val budget: Boolean = true,              // #5 anggaran 75/90/100
    val savings: Boolean = true,             // #6 target tabungan
    val recurring: Boolean = true,           // #7 transaksi berulang (konfirmasi)
    val subscription: Boolean = true,        // #8 langganan
    val backupStatus: Boolean = true,        // #9 status backup
    val dailySummary: Boolean = true,        // #10 ringkasan harian
    val duplicateWarning: Boolean = true,    // #11 duplikat/aktivitas
    val reconciliation: Boolean = true,      // #12 rekonsiliasi

    // Jadwal khusus (menit sejak tengah malam, 20:00 default ringkasan)
    val dailySummaryMinutes: Int = 20 * 60,
    /** Hari rekonsiliasi (1=Senin..7=Minggu, 0=nonaktif). */
    val reconciliationDay: Int = 7,
    val reconciliationHour: Int = 10,

    // Preferensi umum
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    /** Sembunyikan nominal di layar kunci. */
    val hideAmountOnLockScreen: Boolean = true,
) {
    fun isTypeEnabled(id: NotificationType): Boolean = when (id) {
        NotificationType.DAILY_REMINDER -> dailyReminder
        NotificationType.BILLS -> bills
        NotificationType.DEBTS -> debts
        NotificationType.LOW_BALANCE -> lowBalance
        NotificationType.BUDGET -> budget
        NotificationType.SAVINGS -> savings
        NotificationType.RECURRING -> recurring
        NotificationType.SUBSCRIPTION -> subscription
        NotificationType.BACKUP -> backupStatus
        NotificationType.DAILY_SUMMARY -> dailySummary
        NotificationType.DUPLICATE -> duplicateWarning
        NotificationType.RECONCILIATION -> reconciliation
    }
}

/** Identitas 12 jenis notifikasi + channel + ID dasarnya. */
enum class NotificationType(val channelId: String, val baseId: Int) {
    DAILY_REMINDER("ch_daily_reminder", 1001),
    BILLS("ch_bills", 1002),
    DEBTS("ch_debts", 1003),
    LOW_BALANCE("ch_low_balance", 1004),
    BUDGET("ch_budget", 1005),
    SAVINGS("ch_savings", 1006),
    RECURRING("ch_recurring", 1007),
    SUBSCRIPTION("ch_subscription", 1008),
    BACKUP("ch_backup", 1009),
    DAILY_SUMMARY("ch_summary", 1010),
    DUPLICATE("ch_watchdog", 1011),
    RECONCILIATION("ch_reconciliation", 1012);

    /** ID notifikasi unik dan stabil per (jenis, kunci objek). */
    fun stableId(objectKey: String = ""): Int {
        return baseId + (objectKey.hashCode() % 1000).let { if (it < 0) -it else it }
    }
}
