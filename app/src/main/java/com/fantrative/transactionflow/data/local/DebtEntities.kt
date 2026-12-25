package com.fantrative.transactionflow.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "debts")
data class DebtEntity(
    @PrimaryKey val id: String,
    val ownerId: String = "",
    val personName: String = "",
    val amountOriginal: Long = 0L,
    val amountRemaining: Long = 0L,
    val dueDateIso: String? = null,
    val installmentAmount: Long = 0L,
    val installmentFrequency: String = "MONTHLY",
    val status: String = "ACTIVE",
    val note: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)

@Entity(
    tableName = "debt_payments",
    indices = [Index("debtId")],
)
data class DebtPaymentEntity(
    @PrimaryKey val id: String,
    val debtId: String = "",
    val amount: Long = 0L,
    val dateIso: String = "",
    val note: String = "",
    val linkedTransactionId: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)

@Entity(tableName = "receivables")
data class ReceivableEntity(
    @PrimaryKey val id: String,
    val ownerId: String = "",
    val personName: String = "",
    val amountOriginal: Long = 0L,
    val amountRemaining: Long = 0L,
    val dueDateIso: String? = null,
    val status: String = "ACTIVE",
    val note: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)

@Entity(
    tableName = "receivable_payments",
    indices = [Index("receivableId")],
)
data class ReceivablePaymentEntity(
    @PrimaryKey val id: String,
    val receivableId: String = "",
    val amount: Long = 0L,
    val dateIso: String = "",
    val note: String = "",
    val linkedTransactionId: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)
