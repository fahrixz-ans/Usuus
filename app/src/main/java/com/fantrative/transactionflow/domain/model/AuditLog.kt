package com.fantrative.transactionflow.domain.model

/** Peristiwa yang dicatat di audit log (jejak keamanan). */
enum class AuditEvent {
    UNKNOWN,
    PIN_ENABLED,
    PIN_CHANGED,
    PIN_DISABLED,
    BIOMETRIC_ENABLED,
    BIOMETRIC_DISABLED,
    AUTO_LOCK_CHANGED,
    BACKUP_CREATED,
    BACKUP_RESTORED,
    BACKUP_FAILED,
    TRANSACTION_CREATED,
    TRANSACTION_UPDATED,
    TRANSACTION_DELETED,
    TRANSFER_CREATED,
    ACCOUNT_CREATED,
    ACCOUNT_UPDATED,
    ACCOUNT_DEACTIVATED,
    DATA_EXPORTED,
    APP_LOCK_OPENED,
    APP_LOCK_FAILED,
    RESTORE_REJECTED,
    SYNC_FAILED,
}

data class AuditLogEntry(
    val id: String = "",
    val ownerId: String = "",
    val event: AuditEvent = AuditEvent.UNKNOWN,
    val message: String = "",
    val createdAt: Long = 0L,
)
