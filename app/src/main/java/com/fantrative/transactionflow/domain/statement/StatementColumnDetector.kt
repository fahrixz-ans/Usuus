package com.fantrative.transactionflow.domain.statement

/**
 * Deteksi kolom otomatis untuk dokumen tabel (CSV/XLSX) — addendum persyaratan C.
 *
 * Strategi dua lapis:
 * 1. KEYWORD HEADER: nama kolom dikenali dari kata kunci Indonesia + Inggris
 *    (tanggal, keterangan, nominal, debit, kredit, mutasi, dst.).
 * 2. SNIFFING DATA: bila header tidak ditemukan, tebak dari isi baris data
 *    (kolom yang isinya mirip tanggal → kolom tanggal, dst.).
 *
 * TIDAK mengasumsikan urutan atau nama kolom yang sama antar penyedia.
 * Bila hasil ragu, pemanggil menampilkan dialog PEMETAAN MANUAL.
 */
object StatementColumnDetector {

    private val DATE_KEYS = listOf(
        "tanggal", "tggl", "tgl", "date", "transaction date", "trans date", "trx date",
        "tanggal transaksi", "tanggal mutasi", "waktu transaksi", "value date", "posting date",
    )
    private val TIME_KEYS = listOf("waktu", "jam", "time", "pukul")
    private val DESC_KEYS = listOf(
        "keterangan", "deskripsi", "description", "uraian", "narrative", "naratif",
        "merchant", "nama", "detail", "details", "remark", "remarks", "transaksi",
        "deskripsi transaksi", "keterangan transaksi", "aktivitas",
    )
    private val AMOUNT_KEYS = listOf(
        "nominal", "jumlah", "nilai", "amount", "total", "trx amount", "nilai transaksi",
        "amount transaction", "jumlah transaksi", "besar", "bernilai",
    )
    private val DEBIT_KEYS = listOf("debit", "db", "dr", "keluar", "pengeluaran", "keluaran", "withdrawal", "debet")
    private val CREDIT_KEYS = listOf("kredit", "cr", "masuk", "pemasukan", "deposit", "setoran", "kredit masuk")
    private val TYPE_KEYS = listOf("jenis", "type", "mutasi", "arah", "tipe", "d/k", "dk")
    private val EXTERNAL_ID_KEYS = listOf("no", "no.", "nomor", "id", "id transaksi", "trx id", "transaction id", "no transaksi", "nomor transaksi", "id mutasi")
    private val REFERENCE_KEYS = listOf("ref", "ref.", "referensi", "reference", "no ref", "no. ref", "reference number", "no bukti", "nomor referensi", "no. referensi")
    private val CURRENCY_KEYS = listOf("mata uang", "currency", "curr", "mata uang (")

    /**
     * Deteksi pemetaan kolom dari baris header + contoh data.
     * @return [ColumnMapping] bila cukup yakin, null bila perlu pemetaan manual.
     */
    fun detect(
        headerRow: List<String>,
        sampleRows: List<List<String>>,
    ): ColumnMapping? {
        val header = headerRow.map { normalize(it) }
        val byIndex = header.withIndex()

        var date = firstIndex(byIndex, DATE_KEYS)
        var time = firstIndex(byIndex, TIME_KEYS)
        var description = firstIndex(byIndex, DESC_KEYS)
        var amount = firstIndex(byIndex, AMOUNT_KEYS)
        var debit = firstIndex(byIndex, DEBIT_KEYS)
        var credit = firstIndex(byIndex, CREDIT_KEYS)
        var type = firstIndex(byIndex, TYPE_KEYS)
        var externalId = firstIndex(byIndex, EXTERNAL_ID_KEYS)
        var reference = firstIndex(byIndex, REFERENCE_KEYS)
        var currency = firstIndex(byIndex, CURRENCY_KEYS)

        val headerFoundAny = listOf(date, time, description, amount, debit, credit, type).any { it >= 0 }

        // Lapis 2: sniffing data untuk kolom yang belum ketemu.
        val columns = header.size.coerceAtLeast(sampleRows.maxOfOrNull { it.size } ?: 0)
        if (columns == 0) return null
        val dateLikes = countDateLikePerColumn(sampleRows, columns)
        val amountLikes = countAmountLikePerColumn(sampleRows, columns)

        if (date < 0) date = dateLikes.withIndex().filter { it.value > 0 }.maxByOrNull { it.value }?.index ?: -1
        if (amount < 0 && debit < 0 && credit < 0) {
            val candidate = amountLikes.withIndex().filter { it.value > 0 && it.index != date }
                .maxByOrNull { it.value }?.index ?: -1
            if (candidate >= 0) amount = candidate
        }
        if (description < 0) {
            // Kolom teks terpanjang yang bukan tanggal/nominal.
            description = (0 until columns).firstOrNull { idx ->
                idx != date && idx != amount && idx != debit && idx != credit &&
                    sampleRows.any { row -> row.getOrNull(idx)?.isNotBlank() == true } &&
                    sampleRows.all { row -> !StatementDateParser.looksLikeDate(row.getOrNull(idx).orEmpty()) } &&
                    sampleRows.count { row -> StatementAmountParser.parseAbsolute(row.getOrNull(idx).orEmpty()) != null } < (sampleRows.size / 2)
            } ?: -1
        }

        val mapping = ColumnMapping(
            date = date, time = time, description = description, amount = amount,
            debit = debit, credit = credit, type = type, externalId = externalId,
            reference = reference, currency = currency,
        )

        if (!mapping.isMinimal()) return null
        // Validasi: kolom tidak boleh dipetakan ganda (kecuali type/externalId yang boleh kosong).
        val dup = mapping.usedColumns().groupBy { it }.any { it.value.size > 1 }
        if (dup) return null
        // Bila header tidak ditemukan sama sekali dan sniffing minim, minta pemetaan manual.
        if (!headerFoundAny && sampleRows.size < 3) return null
        return mapping
    }

    /** Dugaan nama kolom berikutnya untuk ditampilkan di dialog pemetaan manual. */
    fun suggestLabels(headerRow: List<String>): List<String> = headerRow.map { normalize(it) }

    private fun firstIndex(
        byIndex: Iterable<IndexedValue<String>>,
        keys: List<String>,
    ): Int = byIndex.firstOrNull { (_, cell) -> keys.any { key -> cell == key || cell.startsWith("$key ") || cell.endsWith(" $key") || cell == "$key:" } }?.index ?: -1

    private fun normalize(raw: String): String = raw.trim().lowercase()
        .replace(Regex("\\s+"), " ")
        .removeSuffix(":")
        .removePrefix("*")
        .trim()

    private fun countDateLikePerColumn(rows: List<List<String>>, columns: Int): IntArray {
        val counts = IntArray(columns)
        for (row in rows) {
            for (c in 0 until columns) {
                val v = row.getOrNull(c) ?: continue
                if (v.isNotBlank() && StatementDateParser.looksLikeDate(v)) counts[c]++
            }
        }
        return counts
    }

    private fun countAmountLikePerColumn(rows: List<List<String>>, columns: Int): IntArray {
        val counts = IntArray(columns)
        for (row in rows) {
            for (c in 0 until columns) {
                val v = row.getOrNull(c) ?: continue
                if (v.isNotBlank() && StatementAmountParser.parseAbsolute(v) != null) counts[c]++
            }
        }
        return counts
    }
}
