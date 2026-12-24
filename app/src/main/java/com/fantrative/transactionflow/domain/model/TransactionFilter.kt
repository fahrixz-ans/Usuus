package com.fantrative.transactionflow.domain.model

import java.time.LocalDate

/**
 * Filter riwayat transaksi. Diterapkan di dua tempat:
 * 1. Query Firestore (indeks) untuk filter utama;
 * 2. Fungsi murni [applyTo] untuk pencarian teks dan nominal secara lokal.
 */
data class TransactionFilter(
    val query: String = "",
    val accountId: String? = null,
    val categoryId: String? = null,
    val type: TransactionType? = null,
    val dateFrom: LocalDate? = null,
    val dateTo: LocalDate? = null,
    val minAmount: Long? = null,
    val maxAmount: Long? = null,
    val sortNewestFirst: Boolean = true,
) {
    val isEmpty: Boolean
        get() = query.isBlank() && accountId == null && categoryId == null &&
            type == null && dateFrom == null && dateTo == null &&
            minAmount == null && maxAmount == null

    /** Pencarian lokal: cocokkan nama/nominal/catatan/kategori/tag. */
    fun matches(tx: Transaction): Boolean {
        if (accountId != null && tx.accountId != accountId) return false
        if (categoryId != null && tx.categoryId != categoryId) return false
        if (type != null && tx.type != type) return false
        if (dateFrom != null && tx.date.isBefore(dateFrom)) return false
        if (dateTo != null && tx.date.isAfter(dateTo)) return false
        if (minAmount != null && tx.amount < minAmount) return false
        if (maxAmount != null && tx.amount > maxAmount) return false
        if (query.isNotBlank()) {
            val q = query.trim().lowercase()
            val haystack = listOf(
                tx.name, tx.note, tx.categoryName, tx.accountName, tx.amount.toString()
            ).joinToString(" ").lowercase()
            val tagMatch = tx.tags.any { it.lowercase().contains(q) }
            if (!haystack.contains(q) && !tagMatch) return false
        }
        return true
    }
}
