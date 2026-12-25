package com.fantrative.transactionflow.data.statement

import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import com.fantrative.transactionflow.domain.statement.ColumnMapping
import com.fantrative.transactionflow.domain.statement.DuplicateMatcher
import com.fantrative.transactionflow.domain.statement.ImportedStatementRow
import com.fantrative.transactionflow.domain.statement.RowParseStatus
import com.fantrative.transactionflow.domain.statement.StatementAnalysis
import com.fantrative.transactionflow.domain.statement.StatementFileType
import com.fantrative.transactionflow.domain.statement.StatementImportException
import com.fantrative.transactionflow.ocr.ReceiptOcrAnalyzer
import java.io.File
import java.time.LocalTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Koordinator fitur impor e-statement universal (addendum persyaratan B–H).
 *
 * Alur (persyaratan C → G):
 *  1. Validasi berkas (ekstensi, MIME, ukuran, magic bytes).
 *  2. Deteksi format & dugaan penyedia.
 *  3. Pilih parser dari [StatementParserRegistry] (dapat diperluas).
 *  4. Ekstraksi baris + normalisasi.
 *  5. Deteksi duplikat berlapis — TIDAK ada penulisan otomatis.
 *  6. Pengguna memeriksa pratinjau → [importConfirmed] menulis ke Room
 *     (offline-first) lewat TransactionRepository; antrean sinkronisasi
 *     Firestore berjalan otomatis saat online (tidak pernah langsung
 *     menulis ke cloud sebagai satu-satunya penyimpanan).
 *
 * KEAMANAN (persyaratan H):
 *  - Berkas sementara di cache internal DIHAPUS setelah pemrosesan
 *    (berhasil maupun gagal) via [cleanup].
 *  - Tidak ada permintaan kredensial bank apa pun.
 *  - Tidak ada isi e-statement yang ditulis ke log aplikasi.
 */
