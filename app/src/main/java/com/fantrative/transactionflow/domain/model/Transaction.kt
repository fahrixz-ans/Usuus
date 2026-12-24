package com.fantrative.transactionflow.domain.model

import java.time.LocalDate
import java.time.LocalTime

enum class TransactionType { INCOME, EXPENSE, TRANSFER }

/** Arah entri transfer. Transfer SELALU membuat dua entri terhubung via [Transaction.transferId]. */
enum class TransferDirection { OUT, IN }

enum class ReimbursementStatus { NONE, PENDING, PARTIAL, REIMBURSED }

/** Sumber input transaksi. */
enum class EntrySource { MANUAL, VOICE, OCR, RECURRING, TEMPLATE, SMART_RULE, ADJUSTMENT }

/** Bagian pembagian pengeluaran (split). Jumlah seluruh bagian = nominal transaksi. */
data class SplitPart(
    val categoryId: String = "",
    val categoryName: String = "",
    val amount: Long = 0L,
)

/**
 * Satu entri transaksi. Prinsip penting:
 * - INCOME  : hanya menambah akun [accountId].
 * - EXPENSE : hanya mengurangi akun [accountId].
 * - TRANSFER: dibuat SEPASANG (OUT dari akun asal, IN ke akun tujuan) dengan
 *   [transferId] sama; keduanya dihapus/diubah bersama dalam satu batch Firestore.
 *   Transfer tidak pernah dihitung sebagai pemasukan/pengeluaran.
 */
data class Transaction(
    val id: String = "",
    val ownerId: String = "",
    val type: TransactionType = TransactionType.EXPENSE,
    /** Untuk TRANSFER: arah entri. */
    val direction: TransferDirection? = null,
    val amount: Long = 0L,
    val categoryId: String = "",
    val categoryName: String = "",
    /** Nama sumber pemasukan / tujuan pengeluaran, mis. "Kantor" atau "Kantin". */
    val name: String = "",
    val accountId: String = "",
    val accountName: String = "",
    /** Akun lawan pada transfer. */
    val counterAccountId: String = "",
    val counterAccountName: String = "",
    /** ID penghubung pasangan transfer. */
    val transferId: String = "",
    /** Tanggal lokal pembukuan. */
    val date: LocalDate = LocalDate.now(),
    val time: LocalTime = LocalTime.now(),
    val note: String = "",
    val tags: List<String> = emptyList(),
    /** Nama file lampiran (struk/foto) di penyimpanan internal aplikasi. */
    val attachments: List<String> = emptyList(),
    val splits: List<SplitPart> = emptyList(),
    val reimbursementStatus: ReimbursementStatus = ReimbursementStatus.NONE,
    val reimbursedAmount: Long = 0L,
    val source: EntrySource = EntrySource.MANUAL,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    val isTransfer: Boolean get() = type == TransactionType.TRANSFER
}
