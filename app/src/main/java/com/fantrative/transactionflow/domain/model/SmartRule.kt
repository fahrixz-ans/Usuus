package com.fantrative.transactionflow.domain.model

import kotlinx.serialization.Serializable

/**
 * Aturan pintar: kata kunci pada nama/catatan transaksi otomatis menyarankan
 * kategori. Selalu berupa SARAN — pengguna tetap mengonfirmasi.
 */
@Serializable
data class SmartRule(
    val id: String = "",
    val ownerId: String = "",
    val keyword: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val isActive: Boolean = true,
)
