package com.fantrative.transactionflow.data.repository

import androidx.room.withTransaction
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.local.EntityMappers.toDomain
import com.fantrative.transactionflow.data.local.EntityMappers.toEntity
import com.fantrative.transactionflow.data.local.OutboxEntity
import com.fantrative.transactionflow.data.local.SyncEntityTypes
import com.fantrative.transactionflow.data.local.SyncOps
import com.fantrative.transactionflow.data.local.SyncStatus
import com.fantrative.transactionflow.data.local.TransactionFlowDatabase
import com.fantrative.transactionflow.data.sync.SyncScheduler
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.CategoryType
import com.fantrative.transactionflow.domain.repository.CategoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Repositori kategori berbasis Room (offline-first). */
@Singleton
class CategoryRepositoryImpl @Inject constructor(
    private val db: TransactionFlowDatabase,
    private val syncScheduler: SyncScheduler,
) : CategoryRepository {

    private val dao = db.categoryDao()
    private val outboxDao = db.outboxDao()

    private fun now(): Long = System.currentTimeMillis()

    private fun queue(entityId: String) = OutboxEntity(
        entityType = SyncEntityTypes.CATEGORY,
        entityId = entityId,
        op = SyncOps.UPSERT,
        enqueuedAt = now(),
    )

    override fun observeCategories(uid: String): Flow<List<Category>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getCategories(uid: String): AppResult<List<Category>> =
        appResult("Gagal memuat kategori.") { dao.getAll().map { it.toDomain() } }

    override suspend fun addCategory(
        uid: String,
        name: String,
        type: CategoryType,
        iconKey: String,
        colorHex: String,
    ): AppResult<Category> = appResult("Gagal menambah kategori.") {
        val timestamp = now()
        val category = Category(
            id = UUID.randomUUID().toString(),
            ownerId = uid,
            name = name,
            type = type,
            iconKey = iconKey,
            colorHex = colorHex,
            isDefault = false,
            isActive = true,
            createdAt = timestamp,
        )
        db.withTransaction {
            dao.upsert(category.toEntity(SyncStatus.PENDING))
            outboxDao.enqueue(queue(category.id))
        }
        syncScheduler.requestSync()
        category
    }

    override suspend fun updateCategory(uid: String, category: Category): AppResult<Unit> =
        appResult("Gagal memperbarui kategori.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(category.id)
                    ?: error("Kategori tidak ditemukan.")
                // Jenis kategori tidak dapat diubah (integritas riwayat transaksi).
                val updated = existing.copy(
                    name = category.name,
                    iconKey = category.iconKey,
                    colorHex = category.colorHex,
                    isActive = category.isActive,
                    syncStatus = SyncStatus.PENDING,
                    updatedAt = timestamp,
                )
                dao.upsert(updated)
                outboxDao.enqueue(queue(category.id))
            }
            syncScheduler.requestSync()
            Unit
        }

    override suspend fun deactivateCategory(uid: String, categoryId: String): AppResult<Unit> =
        appResult("Gagal menonaktifkan kategori.") {
            val timestamp = now()
            db.withTransaction {
                val existing = dao.getByIdRaw(categoryId)
                    ?: error("Kategori tidak ditemukan.")
                dao.upsert(existing.copy(isActive = false, syncStatus = SyncStatus.PENDING, updatedAt = timestamp))
                outboxDao.enqueue(queue(categoryId))
            }
            syncScheduler.requestSync()
            Unit
        }
}