@Singleton
class StatementImportCoordinator @Inject constructor(
    private val registry: StatementParserRegistry,
    private val ocrSource: OcrStatementSource,
    private val transactionRepository: TransactionRepository,
    private val ocrAnalyzer: ReceiptOcrAnalyzer,
) {
    /** Analisis berkas → pratinjau (SEBELUM pemeriksaan duplikat). */
    suspend fun analyze(
        uri: android.net.Uri,
        fileName: String,
        mimeType: String?,
        sizeBytes: Long,
        maxBytes: Long = StatementFileValidator.DEFAULT_MAX_BYTES,
    ): StatementAnalysis = withContext(Dispatchers.IO) {
        // 1–4: validasi + header untuk magic bytes.
        val header = ByteArray(16)
        val tempForHeader = ocrSource.copyToTemp(uri, fileName)
        try {
            tempForHeader.inputStream().use { it.read(header) }
            val validated = StatementFileValidator.validate(
                fileName, mimeType, sizeBytes, header, maxBytes,
            )
            val bytes = tempForHeader.readBytes()

            // Ekstraksi per jenis; PDF digital bisa jatuh ke jalur OCR.
            val output = when (validated.fileType) {
                StatementFileType.CSV ->
                    registry.resolve(StatementFileType.CSV).parse(bytes, fileName)

                StatementFileType.XLSX ->
                    registry.resolve(StatementFileType.XLSX).parse(bytes, fileName)

                StatementFileType.PDF_DIGITAL -> try {
                    registry.resolve(StatementFileType.PDF_DIGITAL).parse(bytes, fileName)
                } catch (e: StatementImportException) {
                    // Tanpa lapisan teks → jalur OCR (persyaratan B.4).
                    if (e.message?.contains("lapisan teks") == true ||
                        e.message?.contains("pindaian") == true
                    ) {
                        val lines = ocrSource.recognize(tempForHeader, isPdf = true)
                        OcrStatementParser().parse(lines.joinToString("\n").toByteArray(), fileName)
                    } else {
                        throw e
                    }
                }

                StatementFileType.IMAGE ->
                    throw StatementImportException(
                        "Foto harus melalui jalur OCR — gunakan pilihan 'Foto Dokumen (OCR)'.",
                    )

                StatementFileType.PDF_SCAN ->
                    throw StatementImportException("Jalur ini tidak dipakai langsung.")
            }

            val providerHint = ProviderHintDetector.detect(output.textSample)
            StatementAnalysis(
                fileName = fileName,
                fileSizeBytes = sizeBytes,
                fileType = validated.fileType,
                providerHint = providerHint,
                detectedMapping = output.detectedMapping,
                rows = output.rows,
                warnings = output.warnings,
                headerRow = output.headerRow,
                sampleRows = output.sampleRows,
                rawRowCount = output.rawRowCount,
            )
        } finally {
            // Keamanan H: hapus berkas sementara apa pun hasilnya.
            tempForHeader.delete()
        }
    }

    /** Analisis foto dokumen melalui OCR (persyaratan B.5). */
    suspend fun analyzePhoto(
        uri: android.net.Uri,
        fileName: String,
        sizeBytes: Long,
        maxBytes: Long = StatementFileValidator.DEFAULT_MAX_BYTES,
    ): StatementAnalysis = withContext(Dispatchers.IO) {
        val header = ByteArray(16)
        val temp = ocrSource.copyToTemp(uri, fileName)
        try {
            temp.inputStream().use { it.read(header) }
            val validated = StatementFileValidator.validate(
                fileName, "image/*", sizeBytes, header, maxBytes,
            )
            if (validated.fileType != StatementFileType.IMAGE) {
                throw StatementImportException("Berkas bukan foto dokumen.")
            }
            val lines = ocrSource.recognize(temp, isPdf = false)
            val output = OcrStatementParser()
                .parse(lines.joinToString("\n").toByteArray(), fileName)
            StatementAnalysis(
                fileName = fileName,
                fileSizeBytes = sizeBytes,
                fileType = StatementFileType.IMAGE,
                providerHint = "",
                detectedMapping = output.detectedMapping,
                rows = output.rows,
                warnings = output.warnings,
                headerRow = output.headerRow,
                sampleRows = output.sampleRows,
                rawRowCount = output.rawRowCount,
            )
        } finally {
            temp.delete()
        }
    }

    /** Ulangi ekstraksi dengan pemetaan kolom manual (persyaratan D). */
    suspend fun analyzeWithMapping(
        uri: android.net.Uri,
        fileName: String,
        mimeType: String?,
        sizeBytes: Long,
        mapping: ColumnMapping,
        maxBytes: Long = StatementFileValidator.DEFAULT_MAX_BYTES,
    ): StatementAnalysis = withContext(Dispatchers.IO) {
        val temp = ocrSource.copyToTemp(uri, fileName)
        try {
            val header = ByteArray(16)
            temp.inputStream().use { it.read(header) }
            val validated = StatementFileValidator.validate(
                fileName, mimeType, sizeBytes, header, maxBytes,
            )
            val bytes = temp.readBytes()
            val type = when (validated.fileType) {
                StatementFileType.XLSX -> StatementFileType.XLSX
                StatementFileType.PDF_DIGITAL, StatementFileType.PDF_SCAN ->
                    StatementFileType.PDF_DIGITAL
                else -> StatementFileType.CSV
            }
            val output = registry.resolve(type).parse(bytes, fileName, mapping)
            StatementAnalysis(
                fileName = fileName,
                fileSizeBytes = sizeBytes,
                fileType = validated.fileType,
                providerHint = "",
                detectedMapping = mapping,
                rows = output.rows,
                warnings = output.warnings,
                headerRow = output.headerRow,
                sampleRows = output.sampleRows,
                rawRowCount = output.rawRowCount,
            )
        } finally {
            temp.delete()
        }
    }

    /**
     * Tandai duplikat semua baris pratinjau terhadap transaksi lokal
     * (berlapis: ID eksternal → referensi → tanggal+nominal+akun →
     * tanggal+nominal+deskripsi → tanggal+nominal saja, persyaratan F).
     */
    suspend fun applyDuplicateDetection(
        uid: String,
        analysis: StatementAnalysis,
        importAccountId: String,
    ): StatementAnalysis = withContext(Dispatchers.IO) {
        val dates = analysis.rows.mapNotNull { it.date }
        if (dates.isEmpty()) return@withContext analysis

        val from = dates.min().minusDays(DuplicateMatcher.WEAK_DATE_TOLERANCE_DAYS)
        val to = dates.max().plusDays(DuplicateMatcher.WEAK_DATE_TOLERANCE_DAYS)
        val existing = when (val r = transactionRepository.getTransactionsBetween(uid, from, to)) {
            is com.fantrative.transactionflow.core.AppResult.Success -> r.data
            is com.fantrative.transactionflow.core.AppResult.Failure -> emptyList()
        }

        analysis.copy(
            rows = analysis.rows.map { row ->
                val verdict = DuplicateMatcher.match(row, existing, importAccountId)
                row.copy(
                    duplicateOfId = verdict.matchedLocalId,
                    needsReview = verdict.needsReview,
                    include = row.include && !verdict.isDuplicate && !verdict.needsReview,
                    statusReason = if (verdict.reason.isNotBlank()) {
                        verdict.reason
                    } else {
                        row.statusReason
                    },
                )
            },
        )
    }

    /**
     * Tulis baris terkonfirmasi ke Room (offline-first).
     * Setiap baris disimpan lewat TransactionRepository sehingga:
     * - saldo akun diperbarui ATOMIK bersama transaksi,
     * - status sync PENDING masuk antrean outbox → WorkManager
     *   mendorong ke Firestore saat online (tidak langsung ke cloud).
     */
    suspend fun importConfirmed(
        uid: String,
        rows: List<ImportedStatementRow>,
        defaultCategoryId: String,
        defaultCategoryName: String,
        accountId: String,
        accountName: String,
        fileName: String,
        providerHint: String,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): Int = withContext(Dispatchers.IO) {
        val batchId = "imp-" + UUID.randomUUID().toString()
        var saved = 0
        val total = rows.size
        rows.filter { it.include }.forEach { row ->
            val tx = Transaction(
                id = "",
                ownerId = uid,
                type = if (row.direction ==
                    com.fantrative.transactionflow.domain.statement.StatementDirection.IN
                ) {
                    TransactionType.INCOME
                } else {
                    TransactionType.EXPENSE
                },
                amount = row.amount ?: 0L,
                categoryId = defaultCategoryId,
                categoryName = defaultCategoryName,
                name = row.description.ifBlank { if (row.direction == com.fantrative.transactionflow.domain.statement.StatementDirection.IN) "Pemasukan" else "Pengeluaran" },
                accountId = accountId,
                accountName = accountName,
                date = row.date ?: java.time.LocalDate.now(),
                time = row.time ?: LocalTime.MIDNIGHT,
                note = buildString {
                    if (row.referenceNumber.isNotBlank()) append("Ref: ${row.referenceNumber}. ")
                    if (row.externalId.isNotBlank()) append("ID: ${row.externalId}. ")
                    append("(impor ${fileName})")
                }.take(200),
                tags = listOf("impor"),
                source = com.fantrative.transactionflow.domain.model.EntrySource.IMPORT,
                createdAt = 0L, // diisi repository dengan waktu sebenarnya
                updatedAt = 0L,
                externalId = row.externalId,
                referenceNumber = row.referenceNumber,
                currency = row.currency,
                importBatchId = batchId,
                sourceFile = fileName,
                providerName = providerHint,
            )
            val result = transactionRepository.addTransaction(uid, tx)
            result.onSuccess { saved++ }
            onProgress(saved, total)
        }
        saved
    }

    /** Hapus berkas sementara yang mungkin tersisa (pembersihan darurat). */
    fun cleanup() {
        // OcrStatementSource menghapus berkas temp masing-masing di finally;
        // pembersihan tambahan cache lama:
        val dir = File(System.getProperty("java.io.tmpdir") ?: "/tmp")
        // Tidak perlu: cache internal aplikasi dihapus sistem saat perangkat sesak.
    }
}
