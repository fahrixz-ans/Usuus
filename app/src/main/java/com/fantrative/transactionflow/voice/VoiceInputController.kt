package com.fantrative.transactionflow.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Hasil parsing perintah suara — SELALU draf untuk dikonfirmasi pengguna. */
data class VoiceDraft(
    val type: com.fantrative.transactionflow.domain.model.TransactionType? = null,
    val amount: Long? = null,
    val name: String = "",
    val dateOffsetDays: Long = 0,
)

/**
 * Pengendali input suara memakai SpeechRecognizer bawaan Android
 * (bahasa Indonesia). Hasil mentah diteruskan ke [VoiceParser] dan
 * TIDAK PERNAH langsung disimpan tanpa konfirmasi.
 */
@Singleton
class VoiceInputController @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    /** Mulai mendengarkan satu perintah. */
    fun startListening(
        onPartial: (String) -> Unit = {},
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
    ): SpeechRecognizer {
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                if (text.isNotBlank()) onPartial(text)
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                if (text.isNotBlank()) onResult(text) else onError("Tidak ada ucapan terdeteksi.")
            }

            override fun onError(error: Int) {
                onError(
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "Ucapan tidak dikenali. Coba lagi."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Waktu habis. Coba lagi."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "Izin mikrofon belum diberikan."
                        else -> "Input suara gagal. Coba lagi."
                    }
                )
            }
        })
        recognizer.startListening(intent)
        return recognizer
    }
}

/**
 * Parser ucapan Indonesia menjadi draf transaksi.
 * Contoh: "beli kopi lima puluh ribu", "makan siang 25 ribu",
 * "terima gaji 5 juta kemarin".
 */
object VoiceParser {

    private val INCOME_WORDS = listOf("terima", "gaji", "masuk", "bonus", "untung", "dapat")
    private val EXPENSE_WORDS = listOf(
        "beli", "bayar", "keluar", "makan", "belanja", "ngopi", "kopi",
        "bensin", "pulsa", "ojol", "gojek", "grab", "transfer", "bayarkan",
    )
    private val DATE_WORDS = mapOf(
        "kemarin" to -1L, "kemaren" to -1L,
        "hari ini" to 0L,
        "lusa" to 2L,
    )

    private val NUM_WORDS = mapOf(
        "nol" to 0L, "satu" to 1L, "dua" to 2L, "tiga" to 3L, "empat" to 4L,
        "lima" to 5L, "enam" to 6L, "tujuh" to 7L, "delapan" to 8L, "sembilan" to 9L,
        "sepuluh" to 10L, "sebelas" to 11L, "seratus" to 100L, "seribu" to 1_000L,
    )

    fun parse(raw: String, categories: List<String> = emptyList()): VoiceDraft {
        val text = raw.trim().lowercase()

        // 1) Nominal: angka eksplisit dengan satuan.
        var amount = parseAmountText(text)

        // 2) Tanggal relatif.
        val dateOffset = DATE_WORDS.entries.firstOrNull { text.contains(it.key) }?.value ?: 0L

        // 3) Jenis transaksi.
        val type = when {
            INCOME_WORDS.any { text.contains(it) } ->
                com.fantrative.transactionflow.domain.model.TransactionType.INCOME
            EXPENSE_WORDS.any { text.contains(it) } ->
                com.fantrative.transactionflow.domain.model.TransactionType.EXPENSE
            else -> null
        }

        // 4) Nama: kata sebelum nominal / kata kunci.
        var name = ""
        val keywordMatch = (INCOME_WORDS + EXPENSE_WORDS).firstOrNull { text.contains(it) }
        if (keywordMatch != null) {
            val idx = text.indexOf(keywordMatch)
            name = text.substring(idx)
                .replace(Regex("(\\d+([.,]\\d+)*)(\\s*(ribu|rb|k|juta|jt))?"), "")
                .trim()
                .take(40)
        } else if (amount != null) {
            val before = text.substringBefore(text.first { it.isDigit() })
            name = before.trim().take(40)
        }

        // 5) Kategori (bila disediakan).
        val matchedCategory = categories.firstOrNull { text.contains(it.lowercase()) }
        if (matchedCategory != null && name.length > matchedCategory.length + 1) {
            name = matchedCategory
        }

        return VoiceDraft(
            type = type,
            amount = amount,
            name = name.replace(Regex("\\s{2,}"), " "),
            dateOffsetDays = dateOffset,
        )
    }

    /** "25 ribu" -> 25000 ; "1,5 juta" -> 1500000 ; "25.000" -> 25000 ; "50k" -> 50000. */
    fun parseAmountText(text: String): Long? {
        // a) angka + satuan (koma = desimal Indonesia)
        Regex("([1-9][0-9.,]*)\\s*(ribu|rb|k)\\b").find(text)?.let {
            val raw = it.groupValues[1].replace(".", "").replace(",", ".")
            raw.toDoubleOrNull()?.let { base -> return (base * 1_000).toLong() }
        }
        Regex("([1-9][0-9.,]*)\\s*(juta|jt)\\b").find(text)?.let {
            val raw = it.groupValues[1].replace(".", "").replace(",", ".")
            raw.toDoubleOrNull()?.let { base -> return (base * 1_000_000).toLong() }
        }
        // b) angka berpemisah ribuan
        Regex("\\b([1-9][0-9]{1,3}([.,][0-9]{3})+)\\b").find(text)?.let {
            return it.groupValues[1].replace(".", "").replace(",", "").toLongOrNull()
        }
        // c) angka polos minimal 3 digit
        Regex("\\b([1-9][0-9]{2,9})\\b").find(text)?.let {
            return it.groupValues[1].toLongOrNull()
        }
        return null
    }
}
