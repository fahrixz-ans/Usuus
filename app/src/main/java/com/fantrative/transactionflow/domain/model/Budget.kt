package com.fantrative.transactionflow.domain.model

enum class BudgetPeriod { DAILY, WEEKLY, MONTHLY }

/** Level peringatan anggaran. Pemberitahuan hanya terjadi saat level naik (bukan berulang). */
enum class BudgetAlertLevel { NONE, P75, P90, P100 }

data class Budget(
    val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val period: BudgetPeriod = BudgetPeriod.MONTHLY,
    val amountLimit: Long = 0L,
    /** null = anggaran keseluruhan; selain itu anggaran per kategori. */
    val categoryId: String? = null,
    val categoryName: String = "",
    val isActive: Boolean = true,
    /** Kunci periode terakhir yang sudah mengirim peringatan (untuk anti-notifikasi ganda). */
    val lastAlertPeriodKey: String = "",
    val lastAlertLevel: BudgetAlertLevel = BudgetAlertLevel.NONE,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)
