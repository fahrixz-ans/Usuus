package com.fantrative.transactionflow.data.repository

import androidx.room.withTransaction
import com.fantrative.transactionflow.data.local.EntityMappers.toDomain
import com.fantrative.transactionflow.data.local.EntityMappers.toEntity
import com.fantrative.transactionflow.data.local.OutboxEntity
import com.fantrative.transactionflow.data.local.SyncEntityTypes
import com.fantrative.transactionflow.data.local.SyncOps
import com.fantrative.transactionflow.data.local.SyncStatus
import com.fantrative.transactionflow.data.local.TransactionFlowDatabase
import com.fantrative.transactionflow.domain.model.AuditEvent
import com.fantrative.transactionflow.domain.model.AuditLogEntry
import com.fantrative.transactionflow.domain.repository.AuditLogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Jejak audit berbasis Room: append-only lokal + diunggah ke Firestore
 * (koleksi audit_logs tetap append-only di rules). Gagal menulis audit
 * tidak boleh menggagalkan operasi utama.
 */
@Singleton
class AuditLogRepositoryImpl @Inject constructor(
    private val db: TransactionFlowDatabase,
) : AuditLogRepository {

    private val dao = db.auditLogDao()
    private val outboxDao = db.outboxDao()

    override suspend fun log(uid: String, event: AuditEvent, message: String) {
        runCatching {
            val timestamp = System.currentTimeMillis()
            val id = UUID.randomUUID().toString()
            db.withTransaction {
                dao.insert(
                    AuditLogEntry(
                        id = id,
                        ownerId = uid,
                        event = event,
                        message = message,
                        createdAt = timestamp,
                    ).toEntity(SyncStatus.PENDING),
                )
                outboxDao.enqueue(
                    OutboxEntity(
                        entityType = SyncEntityTypes.AUDIT,
                        entityId = id,
                        op = SyncOps.UPSERT,
                        enqueuedAt = timestamp,
                    ),
                )
            }
        }
    }

    override fun observeRecent(uid: String, limit: Long): Flow<List<AuditLogEntry>> =
        dao.observeRecent(limit.toInt()).map { rows -> rows.map { it.toDomain() } }
}
