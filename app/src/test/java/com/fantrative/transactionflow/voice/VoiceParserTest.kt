package com.fantrative.transactionflow.voice

import com.fantrative.transactionflow.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Pengujian parser perintah suara Bahasa Indonesia (hasil selalu berupa draf). */
class VoiceParserTest {

    @Test
    fun `nominal ribu dari angka dan satuan`() {
        assertEquals(25_000L, VoiceParser.parseAmountText("makan siang 25 ribu"))
        assertEquals(50_000L, VoiceParser.parseAmountText("gojek 50rb"))
        assertEquals(5_000L, VoiceParser.parseAmountText("kopi 5k"))
        assertEquals(2_000_000L, VoiceParser.parseAmountText("terima 2 juta"))
        assertEquals(1_500_000L, VoiceParser.parseAmountText("gaji 1,5 juta"))
    }

    @Test
    fun `nominal berpemisah ribuan dibaca utuh`() {
        assertEquals(12_500L, VoiceParser.parseAmountText("belanja 12.500"))
    }

    @Test
    fun `jenis transaksi dikenali dari kata kerja`() {
        val income = VoiceParser.parse("terima gaji 5 juta")
        assertEquals(TransactionType.INCOME, income.type)
        assertEquals(5_000_000L, income.amount)

        val expense = VoiceParser.parse("beli kopi 25 ribu")
        assertEquals(TransactionType.EXPENSE, expense.type)
        assertEquals(25_000L, expense.amount)
    }

    @Test
    fun `tanggal relatif kemarin`() {
        val draft = VoiceParser.parse("bayar listrik 150 ribu kemarin")
        assertEquals(-1L, draft.dateOffsetDays)
    }

    @Test
    fun `nominal tidak ditemukan menghasilkan null`() {
        assertNull(VoiceParser.parseAmountText("sudah makan tadi pagi"))
        assertNotNull(VoiceParser.parse("beli kopi 25 ribu").name)
    }
}
