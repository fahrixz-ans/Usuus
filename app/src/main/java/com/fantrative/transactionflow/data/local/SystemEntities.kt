package com.fantrative.transactionflow.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Profil pengguna lokal — selalu tepat satu baris per instalasi. */
@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val uid: String,
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val emailVerified: Boolean = false,
    val phoneNumber: String = "",
    val isAnonymous: Boolean = true,
    val createdAt: Long = 0L,
    val lastLoginAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)

@Entity(
    tableName = "audit_logs",
    indices = [Index("createdAt")],
)
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val ownerId: String = "",
    val event: String = "",
    val message: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)

/**
 * Outbox antrean sinkronisasi persisten. Satu baris per (entityType, entityId)
 * — operasi baru MENGGANTIKAN operasi lama yang belum terkirim (idempoten).
 * Baris gagal TIDAK pernah dihapus; hanya dihapus setelah konfirmasi sukses cloud.
 */
@Entity(
    tableName = "sync_outbox",
    indices = [Index(value = ["entityType", "entityId"], unique = true)],
)
data class OutboxEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entityType: String,
    val entityId: String,
    val op: String = SyncOps.UPSERT,
    val enqueuedAt: Long = 0L,
    val attempts: Int = 0,
    val lastError: String = "",
    val lastAttemptAt: Long = 0L,
)
