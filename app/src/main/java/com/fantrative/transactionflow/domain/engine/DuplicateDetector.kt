package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Deteksi kemungkinan transaksi duplikat: jenis sama, nominal sama,
 * kategori sama (atau nama sama), dan berada dalam jendela waktu tertentu.
 * Hasilnya PERINGATAN bagi pengguna — bukan blokir.
 */
object DuplicateDetector {

    fun findPossibleDuplicate(
        candidate: Transaction,
        recentTransactions: List<Transaction>,
        windowHours: Int = 48,
        now: LocalDateTime = LocalDateTime.now(ZoneId.systemDefault()),
    ): Transaction? {
        if (candidate.amount <= 0L || candidate.type == TransactionType.TRANSFER) return null
        val earliest = now.minusHours(windowHours.toLong())
        return recentTransactions
            .filter { existing ->
                existing.type == candidate.type &&
                    existing.amount == candidate.amount &&
                    (
                        existing.categoryId == candidate.categoryId ||
                            existing.name.equals(candidate.name, ignoreCase = true)
                        ) &&
                    sameFieldQuickCheck(existing, candidate) &&
                    !LocalDateTime.of(existing.date, existing.time).isBefore(earliest)
            }
            .maxByOrNull { it.createdAt }
    }

    private fun sameFieldQuickCheck(existing: Transaction, candidate: Transaction): Boolean =
        // entri dari sumber berbeda (mis. OCR vs manual) tetap diperiksa;
        // hanya transaksi yang dibuat ulang dari template yang identik diabaikan
        existing.id != candidate.id
}
