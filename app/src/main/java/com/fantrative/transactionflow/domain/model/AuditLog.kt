package com.fantrative.transactionflow.domain.model

/** Peristiwa yang dicatat di audit log (jejak keamanan). */
enum class AuditEvent {
    LOGIN_SUCCESS,
    LOGIN_FAILED,
    LOGOUT,
    PASSWORD_RESET_REQUESTED,
    EMAIL_VERIFICATION_SENT,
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
    // Event Authentication Center
    GUEST_SESSION_STARTED,
    GUEST_UPGRADED,
    PROVIDER_LINKED,
    PROVIDER_UNLINKED,
    PHONE_OTP_SENT,
    PASSWORD_CHANGED,
    ACCOUNT_DELETED,
}

data class AuditLogEntry(
    val id: String = "",
    val ownerId: String = "",
    val event: AuditEvent = AuditEvent.LOGIN_SUCCESS,
    val message: String = "",
    val createdAt: Long = 0L,
)
