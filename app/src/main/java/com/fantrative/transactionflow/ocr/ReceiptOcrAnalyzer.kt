package com.fantrative.transactionflow.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Hasil OCR struk — SELALU berupa draf yang harus dikonfirmasi pengguna. */
data class OcrDraft(
    val merchant: String = "",
    val total: Long? = null,
    val date: LocalDate? = null,
    val candidateAmounts: List<Long> = emptyList(),
    val rawText: String = "",
)

/**
 * Analisis OCR struk memakai ML Kit Text Recognition (on-device, Latin).
 * Pengambilan gambar dilakukan UI (kamera/photo picker); kelas ini hanya
 * mengenali teks dan menguraikan kandidat nilai.
 */
@Singleton
class ReceiptOcrAnalyzer @Inject constructor() {

    /** Kenali teks pada bitmap struk. */
    suspend fun recognize(bitmap: Bitmap): String {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val image = InputImage.fromBitmap(bitmap, 0)
        val visionText = recognizer.process(image).await()
        return visionText.text
    }

    /** Menguraikan draf transaksi dari teks struk (kandidat, bukan kepastian). */
    fun parse(rawText: String, today: LocalDate = LocalDate.now()): OcrDraft {
        val lines = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        // 1) Merchant: baris pertama non-tanggal non-angka.
        val merchant = lines.firstOrNull { line ->
            line.any { it.isLetter() } && !line.matches(Regex("^[0-9./,\\- ]+$"))
        }?.take(40).orEmpty()

        // 2) Semua kandidat nominal.
        val allAmounts = lines.flatMap { line -> extractAmounts(line) }

        // 3) Total: kata kunci Indonesia pada struk; jika tidak ada, ambil nominal terbesar.
        val totalKeywords = listOf(
            "total bayar", "grand total", "total", "jumlah", "subtotal", "sub total"
        )
        var total: Long? = null
        outer@ for (keyword in totalKeywords) {
            for (line in lines) {
                val lower = line.lowercase()
                val idx = lower.indexOf(keyword)
                if (idx >= 0) {
                    val amounts = extractAmounts(line)
                    val found = amounts.lastOrNull()
                    if (found != null && (total == null || found > total)) {
                        total = found
                    }
                }
            }
            if (total != null) break@outer
        }
        if (total == null) total = allAmounts.maxOrNull()

        // 4) Tanggal: dd/mm/yyyy, dd-mm-yyyy, dd/mm/yy.
        val dateRegexes = listOf(
            Regex("(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})"),
            Regex("(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2})"),
        )
        var date: LocalDate? = null
        outer@ for (regex in dateRegexes) {
            for (line in lines) {
                val match = regex.find(line) ?: continue
                val (d, m, y) = match.destructured
                val year = if (y.length == 2) 2000 + y.toInt() else y.toInt()
                val parsed = runCatching {
                    LocalDate.of(year, m.toInt().coerceIn(1, 12), d.toInt().coerceIn(1, 31))
                }.getOrNull()
                if (parsed != null) {
                    date = parsed
                    break@outer
                }
            }
        }
        if (date == null) date = today

        return OcrDraft(
            merchant = merchant,
            total = total,
            date = date,
            candidateAmounts = allAmounts.distinct().sortedDescending(),
            rawText = rawText,
        )
    }

    private fun extractAmounts(line: String): List<Long> {
        return Regex("(?:Rp\\.?\\s*)?([1-9][0-9.,]{2,15})")
            .findAll(line)
            .mapNotNull { match ->
                val digits = match.groupValues[1].replace(".", "").replace(",", "")
                // abaikan yang terlihat seperti nomor telepon/tanggal murni
                if (digits.length < 3) null else digits.toLongOrNull()
            }
            .filter { it in 100..1_000_000_000L }
            .toList()
    }
}
