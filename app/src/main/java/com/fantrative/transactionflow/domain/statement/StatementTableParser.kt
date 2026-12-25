package com.fantrative.transactionflow.domain.statement

import java.time.LocalDate
import java.time.LocalTime

/**
 * Pengubah baris tabel mentah → [ImportedStatementRow] memakai [ColumnMapping]
 * (addendum persyaratan D & E).
 *
 * Menangani:
 * - Kolom nominal tunggal (bertanda minus) ATAU pasangan kolom debit/kredit.
 * - Kolom jenis mutasi (CR/DB, Kredit/Debit, Masuk/Keluar, +/-).
 * - Serial tanggal Excel (kolom XLSX bertipe angka — deteksi lewat teks "45837.0"
 *   atau Double murni).
 * - Baris gagal → status FAILED dengan alasan, TETAP ditampilkan di pratinjau.
 */
object StatementTableParser {

    private val OUT_WORDS = setOf(
        "db", "dr", "debit", "debet", "keluar", "pengeluaran", "out", "-", "d", "k", "expense", "belanja",
    )
    private val IN_WORDS = setOf(
        "cr", "credit", "kredit", "masuk", "pemasukan", "in", "+", "income", "setoran", "deposit",
    )

    /**
     * @param rows baris data mentah (tanpa header) — tiap baris = daftar sel teks.
     * @param dateSerialColumns indeks kolom yang datanya adalah serial Excel (bukan teks tanggal).
     */
    fun parse(
        rows: List<List<String>>,
        mapping: ColumnMapping,
        dateSerialColumns: Set<Int> = emptySet(),
    ): List<ImportedStatementRow> {
        return rows.mapIndexedNotNull { rowIdx, row ->
            val cell = { idx: Int -> row.getOrNull(idx)?.trim().orEmpty() }

            // ---- tanggal (teks ATAU serial Excel) ----
            var date: LocalDate? = null
            var time: LocalTime? = null
            if (mapping.date >= 0) {
                if (mapping.date in dateSerialColumns) {
                    val serial = cell(mapping.date).toDoubleOrNull()
                    if (serial != null) {
                        date = StatementDateParser.fromExcelSerial(serial)
                        // Kolom serial bisa mengandung pecahan waktu.
                        if (date != null && mapping.time < 0) {
                            val fraction = serial - serial.toLong()
                            if (fraction > 0.0) {
                                val minutes = (fraction * 24 * 60).toInt()
                                if (minutes in 1..1439) {
                                    time = LocalTime.of(minutes / 60, minutes % 60)
                                }
                            }
                        }
                    }
                } else {
                    val raw = cell(mapping.date)
                    val dt = StatementDateParser.parseDateTime(raw)
                    if (dt != null) {
                        date = dt.toLocalDate()
                        time = dt.toLocalTime().takeIf { it != LocalTime.MIDNIGHT }
                    } else {
                        date = StatementDateParser.parseDate(raw)
                    }
                }
                if (time == null && mapping.time >= 0) {
                    time = StatementDateParser.parseTime(cell(mapping.time))
                }
            }

            // ---- nominal: tunggal ATAU debit/kredit ----
            var amount: Long? = null
            var direction = StatementDirection.UNKNOWN
            if (mapping.amount >= 0) {
                val raw = cell(mapping.amount)
                val signed = StatementAmountParser.parseSigned(raw)
                if (signed != null) {
                    amount = kotlin.math.abs(signed)
                    direction = if (signed < 0) StatementDirection.OUT else StatementDirection.IN
                }
            } else if (mapping.debit >= 0 || mapping.credit >= 0) {
                val debitVal = if (mapping.debit >= 0) {
                    StatementAmountParser.parseSigned(cell(mapping.debit))
                } else null
                val creditVal = if (mapping.credit >= 0) {
                    StatementAmountParser.parseSigned(cell(mapping.credit))
                } else null
                when {
                    debitVal != null && debitVal != 0L -> {
                        amount = kotlin.math.abs(debitVal)
                        direction = StatementDirection.OUT
                    }
                    creditVal != null && creditVal != 0L -> {
                        amount = kotlin.math.abs(creditVal)
                        direction = StatementDirection.IN
                    }
                }
            }

            // ---- kolom jenis mutasi (menang atas tanda nominal) ----
            if (mapping.type >= 0) {
                val typeText = cell(mapping.type).lowercase()
                when {
                    typeText in OUT_WORDS -> direction = StatementDirection.OUT
                    typeText in IN_WORDS -> direction = StatementDirection.IN
                    typeText.isNotBlank() && direction == StatementDirection.UNKNOWN ->
                        direction = StatementDirection.UNKNOWN
                }
            }

            val description = if (mapping.description >= 0) cell(mapping.description) else ""
            val externalId = if (mapping.externalId >= 0) cell(mapping.externalId) else ""
            val reference = if (mapping.reference >= 0) cell(mapping.reference) else ""
            val currency = if (mapping.currency >= 0) {
                cell(mapping.currency).ifBlank { "IDR" }
            } else "IDR"

            // ---- status baris ----
            val blank = (date == null) && (amount == null) && description.isBlank()
            if (blank) return@mapIndexedNotNull null // baris benar-benar kosong: lewati

            val (status, reason) = when {
                date != null && amount != null && amount > 0 && direction != StatementDirection.UNKNOWN ->
                    RowParseStatus.OK to ""

                date == null && amount != null && amount > 0 ->
                    RowParseStatus.NEEDS_ATTENTION to "Tanggal tidak terbaca — atur manual sebelum impor."

                date != null && (amount == null || amount <= 0L) ->
                    RowParseStatus.NEEDS_ATTENTION to "Nominal tidak terbaca — atur manual sebelum impor."

                date != null && amount != null && amount > 0 && direction == StatementDirection.UNKNOWN ->
                    RowParseStatus.NEEDS_ATTENTION to "Jenis (masuk/keluar) tidak diketahui — pilih manual."

                else -> RowParseStatus.FAILED to "Tanggal & nominal tidak terbaca."
            }

            ImportedStatementRow(
                date = date,
                time = time,
                description = description.trim(),
                amount = amount?.takeIf { it > 0 },
                direction = direction,
                externalId = externalId.trim(),
                referenceNumber = reference.trim(),
                currency = currency,
                status = status,
                statusReason = reason,
                sourceRowIndex = rowIdx,
            )
        }
    }
}
