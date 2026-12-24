package com.fantrative.transactionflow.domain.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.CategoryType
import kotlinx.coroutines.flow.Flow

interface CategoryRepository {

    fun observeCategories(uid: String): Flow<List<Category>>

    suspend fun getCategories(uid: String): AppResult<List<Category>>

    suspend fun addCategory(
        uid: String,
        name: String,
        type: CategoryType,
        iconKey: String,
        colorHex: String,
    ): AppResult<Category>

    suspend fun updateCategory(uid: String, category: Category): AppResult<Unit>

    /** Nonaktifkan kategori (transaksi lama tetap utuh). */
    suspend fun deactivateCategory(uid: String, categoryId: String): AppResult<Unit>
}
