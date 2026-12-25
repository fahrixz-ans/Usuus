package com.fantrative.transactionflow.domain.statement

import java.time.LocalDate
import java.time.LocalTime

/**
 * Parser baris TEKS bebas — dipakai hasil ekstraksi PDF digital & OCR
 * (addendum persyaratan B.3/B.4/B.5 dan C).
 *
 * Strategi per baris:
 * 1. Cari TOKEN tanggal (format mana pun yang dikenal [StatementDateParser])
 *    BESERTA teks asalnya, lalu BUANG token itu dari baris sebelum mencari
 *    nominal — supaya tahun "2026" pada tanggal tidak salah dianggap nominal.
 * 2. Cari token nominal (angka berformat uang). Nominal utama = kandidat
 *    paling KANAN pada baris sisa.
 * 3. Cari kata arah: DB/DR/Debit/Keluar vs CR/Kredit/Masuk.
 * 4. Sisa teks = deskripsi.
 * 5. Baris tanpa tanggal & nominal (tapi ada teks) dianggap LANJUTAN deskripsi
 *    baris sebelumnya.
 *
 * Batas jujur: dokumen hasil scan yang miring/blur akan banyak gagal dikenali —
 * baris gagal ditandai NEEDS_ATTENTION/FAILED, tidak disembunyikan.
 */
object StatementLineParser {

    private val AMOUNT_TOKEN = Regex("""[-(]?\s*(?:Rp\.?\s*|IDR\s*)?\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{2})?\)?-?""")
    private val AMOUNT_PLAIN = Regex("""[-(]?\s*(?:Rp\.?\s*|IDR\s*)?\d{4,}(?:[.,]\d{2})?\)?-?""")

    private val OUT_WORDS = listOf("db", "dr", "debit", "debet", "keluar", "out", "withdrawal")
    private val IN_WORDS = listOf("cr", "credit", "kredit", "masuk", "in ", " deposit", "setoran")

    /**
     * @param lines baris teks hasil ekstraksi PDF/OCR (sudah dibersihkan).
     */
    fun parse(
        lines: List<String>,
        fileName: String = "",
        providerHint: String = "",
    ): List<ImportedStatementRow> {
        val rows = mutableListOf<ImportedStatementRow>()

        lines.forEachIndexed { idx, rawLine ->
            val line = rawLine.replace("\u00A0", " ").trim()
            if (line.isEmpty()) return@forEachIndexed

            val lower = " " + line.lowercase() + " "
            val dateHit = findDateToken(line)
            val date: LocalDate? = dateHit?.second
            val time: LocalTime? = extractTime(line)
            val lineWithoutDate = if (dateHit != null) {
                line.replace(dateHit.first, " ")
            } else {
                line
            }
            val amounts = extractAmounts(lineWithoutDate)

            if (date != null && amounts.isNotEmpty()) {
                // Nominal utama: kandidat terakhir (paling kanan) pada baris sisa.
                val signed = amounts.last()
                val amount = kotlin.math.abs(signed)
                var direction = if (signed < 0) StatementDirection.OUT else StatementDirection.UNKNOWN

                // Kata arah menang atas tanda (pencocokan per kata, bukan substring
                // acak — "bulanan" tidak boleh terdeteksi sebagai "in").
                when {
                    OUT_WORDS.any { lower.contains(it) } -> direction = StatementDirection.OUT
                    IN_WORDS.any { lower.contains(it) } -> direction = StatementDirection.IN
                }
                if (amount <= 0L) return@forEachIndexed

                // Deskripsi: buang tanggal, waktu, dan nominal dari baris.
                var desc = lineWithoutDate
                if (time != null) desc = desc.replace(time.toString(), " ")
                for (token in amounts.map { it.toString() }) {
                    desc = desc.replace(token, " ")
                }
                desc = desc.replace(Regex("Rp\\.?\\s*|IDR\\s*", RegexOption.IGNORE_CASE), " ")
                    .replace(Regex("[-|]{1,2}"), " ")
                    .replace(Regex("\\s{2,}"), " ")
                    .replace(Regex("^[^A-Za-z0-9]+|[^A-Za-z0-9]+$"), "")
                    .trim()

                rows += ImportedStatementRow(
                    date = date,
                    time = time,
                    description = desc.take(120),
                    amount = amount,
                    direction = direction,
                    currency = "IDR",
                    status = if (direction == StatementDirection.UNKNOWN) {
                        RowParseStatus.NEEDS_ATTENTION
                    } else {
                        RowParseStatus.OK
                    },
                    statusReason = if (direction == StatementDirection.UNKNOWN) {
                        "Arah masuk/keluar tidak terdeteksi — pilih manual."
                    } else {
                        ""
                    },
                    sourceRowIndex = idx,
                )
                return@forEachIndexed
            }

            // Baris lanjutan: bukan tanggal/nominal → gabungkan ke deskripsi terakhir.
            if (line.length >= 3 && rows.isNotEmpty()) {
                val last = rows.last()
                if (last.description.length < 120) {
                    rows[rows.size - 1] = last.copy(
                        description = (last.description + " " + line).trim().take(120),
                    )
                }
            }
        }
        return rows
    }

    /** Token tanggal yang dikenali + hasil parse-nya (null bila tak ada). */
    private fun findDateToken(line: String): Pair<String, LocalDate>? {
        val tokens = line.split(Regex("[\\s|]+"))
        for (token in tokens) {
            val d = StatementDateParser.parseDate(token)
            if (d != null) return Pair(token, d)
        }
        // Tanggal nama bulan bisa terpecah > 1 token: coba gabungan berurutan.
        val parts = tokens.filter { it.isNotBlank() }
        for (i in parts.indices) {
            for (len in listOf(3, 2)) {
                if (i + len <= parts.size) {
                    val joined = parts.subList(i, i + len).joinToString(" ")
                    StatementDateParser.parseDate(joined)?.let { return Pair(joined, it) }
                }
            }
        }
        return null
    }

    private fun extractTime(line: String): LocalTime? {
        val tokens = line.split(Regex("[\\s|]+"))
        for (token in tokens) {
            StatementDateParser.parseTime(token)?.let { return it }
        }
        return null
    }

    private fun extractAmounts(line: String): List<Long> {
        val result = LinkedHashSet<Long>()
        AMOUNT_TOKEN.findAll(line).forEach { m -> StatementAmountParser.parseSigned(m.value)?.let(result::add) }
        AMOUNT_PLAIN.findAll(line).forEach { m -> StatementAmountParser.parseSigned(m.value)?.let(result::add) }
        return result.toList()
    }
}
