package com.fantrative.transactionflow.domain.repository

import com.fantrative.transactionflow.domain.model.AuditEvent
import com.fantrative.transactionflow.domain.model.AuditLogEntry
import kotlinx.coroutines.flow.Flow

/** Jejak audit keamanan (percobaan login, PIN, backup, dsb). */
interface AuditLogRepository {

    suspend fun log(uid: String, event: AuditEvent, message: String)

    fun observeRecent(uid: String, limit: Long = 50): Flow<List<AuditLogEntry>>
}
