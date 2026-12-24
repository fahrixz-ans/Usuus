package com.fantrative.transactionflow.domain.model

enum class CategoryType { INCOME, EXPENSE }

data class Category(
    val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val type: CategoryType = CategoryType.EXPENSE,
    /** Kunci ikon material, mis. "restaurant", "directions_car". */
    val iconKey: String = "category",
    val colorHex: String = "#4F46E5",
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: Long = 0L,
) {
    companion object {
        /** Kategori bawaan (bisa diedit & ditambah pengguna). */
        fun defaults(): List<Triple<String, CategoryType, String>> = listOf(
            Triple("Makanan & Minuman", CategoryType.EXPENSE, "restaurant"),
            Triple("Transportasi", CategoryType.EXPENSE, "directions_car"),
            Triple("Tagihan", CategoryType.EXPENSE, "receipt_long"),
            Triple("Belanja", CategoryType.EXPENSE, "shopping_bag"),
            Triple("Hiburan", CategoryType.EXPENSE, "movie"),
            Triple("Kesehatan", CategoryType.EXPENSE, "favorite"),
            Triple("Pendidikan", CategoryType.EXPENSE, "school"),
            Triple("Keluarga", CategoryType.EXPENSE, "family_restroom"),
            Triple("Rumah Tangga", CategoryType.EXPENSE, "home"),
            Triple("Donasi", CategoryType.EXPENSE, "volunteer_activism"),
            Triple("Gaji", CategoryType.INCOME, "payments"),
            Triple("Bonus", CategoryType.INCOME, "card_giftcard"),
            Triple("Usaha", CategoryType.INCOME, "store"),
            Triple("Investasi", CategoryType.INCOME, "trending_up"),
            Triple("Lainnya", CategoryType.EXPENSE, "category"),
            Triple("Pemasukan Lain", CategoryType.INCOME, "category"),
        )
    }
}
