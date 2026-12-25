package com.fantrative.transactionflow.data.statement

import com.fantrative.transactionflow.domain.statement.StatementFileType
import com.fantrative.transactionflow.domain.statement.StatementImportException

/**
 * Validasi & deteksi format berkas e-statement — addendum persyaratan C & H.
 *
 * Urutan pemeriksaan sesuai persyaratan:
 * 1. Ekstensi berkas.
 * 2. MIME type (bila tersedia dari pemilih berkas).
 * 3. Ukuran berkas (batas dapat dikonfigurasi, default 20 MB).
 * 4. Magic bytes / struktur (PK untuk zip-xlsx, %PDF untuk PDF, dsb.).
 */
object StatementFileValidator {

    /** Batas ukuran berkas default: 20 MB. Bisa dikonfigurasi pemanggil. */
    const val DEFAULT_MAX_BYTES: Long = 20L * 1024 * 1024

    private val ALLOWED_EXTENSIONS = setOf("csv", "xlsx", "pdf", "png", "jpg", "jpeg", "webp")

    data class ValidatedFile(
        val fileName: String,
        val sizeBytes: Long,
        val fileType: StatementFileType,
        val mimeType: String,
    )

    /**
     * Validasi berkas: ekstensi + MIME + ukuran + magic bytes dari isi.
     * @throws StatementImportException dengan pesan berbahasa Indonesia yang
     * jelas untuk ditampilkan ke pengguna.
     */
    fun validate(
        fileName: String,
        mimeType: String?,
        sizeBytes: Long,
        headerBytes: ByteArray,
        maxBytes: Long = DEFAULT_MAX_BYTES,
    ): ValidatedFile {
        val ext = extensionOf(fileName)

        // 1. Ekstensi.
        if (ext !in ALLOWED_EXTENSIONS) {
            throw StatementImportException(
                "Jenis berkas .$ext belum didukung. Gunakan CSV, XLSX, PDF, atau foto (JPG/PNG).",
            )
        }

        // 3. Ukuran.
        if (sizeBytes <= 0) {
            throw StatementImportException("Berkas kosong atau tidak terbaca.")
        }
        if (sizeBytes > maxBytes) {
            val maxMb = maxBytes / (1024.0 * 1024.0)
            throw StatementImportException(
                "Ukuran berkas ${"%.1f".format(sizeBytes / (1024.0 * 1024.0))} MB " +
                    "melebihi batas ${"%.0f".format(maxMb)} MB.",
            )
        }

        // 4. Struktur (magic bytes).
        val type = when {
            ext == "pdf" -> {
                requireMagic(headerBytes, "%PDF", "Berkas PDF tampak rusak (penanda %PDF tidak ditemukan).")
                StatementFileType.PDF_DIGITAL // digital vs scan diputuskan setelah ekstraksi teks
            }
            ext == "xlsx" -> {
                requireMagic(headerBytes, "PK", "Berkas XLSX tampak rusak (bukan arsip zip yang valid).")
                StatementFileType.XLSX
            }
            ext == "csv" -> {
                // CSV = teks; pastikan tidak mengandung byte biner PDF/zip.
                if (startsWith(headerBytes, "%PDF") || startsWith(headerBytes, "PK")) {
                    throw StatementImportException(
                        "Berkas ber-ekstensi CSV ternyata berisi PDF/zip — " +
                            "ganti nama berkas sesuai isi sebenarnya.",
                    )
                }
                StatementFileType.CSV
            }
            else -> {
                // Foto: pastikan bukan berkas palsu.
                val isJpg = headerBytes.size >= 3 &&
                    (headerBytes[0].toInt() and 0xFF) == 0xFF &&
                    (headerBytes[1].toInt() and 0xFF) == 0xD8
                val isPng = headerBytes.size >= 4 &&
                    (headerBytes[0].toInt() and 0xFF) == 0x89 && headerBytes[1] == 0x50.toByte()
                val isWebp = headerBytes.size >= 12 && headerBytes.copyOfRange(0, 4)
                    .contentEquals("RIFF".toByteArray()) &&
                    headerBytes.copyOfRange(8, 12).contentEquals("WEBP".toByteArray())
                if (!isJpg && !isPng && !isWebp) {
                    throw StatementImportException(
                        "Berkas gambar tidak dikenali — gunakan JPG/PNG hasil foto dokumen.",
                    )
                }
                StatementFileType.IMAGE
            }
        }

        // 2. MIME (informasi lintas-cek, tidak fatal bila SAF melaporkan generik).
        val mime = mimeType.orEmpty()
        if (mime.isNotBlank() && !mime.contains("*") && mime != "application/octet-stream") {
            val expected = when (type) {
                StatementFileType.CSV -> listOf("csv", "text/")
                StatementFileType.XLSX -> listOf("spreadsheet", "excel", "octet-stream")
                StatementFileType.PDF_DIGITAL, StatementFileType.PDF_SCAN -> listOf("pdf")
                StatementFileType.IMAGE -> listOf("image/")
            }
            if (expected.none { mime.contains(it) }) {
                throw StatementImportException(
                    "Jenis MIME ($mime) tidak cocok dengan ekstensi .$ext — berkas mungkin diganti nama.",
                )
            }
        }

        return ValidatedFile(fileName, sizeBytes, type, mime)
    }

    fun extensionOf(fileName: String): String =
        fileName.substringAfterLast('.', "").lowercase().take(8)

    private fun requireMagic(bytes: ByteArray, magic: String, message: String) {
        if (!startsWith(bytes, magic)) throw StatementImportException(message)
    }

    private fun startsWith(bytes: ByteArray, prefix: String): Boolean {
        val p = prefix.toByteArray(Charsets.US_ASCII)
        if (bytes.size < p.size) return false
        return bytes.copyOfRange(0, p.size).contentEquals(p)
    }
}

/**
 * Deteksi kemungkinan PENYEDIA keuangan dari pola teks dokumen.
 * PENTING (persyaratan I): hasil ini HANYA label informasi "kemungkinan
 * penyedia" — TIDAK pernah diklaim sebagai dukungan resmi; parsing tetap
 * memakai jalur generik + pemetaan manual.
 */
object ProviderHintDetector {

    private val PROVIDERS = listOf(
        "bca", "bank bca", "mandiri", "bank mandiri", "bni", "bank bni",
        "bri", "bank bri", "btn", "bank btn", "cimb", "cimb niaga",
        "danamon", "permata", "panin", "maybank", "ocbc", "ocbc nisp",
        "bsi", "bank syariah indonesia", "megatron", "bank jago", "jago",
        "jenius", "seabank", "sea bank", "blu", "bluby", "gopay", "go pay",
        "ovo", "dana", "shopeepay", "shopee pay", "linkaja", "link aja",
        "isaku", "sakuku", "brimo", "brizzi", "alfamart", "indomaret",
    )

    /** Cari nama penyedia yang muncul di teks header/dokumen. */
    fun detect(textSample: String): String {
        val lower = textSample.lowercase()
        // Provider spesifik lebih dulu (makin panjang makin spesifik).
        return PROVIDERS
            .sortedByDescending { it.length }
            .firstOrNull { lower.contains(it) }
            ?.replaceFirstChar { it.uppercase() }
            .orEmpty()
    }
}
