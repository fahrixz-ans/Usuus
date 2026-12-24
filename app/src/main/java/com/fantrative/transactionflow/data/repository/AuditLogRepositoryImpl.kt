package com.fantrative.transactionflow.data.repository

import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestoreFlow.observe
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.auditToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toAuditLog
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.domain.model.AuditEvent
import com.fantrative.transactionflow.domain.model.AuditLogEntry
import com.fantrative.transactionflow.domain.repository.AuditLogRepository
import com.google.firebase.firestore.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuditLogRepositoryImpl @Inject constructor(
    private val firebase: FirebaseProvider,
) : AuditLogRepository {

    private val db get() = firebase.requireDb()

    override suspend fun log(uid: String, event: AuditEvent, message: String) {
        // Audit log tidak boleh menggagalkan operasi utama.
        runCatching {
            db.collection(FirestorePaths.auditLogs(uid)).document()
                .set(auditToMap(AuditLogEntry(ownerId = uid, event = event, message = message)))
                .await()
        }
    }

    override fun observeRecent(uid: String, limit: Long): Flow<List<AuditLogEntry>> =
        db.collection(FirestorePaths.auditLogs(uid))
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)
            .observe { it.toAuditLog() }
}
