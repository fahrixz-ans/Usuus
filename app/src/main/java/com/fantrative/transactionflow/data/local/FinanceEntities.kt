package com.fantrative.transactionflow.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Entitas Room — sumber data operasional utama (offline-first).
 * Konvensi: `syncStatus` + `deleted` mengatur sinkronisasi ke Firestore;
 * `deleted=true` berarti penghapusan lunak (tombstone) menunggu konfirmasi cloud.
 * Tanggal disimpan sebagai ISO "yyyy-MM-dd" (konsisten dengan Firestore),
 * waktu sebagai menit sejak tengah malam, timestamp sebagai epochMillis.
 */

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val ownerId: String = "",
    val name: String = "",
    val type: String = "OTHER",
    val balanceStart: Long = 0L,
    val balanceCurrent: Long = 0L,
    val isActive: Boolean = true,
    val lowBalanceThreshold: Long = 0L,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val ownerId: String = "",
    val name: String = "",
    val type: String = "EXPENSE",
    val iconKey: String = "category",
    val colorHex: String = "#4F46E5",
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["dateIso", "createdAt"]),
        Index(value = ["type", "dateIso"]),
        Index(value = ["accountId", "dateIso"]),
        Index(value = ["categoryId", "dateIso"]),
        Index(value = ["transferId"]),
        Index(value = ["syncStatus"]),
        Index(value = ["externalId"]),
        Index(value = ["importBatchId"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val ownerId: String = "",
    val type: String = "EXPENSE",
    /** null untuk transaksi non-transfer. */
    val direction: String? = null,
    val amount: Long = 0L,
    val categoryId: String = "",
    val categoryName: String = "",
    val name: String = "",
    val accountId: String = "",
    val accountName: String = "",
    val counterAccountId: String = "",
    val counterAccountName: String = "",
    val transferId: String = "",
    val dateIso: String = "",
    val timeMinutes: Int = 0,
    val note: String = "",
    val tags: List<String> = emptyList(),
    val attachments: List<String> = emptyList(),
    val splits: List<SplitPartColumn> = emptyList(),
    val reimbursementStatus: String = "NONE",
    val reimbursedAmount: Long = 0L,
    val source: String = "MANUAL",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    // ---- Metadata hasil impor e-statement (addendum persyaratan E) ----
    val externalId: String = "",
    val referenceNumber: String = "",
    val currency: String = "IDR",
    val importBatchId: String = "",
    val sourceFile: String = "",
    val providerName: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)

/** Bagian split transaksi (disimpan sebagai JSON pada kolom, bawaan [kotlinx.serialization]). */
@kotlinx.serialization.Serializable
data class SplitPartColumn(
    val categoryId: String = "",
    val categoryName: String = "",
    val amount: Long = 0L,
)

/** Metadata transfer: dokumen users/{uid}/transfers/{transferId}. */
@Entity(tableName = "transfers")
data class TransferEntity(
    @PrimaryKey val transferId: String,
    val fromAccountId: String = "",
    val fromAccountName: String = "",
    val toAccountId: String = "",
    val toAccountName: String = "",
    val amount: Long = 0L,
    val dateIso: String = "",
    val outTransactionId: String = "",
    val inTransactionId: String = "",
    val note: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val syncStatus: String = SyncStatus.PENDING,
    val deleted: Boolean = false,
)
