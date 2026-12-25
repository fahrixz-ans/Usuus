package com.fantrative.transactionflow.data.statement

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.fantrative.transactionflow.domain.statement.StatementImportException
import com.fantrative.transactionflow.ocr.ReceiptOcrAnalyzer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sumber OCR untuk e-statement hasil pindaian/foto (addendum persyaratan B.4/B.5).
 *
 * Dua jalur masuk:
 * - IMAGE (foto dokumen): decode bitmap (dibatasi sisi terpanjang 2000px).
 * - PDF_SCAN (PDF tanpa lapisan teks): render tiap halaman via [PdfRenderer]
 *   bawaan Android → bitmap → ML Kit Text Recognition.
 *
 * Semua proses LOKAL di perangkat — tidak ada unggahan ke layanan pihak ketiga.
 */
@Singleton
class OcrStatementSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ocrAnalyzer: ReceiptOcrAnalyzer,
) {
    /** Batas sisi terpanjang bitmap yang dirender/didecode (menjaga memori). */
    private val maxDimension = 2000

    /** Maksimum halaman PDF yang di-OCR (waktu & baterai). */
    private val maxPages = 10

    /**
     * Jalankan OCR pada berkas (foto atau PDF pindaian) dan kembalikan
     * baris teks gabungan seluruh halaman.
     */
    suspend fun recognize(tempFile: File, isPdf: Boolean): List<String> =
        withContext(Dispatchers.IO) {
            if (isPdf) {
                ocrPdf(tempFile)
            } else {
                val bitmap = decodeScaled(tempFile)
                    ?: throw StatementImportException(
                        "Gambar tidak dapat dibaca — berkas mungkin rusak.",
                    )
                try {
                    ocrAnalyzer.recognize(bitmap).lines()
                } finally {
                    bitmap.recycle()
                }
            }
        }

    private suspend fun ocrPdf(file: File): List<String> {
        val result = mutableListOf<String>()
        try {
            ParcelFileDescriptor.open(
                file,
                ParcelFileDescriptor.MODE_READ_ONLY,
            ).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val pageCount = minOf(renderer.pageCount, maxPages)
                    for (i in 0 until pageCount) {
                        renderer.openPage(i).use { page ->
                            val scale = maxDimension.toFloat() /
                                maxOf(page.width, page.height).coerceAtLeast(1)
                            val w = (page.width * scale).toInt().coerceAtLeast(1)
                            val h = (page.height * scale).toInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            try {
                                result += ocrAnalyzer.recognize(bitmap).lines()
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }
        } catch (e: StatementImportException) {
            throw e
        } catch (e: Exception) {
            throw StatementImportException(
                "PDF pindaian tidak dapat dirender — berkas mungkin rusak.",
            )
        }
        if (result.isEmpty()) {
            throw StatementImportException(
                "OCR tidak berhasil membaca teks dari pindaian. " +
                    "Coba foto dengan pencahayaan lebih baik atau resolusi lebih tinggi.",
            )
        }
        return result
    }

    private fun decodeScaled(file: File): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > maxDimension) {
                sampleSize *= 2
            }
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sampleSize },
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Salin berkas dari URI penyimpanan ke berkas sementara internal (dihapus setelah proses). */
    fun copyToTemp(uri: android.net.Uri, fileName: String): File {
        val temp = File(context.cacheDir, "import_${System.currentTimeMillis()}_$fileName")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            } ?: throw StatementImportException("Berkas tidak dapat dibuka.")
        } catch (e: StatementImportException) {
            temp.delete()
            throw e
        } catch (e: Exception) {
            temp.delete()
            throw StatementImportException("Gagal membaca berkas dari penyimpanan.")
        }
        return temp
    }
}
