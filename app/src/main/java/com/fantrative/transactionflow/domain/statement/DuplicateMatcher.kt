package com.fantrative.transactionflow.domain.statement

import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType

/**
 * Deteksi duplikat hasil impor — addendum persyaratan F.
 *
 * BERLAPIS (paling kuat → paling lemah), TIDAK hanya mengandalkan deskripsi:
 *
 * 1. ID eksternal sama (ID transaksi penyedia)          → DUPLIKAT
 * 2. Nomor referensi sama (tidak kosong)                → DUPLIKAT
 * 3. Tanggal sama + nominal sama + akun sama            → DUPLIKAT
 * 4. Tanggal sama + nominal sama + deskripsi mirip      → DUPLIKAT
 * 5. Tanggal sama + nominal sama (akun/deskripsi beda)  → PERLU DICEK
 *
 * Transaksi yang hanya TERLIHAT MIRIP (nominal sama tanggal berdekatan tapi
 * deskripsi/akun berbeda) TIDAK dihapus otomatis — hanya ditandai "perlu
 * dicek" dan keputusan tetap di tangan pengguna di halaman pratinjau.
 */
object DuplicateMatcher {

    /** Batas tanggal ±hari untuk pemeriksaan lemah. */
    const val WEAK_DATE_TOLERANCE_DAYS = 3L

    /**
     * Cocokkan satu baris impor terhadap seluruh transaksi lokal.
     * [accountName] adalah akun tujuan impor saat ini (bisa berbeda dari
     * akun transaksi lama yang tersimpan).
     */
    fun match(
        row: ImportedStatementRow,
        existing: List<Transaction>,
        importAccountId: String = "",
    ): DuplicateVerdict {
        if (existing.isEmpty()) return DuplicateVerdict(false, false)

        val sameDay = existing.filter { it.date == row.date }

        // 1. ID eksternal.
        if (row.externalId.isNotBlank()) {
            sameDay.firstOrNull { it.externalId == row.externalId }?.let {
                return DuplicateVerdict(true, false, it.id, "ID transaksi penyedia sama.")
            }
        }
        // 2. Nomor referensi.
        if (row.referenceNumber.isNotBlank()) {
            sameDay.firstOrNull { it.referenceNumber == row.referenceNumber }?.let {
                return DuplicateVerdict(true, false, it.id, "Nomor referensi sama.")
            }
        }

        val amount = row.amount ?: return DuplicateVerdict(false, false)

        // 3. Tanggal + nominal + akun.
        sameDay.filter { it.amount == amount && it.accountId == importAccountId }
            .firstOrNull()?.let {
                return DuplicateVerdict(true, false, it.id, "Tanggal, nominal, dan akun sama.")
            }

        // 4. Tanggal + nominal + deskripsi mirip.
        sameDay.filter { it.amount == amount }
            .firstOrNull { isSimilarDescription(it.name, row.description) }
            ?.let {
                return DuplicateVerdict(
                    true, false, it.id,
                    "Tanggal & nominal sama, deskripsi mirip.",
                )
            }

        // 5. Tanggal + nominal (akun/deskripsi beda) → perlu dicek pengguna.
        sameDay.firstOrNull { it.amount == amount }?.let {
            return DuplicateVerdict(
                false, true, it.id,
                "Tanggal & nominal sama, tetapi akun/deskripsi berbeda — periksa dulu.",
            )
        }

        // Tanggal berdekatan + nominal + deskripsi mirip → perlu dicek.
        existing.firstOrNull {
            kotlin.math.abs(
                it.date.toEpochDay() - (row.date?.toEpochDay() ?: return@firstOrNull false),
            ) <= WEAK_DATE_TOLERANCE_DAYS &&
                it.amount == amount &&
                isSimilarDescription(it.name, row.description)
        }?.let {
            return DuplicateVerdict(
                false, true, it.id,
                "Nominal & deskripsi mirip pada tanggal berdekatan — periksa dulu.",
            )
        }

        return DuplicateVerdict(false, false)
    }

    /**
     * Kemiripan deskripsi: sama bila token kata (≥3 huruf) beririsan ≥ 60%
     * atau satu memuat satuan lain. Aman terhadap kapitalisasi/tanda baca.
     */
    fun isSimilarDescription(a: String, b: String): Boolean {
        val ta = tokens(a)
        val tb = tokens(b)
        if (ta.isEmpty() || tb.isEmpty()) return a.isBlank() && b.isBlank()
        val inter = ta.intersect(tb).size
        val union = ta.union(tb).size
        if (union > 0 && inter.toDouble() / union >= 0.6) return true
        val joined = ta.joinToString(" ")
        val joinedB = tb.joinToString(" ")
        return (joined.length >= 6 && joinedB.contains(joined)) ||
            (joinedB.length >= 6 && joined.contains(joinedB))
    }

    private fun tokens(s: String): Set<String> = s.lowercase()
        .replace(Regex("[^a-z0-9\\s]"), " ")
        .split(Regex("\\s+"))
        .filter { it.length >= 3 }
        .toSet()

    /** Statistik pratinjau sesuai persyaratan F. */
    fun stats(rows: List<ImportedStatementRow>): ImportPreviewStats = ImportPreviewStats(
        totalFound = rows.size,
        newCount = rows.count {
            it.include && it.duplicateOfId == null && !it.needsReview &&
                it.status != RowParseStatus.FAILED
        },
        duplicateCount = rows.count { it.duplicateOfId != null },
        needsReviewCount = rows.count { it.needsReview },
        failedCount = rows.count { it.status == RowParseStatus.FAILED },
    )
}
