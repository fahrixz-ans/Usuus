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
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.AccountType
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.UserProfile
import com.fantrative.transactionflow.domain.repository.UserRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repositori profil pengguna berbasis Room. Tanpa login interaktif: profil
 * lokal dibuat otomatis saat aplikasi pertama dijalankan (profil + 2 akun
 * default + kategori bawaan) — semuanya tersinkron ke cloud saat online.
 */
@Singleton
class UserRepositoryImpl @Inject constructor(
    private val db: TransactionFlowDatabase,
    private val syncScheduler: SyncScheduler,
) : UserRepository {

    private val profileDao = db.profileDao()
    private val accountDao = db.accountDao()
    private val categoryDao = db.categoryDao()
    private val outboxDao = db.outboxDao()

    private fun now(): Long = System.currentTimeMillis()

    private val categoryColors = listOf(
        "#F97316", "#0EA5E9", "#8B5CF6", "#EC4899", "#10B981",
        "#EF4444", "#14B8A6", "#6366F1", "#84CC16", "#64748B",
    )

    override fun observeProfile(uid: String): Flow<UserProfile?> =
        profileDao.observeFirst().map { it?.toDomain() }

    override suspend fun getProfile(uid: String): AppResult<UserProfile?> =
        appResult("Gagal memuat profil.") { profileDao.getFirst()?.toDomain() }

    override suspend fun ensureUserInitialized(profile: UserProfile): AppResult<Unit> =
        appResult("Gagal menyiapkan data awal.") {
            val timestamp = now()
            db.withTransaction {
                val existing = profileDao.getFirst()
                if (existing == null) {
                    // Data awal: profil + 2 akun default (Saldo & Cash) + kategori bawaan.
                    profileDao.upsert(
                        profile.copy(
                            createdAt = if (profile.createdAt == 0L) timestamp else profile.createdAt,
                        ).toEntity(SyncStatus.PENDING),
                    )
                    outboxDao.enqueue(
                        OutboxEntity(entityType = SyncEntityTypes.PROFILE, entityId = profile.uid, op = SyncOps.UPSERT, enqueuedAt = now()),
                    )
                    if (accountDao.count() == 0) {
                        for (name in listOf(Account.DEFAULT_BALANCE_NAME to AccountType.BALANCE, Account.DEFAULT_CASH_NAME to AccountType.CASH)) {
                            val id = UUID.randomUUID().toString()
                            accountDao.upsert(
                                Account(
                                    id = id,
                                    ownerId = profile.uid,
                                    name = name.first,
                                    type = name.second,
                                    createdAt = timestamp,
                                    updatedAt = timestamp,
                                ).toEntity(SyncStatus.PENDING),
                            )
                            outboxDao.enqueue(
                                OutboxEntity(entityType = SyncEntityTypes.ACCOUNT, entityId = id, op = SyncOps.UPSERT, enqueuedAt = now()),
                            )
                        }
                    }
                    if (categoryDao.count() == 0) {
                        Category.defaults().forEachIndexed { index, (name, type, icon) ->
                            val id = UUID.randomUUID().toString()
                            categoryDao.upsert(
                                Category(
                                    id = id,
                                    ownerId = profile.uid,
                                    name = name,
                                    type = type,
                                    iconKey = icon,
                                    colorHex = categoryColors[index % categoryColors.size],
                                    isDefault = true,
                                    isActive = true,
                                    createdAt = timestamp,
                                ).toEntity(SyncStatus.PENDING),
                            )
                            outboxDao.enqueue(
                                OutboxEntity(entityType = SyncEntityTypes.CATEGORY, entityId = id, op = SyncOps.UPSERT, enqueuedAt = now()),
                            )
                        }
                    }
                } else {
                    // Sudah ada: perbarui waktu aktivitas terakhir saja.
                    profileDao.upsert(
                        existing.copy(
                            displayName = profile.displayName.takeIf { it.isNotBlank() } ?: existing.displayName,
                            lastLoginAt = timestamp,
                            updatedAt = timestamp,
                            syncStatus = SyncStatus.PENDING,
                        ),
                    )
                    outboxDao.enqueue(
                        OutboxEntity(entityType = SyncEntityTypes.PROFILE, entityId = existing.uid, op = SyncOps.UPSERT, enqueuedAt = now()),
                    )
                }
            }
            syncScheduler.requestSync()
            Unit
        }

    override suspend fun updateProfile(
        uid: String,
        displayName: String?,
        photoUrl: String?,
    ): AppResult<Unit> = appResult("Gagal memperbarui profil.") {
        val timestamp = now()
        db.withTransaction {
            val existing = profileDao.getFirst()
                ?: error("Profil belum tersedia.")
            profileDao.upsert(
                existing.copy(
                    displayName = displayName?.takeIf { it.isNotBlank() } ?: existing.displayName,
                    photoUrl = photoUrl ?: existing.photoUrl,
                    updatedAt = timestamp,
                    syncStatus = SyncStatus.PENDING,
                ),
            )
            outboxDao.enqueue(
                OutboxEntity(entityType = SyncEntityTypes.PROFILE, entityId = existing.uid, op = SyncOps.UPSERT, enqueuedAt = now()),
            )
        }
        syncScheduler.requestSync()
        Unit
    }

    override suspend fun updateLastLogin(uid: String): AppResult<Unit> =
        appResult("Gagal memperbarui waktu aktivitas.") {
            val timestamp = now()
            db.withTransaction {
                val existing = profileDao.getFirst() ?: return@withTransaction
                profileDao.upsert(
                    existing.copy(
                        lastLoginAt = timestamp,
                        updatedAt = timestamp,
                        syncStatus = SyncStatus.PENDING,
                    ),
                )
                outboxDao.enqueue(
                    OutboxEntity(entityType = SyncEntityTypes.PROFILE, entityId = existing.uid, op = SyncOps.UPSERT, enqueuedAt = now()),
                )
            }
            syncScheduler.requestSync()
            Unit
        }
}
