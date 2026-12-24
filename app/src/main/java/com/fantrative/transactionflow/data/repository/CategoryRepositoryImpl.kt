package com.fantrative.transactionflow.data.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestoreFlow.observe
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toCategory
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.CategoryType
import com.fantrative.transactionflow.domain.repository.CategoryRepository
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CategoryRepositoryImpl @Inject constructor(
    private val firebase: FirebaseProvider,
) : CategoryRepository {

    private val db get() = firebase.requireDb()

    override fun observeCategories(uid: String): Flow<List<Category>> =
        db.collection(FirestorePaths.categories(uid)).observe { it.toCategory() }

    override suspend fun getCategories(uid: String): AppResult<List<Category>> = appResult(
        "Gagal memuat kategori."
    ) {
        db.collection(FirestorePaths.categories(uid)).get().await().documents.map { it.toCategory() }
    }

    override suspend fun addCategory(
        uid: String,
        name: String,
        type: CategoryType,
        iconKey: String,
        colorHex: String,
    ): AppResult<Category> = appResult("Gagal menambah kategori.") {
        val ref = db.collection(FirestorePaths.categories(uid)).document()
        val category = Category(
            id = ref.id,
            ownerId = uid,
            name = name.trim(),
            type = type,
            iconKey = iconKey,
            colorHex = colorHex,
        )
        ref.set(
            mapOf(
                "ownerId" to uid,
                "name" to category.name,
                "type" to type.name,
                "iconKey" to iconKey,
                "colorHex" to colorHex,
                "isDefault" to false,
                "isActive" to true,
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        category
    }

    override suspend fun updateCategory(uid: String, category: Category): AppResult<Unit> =
        appResult("Gagal memperbarui kategori.") {
            db.document(FirestorePaths.category(uid, category.id))
                .set(
                    mapOf(
                        "name" to category.name,
                        "iconKey" to category.iconKey,
                        "colorHex" to category.colorHex,
                        "isActive" to category.isActive,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                    SetOptions.merge(),
                )
                .await()
            Unit
        }

    override suspend fun deactivateCategory(uid: String, categoryId: String): AppResult<Unit> =
        appResult("Gagal menonaktifkan kategori.") {
            db.document(FirestorePaths.category(uid, categoryId))
                .update("isActive", false)
                .await()
            Unit
        }
}
