package com.fantrative.transactionflow.data.export

import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import javax.inject.Inject
import javax.inject.Singleton

/** Ekspor CSV (pemisah ";" ramah Excel Indonesia). */
@Singleton
class CsvExporter @Inject constructor() {

    fun transactionsCsv(transactions: List<Transaction>): String {
        val sb = StringBuilder()
        sb.appendLine(
            "Tanggal;Waktu;Jenis;Nama;Kategori;Akun;Nominal;Catatan;Tag;Sumber"
        )
        for (tx in transactions) {
            sb.appendLine(
                listOf(
                    tx.date.toString(),
                    DateUtils.formatTime(tx.time),
                    typeLabel(tx.type),
                    tx.name.ifBlank { "-" },
                    tx.categoryName.ifBlank { "-" },
                    tx.accountName.ifBlank { "-" },
                    tx.amount.toString(),
                    tx.note.ifBlank { "-" },
                    tx.tags.joinToString(","),
                    tx.source.name,
                ).joinToString(";") { escape(it) }
            )
        }
        return sb.toString()
    }

    private fun escape(value: String): String =
        value.replace(';', ',').replace('\n', ' ').replace('\r', ' ')

    private fun typeLabel(type: TransactionType): String = when (type) {
        TransactionType.INCOME -> "Pemasukan"
        TransactionType.EXPENSE -> "Pengeluaran"
        TransactionType.TRANSFER -> "Transfer"
    }
}
