package com.fantrative.transactionflow.domain.statement

import java.time.LocalDate
import java.time.LocalTime

/**
 * Model-model fitur impor e-statement universal (addendum persyaratan B–H).
 *
 * Prinsip:
 * - Semua parsing berjalan LOKAL di perangkat; tidak ada unggahan ke pihak ketiga.
 * - Hasil ekstraksi SELALU berupa pratinjau yang harus diperiksa & dikonfirmasi
 *   pengguna sebelum ditulis ke database.
 * - Penyedia bank/e-wallet hanyalah "dugaan label" — tidak ada klaim dukungan
 *   resmi untuk penyedia tertentu sebelum teruji dengan dokumen nyata.
 */

/** Jenis berkas yang dikenali sistem impor. */
enum class StatementFileType {
    CSV,
    XLSX,
    PDF_DIGITAL,
    PDF_SCAN,
    IMAGE,
}

/** Arah mutasi uang pada baris e-statement. */
enum class StatementDirection {
    /** Uang keluar (debit bank / pengeluaran). */
    OUT,

    /** Uang masuk (credit bank / pemasukan). */
    IN,

    /** Tidak diketahui — pengguna menentukan saat pratinjau. */
    UNKNOWN,
}

/** Status satu baris hasil ekstraksi. */
enum class RowParseStatus {
    /** Terbaca lengkap (tanggal + nominal minimal). */
    OK,

    /** Terbaca sebagian / ragu — perlu pemeriksaan pengguna. */
    NEEDS_ATTENTION,

    /** Gagal dibaca — ditampilkan agar pengguna tahu, tidak diimpor otomatis. */
    FAILED,
}

/**
 * Pemetaan kolom untuk dokumen berbentuk tabel (CSV/XLSX dan beberapa PDF).
 * Indeks kolom berbasis 0. Nilai -1 = kolom tidak tersedia.
 */
data class ColumnMapping(
    val date: Int = -1,
    val time: Int = -1,
    val description: Int = -1,
    val amount: Int = -1,
    val debit: Int = -1,
    val credit: Int = -1,
    val type: Int = -1,
    val externalId: Int = -1,
    val reference: Int = -1,
    val currency: Int = -1,
) {
    /** Pemetaan minimal: tanggal + (nominal tunggal ATAU pasangan debit/kredit). */
    fun isMinimal(): Boolean = date >= 0 &&
        (amount >= 0 || (debit >= 0 && credit >= 0))

    /** Kolom-kolom yang dipakai (untuk validasi tidak tumpang tindih). */
    fun usedColumns(): List<Int> = listOf(
        date, time, description, amount, debit, credit,
        type, externalId, reference, currency,
    ).filter { it >= 0 }
}

/** Hasil analisis satu berkas oleh sistem impor. */
data class StatementAnalysis(
    val fileName: String,
    val fileSizeBytes: Long,
    val fileType: StatementFileType,
    /** Dugaan penyedia (hanya label informasi, bisa kosong). */
    val providerHint: String,
    /** Pemetaan kolom yang terdeteksi otomatis (bila format tabel). */
    val detectedMapping: ColumnMapping? = null,
    /** Baris hasil ekstraksi (pratinjau — belum tersimpan). */
    val rows: List<ImportedStatementRow> = emptyList(),
    /** Peringatan untuk pengguna (mis. jumlah baris yang gagal dibaca). */
    val warnings: List<String> = emptyList(),
    /** Baris header mentah (untuk pemetaan manual bila deteksi otomatis gagal). */
    val headerRow: List<String> = emptyList(),
    /** Contoh baris data mentah (maks 5) untuk membantu pemetaan manual. */
    val sampleRows: List<List<String>> = emptyList(),
    /** Jumlah baris data mentah (sebelum ekstraksi). */
    val rawRowCount: Int = 0,
) {
    val okRowCount: Int get() = rows.count { it.status == RowParseStatus.OK }
    val needsAttentionCount: Int get() = rows.count { it.status == RowParseStatus.NEEDS_ATTENTION }
    val failedCount: Int get() = rows.count { it.status == RowParseStatus.FAILED }
}

/**
 * Satu baris transaksi hasil ekstraksi e-statement (pratinjau).
 * Nominal [amount] SELALU positif (absolut); arah ada di [direction].
 */
data class ImportedStatementRow(
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val description: String = "",
    val amount: Long? = null,
    val direction: StatementDirection = StatementDirection.UNKNOWN,
    val externalId: String = "",
    val referenceNumber: String = "",
    val currency: String = "IDR",
    val status: RowParseStatus = RowParseStatus.OK,
    /** Alasan status NEEDS_ATTENTION/FAILED (untuk pengguna, bukan log). */
    val statusReason: String = "",
    /** Baris asal (indeks pada dokumen) untuk navigasi pratinjau. */
    val sourceRowIndex: Int = -1,
    // ---- diisi setelah pemeriksaan duplikat ----
    val duplicateOfId: String? = null,
    val needsReview: Boolean = false,
    /** Dipilih (checkbox) atau tidak pada pratinjau. */
    val include: Boolean = true,
)

/** Hasil pemeriksaan duplikat satu baris terhadap transaksi yang sudah ada. */
data class DuplicateVerdict(
    val isDuplicate: Boolean,
    val needsReview: Boolean,
    /** ID transaksi lokal yang cocok (untuk ditampilkan ke pengguna). */
    val matchedLocalId: String? = null,
    /** Ringkasan singkat kenapa dianggap duplikat/ragu. */
    val reason: String = "",
)

/** Statistik pratinjau impor (addendum persyaratan F). */
data class ImportPreviewStats(
    val totalFound: Int,
    val newCount: Int,
    val duplicateCount: Int,
    val needsReviewCount: Int,
    val failedCount: Int,
)

/** Galat khusus sistem impor dengan pesan yang aman untuk pengguna. */
open class StatementImportException(
    message: String,
    /** true = masalah pada berkas (rusak/terenkripsi/terlalu besar/format tak dikenal). */
    val isFileProblem: Boolean = true,
) : Exception(message)
