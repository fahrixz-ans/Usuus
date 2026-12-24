package com.fantrative.transactionflow.data.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.domain.engine.BalanceEngine
import com.fantrative.transactionflow.domain.model.PeriodType
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ekspor laporan PDF (tabel transaksi + ringkasan) memakai PdfDocument bawaan
 * Android, tanpa library tambahan.
 */
@Singleton
class PdfExporter @Inject constructor() {

    /** Menghasilkan dokumen PDF laporan. */
    fun buildReportPdf(
        title: String,
        periodLabel: String,
        transactions: List<Transaction>,
        generatedAt: LocalDate = LocalDate.now(),
    ): PdfDocument {
        val document = PdfDocument()
        val pageWidth = 595 // A4 72dpi
        val pageHeight = 842
        val margin = 36f
        val contentWidth = pageWidth - 2 * margin

        val (income, expense) = BalanceEngine.incomeExpenseTotals(transactions)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(35, 42, 88)
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(96, 101, 133)
            textSize = 11f
        }
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(40, 44, 62)
            textSize = 10f
        }
        val incomePaint = Paint(textPaint).apply { color = Color.rgb(5, 150, 105) }
        val expensePaint = Paint(textPaint).apply { color = Color.rgb(220, 38, 38) }
        val headerBgPaint = Paint().apply { color = Color.rgb(79, 70, 229) }
        val rowBgPaint = Paint().apply { color = Color.rgb(240, 241, 250) }

        var pageNumber = 1
        var page = document.startPage(
            PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        )
        var canvas: Canvas = page.canvas
        var y = margin

        fun newPage() {
            document.finishPage(page)
            pageNumber++
            page = document.startPage(
                PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            )
            canvas = page.canvas
            y = margin
        }

        // Judul.
        canvas.drawText(title, margin, y + 8, titlePaint)
        y += 20f
        canvas.drawText("Periode: $periodLabel", margin, y + 8, subPaint)
        y += 16f
        canvas.drawText(
            "Pemasukan: ${CurrencyUtils.formatRupiah(income)}   " +
                "Pengeluaran: ${CurrencyUtils.formatRupiah(expense)}   " +
                "Selisih: ${CurrencyUtils.formatRupiah(income - expense)}",
            margin, y + 8, subPaint
        )
        y += 26f

        val columns = listOf(
            "Tanggal" to 78f,
            "Jenis" to 72f,
            "Nama" to 150f,
            "Kategori" to 110f,
            "Akun" to 90f,
            "Nominal" to contentWidth - 500f,
        )
        val rowHeight = 18f
        val headerHeight = 20f

        fun drawHeader() {
            var x = margin
            canvas.drawRect(margin, y, margin + contentWidth, y + headerHeight, headerBgPaint)
            for ((label, width) in columns) {
                canvas.drawText(label, x + 4f, y + 14f, headerPaint)
                x += width
            }
            y += headerHeight
        }

        drawHeader()

        val sorted = transactions.sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.time })
        for (tx in sorted) {
            if (y + rowHeight > pageHeight - margin) {
                newPage()
                drawHeader()
            }
            if (pageNumber % 2 == 0 && sorted.indexOf(tx) % 2 == 0) {
                // baris selang-seling halus untuk keterbacaan
                canvas.drawRect(margin, y, margin + contentWidth, y + rowHeight, rowBgPaint)
            }
            var x = margin
            val values = listOf(
                tx.date.toString(),
                typeLabel(tx.type),
                tx.name.ifBlank { "-" },
                tx.categoryName.ifBlank { "-" },
                tx.accountName.ifBlank { "-" },
                CurrencyUtils.formatRupiah(tx.amount),
            )
            val cellPaint = when (tx.type) {
                TransactionType.INCOME -> incomePaint
                TransactionType.EXPENSE -> expensePaint
                TransactionType.TRANSFER -> textPaint
            }
            values.forEachIndexed { index, value ->
                val width = columns[index].second
                val text = ellipsize(value, width / 5.6f)
                canvas.drawText(text, x + 4f, y + 13f, if (index == 5) cellPaint else textPaint)
                x += width
            }
            y += rowHeight
        }

        // Footer.
        if (y + 20 > pageHeight - margin) newPage()
        y += 12f
        canvas.drawText(
            "Dibuat ${DateUtils.formatForDisplay(generatedAt)} • Transaction Flow",
            margin, pageHeight - margin + 4, subPaint
        )
        document.finishPage(page)
        return document
    }

    private fun typeLabel(type: TransactionType): String = when (type) {
        TransactionType.INCOME -> "Masuk"
        TransactionType.EXPENSE -> "Keluar"
        TransactionType.TRANSFER -> "Transfer"
    }

    private fun ellipsize(value: String, maxChars: Float): String {
        val max = maxChars.toInt().coerceAtLeast(3)
        return if (value.length <= max) value else value.take(max - 1) + "…"
    }
}
