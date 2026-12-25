package com.fantrative.transactionflow.data.local

/**
 * Konstanta status sinkronisasi tersimpan di kolom Room `syncStatus`.
 * PENDING : berubah lokal, belum dikonfirmasi Firestore.
 * SYNCING : sedang diunggah oleh sync engine.
 * SYNCED  : sudah dikonfirmasi tersimpan di Firestore.
 * FAILED  : upaya unggah gagal (antrean tetap dipertahankan).
 * CONFLICT: data lokal vs cloud berbeda dan memerlukan keputusan pengguna.
 */
object SyncStatus {
    const val PENDING = "PENDING"
    const val SYNCING = "SYNCING"
    const val SYNCED = "SYNCED"
    const val FAILED = "FAILED"
    const val CONFLICT = "CONFLICT"
}

/** Jenis entitas pada antrean outbox (nama = tabel Room / koleksi Firestore). */
object SyncEntityTypes {
    const val ACCOUNT = "accounts"
    const val CATEGORY = "categories"
    const val TRANSACTION = "transactions"
    const val TRANSFER = "transfers"
    const val BUDGET = "budgets"
    const val SAVINGS_GOAL = "savings_goals"
    const val SAVINGS_CONTRIBUTION = "savings_contributions"
    const val DEBT = "debts"
    const val DEBT_PAYMENT = "debt_payments"
    const val RECEIVABLE = "receivables"
    const val RECEIVABLE_PAYMENT = "receivable_payments"
    const val BILL = "bills"
    const val SUBSCRIPTION = "subscriptions"
    const val RECURRING = "recurring_transactions"
    const val PROFILE = "profile"
    const val AUDIT = "audit_logs"
}

/** Operasi pada outbox. */
object SyncOps {
    const val UPSERT = "UPSERT"
    const val DELETE = "DELETE"
}
