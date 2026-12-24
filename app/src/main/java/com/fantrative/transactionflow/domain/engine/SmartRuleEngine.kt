package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.SmartRule

/**
 * Smart Transaction Rules: menyarankan kategori berdasarkan kata kunci
 * pada nama/note transaksi. Selalu berupa saran, keputusan tetap di pengguna.
 */
object SmartRuleEngine {

    fun suggestCategory(
        text: String,
        rules: List<SmartRule>,
    ): SmartRule? {
        val lower = text.lowercase()
        return rules
            .filter { it.isActive && it.keyword.isNotBlank() }
            .firstOrNull { lower.contains(it.keyword.lowercase()) }
    }

    fun suggestCategoryId(
        text: String,
        rules: List<SmartRule>,
    ): String? = suggestCategory(text, rules)?.categoryId

    /** Kandidat aturan default saat pertama kali pengguna membuka fitur. */
    fun defaultRules(categories: List<Category>): List<SmartRule> {
        fun catId(name: String): String =
            categories.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id ?: ""
        return listOf(
            SmartRule(keyword = "kopi", categoryId = catId("Makanan & Minuman"), categoryName = "Makanan & Minuman"),
            SmartRule(keyword = "makan", categoryId = catId("Makanan & Minuman"), categoryName = "Makanan & Minuman"),
            SmartRule(keyword = "gojek", categoryId = catId("Transportasi"), categoryName = "Transportasi"),
            SmartRule(keyword = "grab", categoryId = catId("Transportasi"), categoryName = "Transportasi"),
            SmartRule(keyword = "bensin", categoryId = catId("Transportasi"), categoryName = "Transportasi"),
            SmartRule(keyword = "listrik", categoryId = catId("Tagihan"), categoryName = "Tagihan"),
            SmartRule(keyword = "pulsa", categoryId = catId("Tagihan"), categoryName = "Tagihan"),
            SmartRule(keyword = "wifi", categoryId = catId("Tagihan"), categoryName = "Tagihan"),
            SmartRule(keyword = "netflix", categoryId = catId("Hiburan"), categoryName = "Hiburan"),
            SmartRule(keyword = "spotify", categoryId = catId("Hiburan"), categoryName = "Hiburan"),
            SmartRule(keyword = "obat", categoryId = catId("Kesehatan"), categoryName = "Kesehatan"),
            SmartRule(keyword = "dokter", categoryId = catId("Kesehatan"), categoryName = "Kesehatan"),
            SmartRule(keyword = "gaji", categoryId = catId("Gaji"), categoryName = "Gaji"),
        ).filter { it.categoryId.isNotEmpty() }
    }
}
