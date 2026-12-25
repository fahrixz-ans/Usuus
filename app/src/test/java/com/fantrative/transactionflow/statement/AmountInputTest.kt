package com.fantrative.transactionflow.statement

import com.fantrative.transactionflow.core.AmountInput
import com.fantrative.transactionflow.core.CurrencyUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Pengujian input nominal manual (addendum A): saringan digit, pemisah ribuan,
 * validasi (kosong/nol/negatif/overflow), dan jaminan nilai tampil = tersimpan.
 */
class AmountInputTest {

    @Test
    fun `saring masukan acak menjadi digit murni`() {
        assertEquals("150000", AmountInput.filter("150.000"))
        assertEquals("150000", AmountInput.filter("Rp 150.000"))
        assertEquals("150000", AmountInput.filter("-150.000"))
        assertEquals("150000", AmountInput.filter("1a5b0c0d0e0"))
        assertEquals("", AmountInput.filter("Rp"))
        assertEquals("", AmountInput.filter("abc"))
        // Paste dari internet dengan karakter aneh.
        assertEquals("12500", AmountInput.filter("\u00A012.500\u200B"))
    }

    @Test
    fun `nominal negatif mustahil masuk — minus tersaring`() {
        assertEquals(12500L, AmountInput.parse(AmountInput.filter("-12500")))
        // 15 digit maksimum — jauh dari batas Long.
        assertEquals("999999999999999", AmountInput.filter("9999999999999999"))
    }

    @Test
    fun `anti overflow — lebih dari 15 digit dipotong`() {
        val digits20 = "12345678901234567890"
        assertEquals(15, AmountInput.filter(digits20).length)
        assertNotNull(AmountInput.parse(AmountInput.filter(digits20)))
    }

    @Test
    fun `pemisah ribuan format Indonesia`() {
        assertEquals("", AmountInput.group(""))
        assertEquals("500", AmountInput.group("500"))
        assertEquals("12.500", AmountInput.group("12500"))
        assertEquals("1.234.567", AmountInput.group("1234567"))
    }

    @Test
    fun `nilai tampil sama dengan nilai tersimpan`() {
        // Simulasi ketik bertahap "150000" → field menampilkan "150.000" → tersimpan 150000.
        var field = ""
        "150000".forEach { ch ->
            field = AmountInput.group(AmountInput.filter(field + ch))
        }
        assertEquals("150.000", field)
        // Nilai yang disimpan berasal dari digit murni (bukan teks berformat):
        assertEquals(150000L, AmountInput.parse("150000"))
    }

    @Test
    fun `validasi kosong, nol, dan tidak valid`() {
        assertEquals("Nominal wajib diisi.", AmountInput.validate(""))
        assertEquals(
            "Nominal tidak valid — harus angka lebih dari 0.",
            AmountInput.validate("0"),
        )
        assertNull(AmountInput.parse("0"))
        assertNull(AmountInput.parse(""))
        assertNull(CurrencyUtils.parseAmount("0")) // nol ditolak untuk transaksi biasa
        assertNull(AmountInput.validate("12500"))
    }
}
