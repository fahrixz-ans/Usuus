package com.fantrative.transactionflow.data.backup

import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Bill
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.Debt
import com.fantrative.transactionflow.domain.model.Receivable
import com.fantrative.transactionflow.domain.model.SavingsContribution
import com.fantrative.transactionflow.domain.model.SavingsGoal
import com.fantrative.transactionflow.domain.model.Subscription
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.UserProfile
import com.fantrative.transactionflow.domain.model.RecurringTransaction
import com.fantrative.transactionflow.domain.model.Budget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

/**
 * Pengujian integritas backup: checksum terverifikasi, berkas yang diubah
 * ditolak, dan pemeriksaan relasi antar data bekerja.
 */
class BackupCodecTest {

    private val codec = BackupCodec()
    private val sha256: (String) -> String = { text ->
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    private fun samplePayload(): com.fantrative.transactionflow.data.backup.BuiltBackup {
        return codec.buildPayload(
            profile = UserProfile(uid = "u1", displayName = "Budi", email = "budi@x.id"),
            accounts = listOf(Account(id = "a1", ownerId = "u1", name = "Saldo")),
            categories = listOf(
                Category(id = "c1", ownerId = "u1", name = "Makanan"),
            ),
            transactions = listOf(
                Transaction(
                    id = "t1", ownerId = "u1", amount = 50_000,
                    accountId = "a1", accountName = "Saldo", categoryId = "c1",
                    categoryName = "Makanan",
                ),
            ),
            budgets = listOf(
                Budget(id = "b1", ownerId = "u1", name = "Bulanan", amountLimit = 1_000_000),
            ),
            goals = listOf(
                SavingsGoal(id = "g1", ownerId = "u1", name = "Laptop", targetAmount = 10_000_000),
            ),
            contributions = listOf(
                SavingsContribution(id = "k1", goalId = "g1", amount = 500_000),
            ),
            debts = listOf(
                Debt(id = "d1", ownerId = "u1", personName = "Teman", amountOriginal = 1_000),
            ),
            debtPayments = emptyList(),
            receivables = listOf(
                Receivable(id = "r1", ownerId = "u1", personName = "Klien", amountOriginal = 500),
            ),
            receivablePayments = emptyList(),
            bills = listOf(
                Bill(id = "bl1", ownerId = "u1", name = "Listrik", amount = 300_000, dueDayOfMonth = 20),
            ),
            subscriptions = listOf(
                Subscription(id = "s1", ownerId = "u1", name = "Streaming", amount = 54_000),
            ),
            recurring = listOf(
                RecurringTransaction(id = "rc1", ownerId = "u1", name = "Sewa", amount = 700_000),
            ),
            checksumFn = sha256,
        )
    }

    @Test
    fun `payload valid lolos verifikasi checksum dan relasi`() {
        val built = samplePayload()
        val parsed = codec.parseEnvelope(built.envelopeJson, sha256)
        val dto = parsed.dataOrNull()
        assertNotNull(dto)
        assertEquals(1, dto!!.transactions.size)
        assertEquals(11, dto.totalItemCount())
        assertTrue(codec.verifyRelations(dto).isEmpty())
    }

    @Test
    fun `checksum yang diubah ditolak`() {
        val built = samplePayload()
        // Corrupt: ubah isi payload tanpa memperbarui checksum.
        // (Di dalam envelope JSON, kutipan payload di-escape: \"nama\".)
        val tampered = built.envelopeJson.replace(
            "\\\"Makanan\\\"",
            "\\\"MakananX\\\"",
        )
        val parsed = codec.parseEnvelope(tampered, sha256)
        assertTrue(parsed.dataOrNull() == null)
    }

    @Test
    fun `relasi rusak dilaporkan`() {
        val built = samplePayload()
        val parsed = codec.parseEnvelope(built.envelopeJson, sha256)
        val dto = parsed.dataOrNull()!!
        // Transaksi merujuk akun yang tidak ada.
        val broken = dto.copy(
            accounts = emptyList(),
            transactions = dto.transactions.map { it.copy(accountId = "akun-hantu") },
        )
        val issues = codec.verifyRelations(broken)
        assertTrue(issues.isNotEmpty())
    }

    @Test
    fun `transfer yang tidak berpasangan dilaporkan`() {
        val built = samplePayload()
        val dto = codec.parseEnvelope(built.envelopeJson, sha256).dataOrNull()!!
        val orphanTransfer = dto.transactions[0].copy(
            id = "tx-orphan",
            type = "TRANSFER",
            transferId = "tr-99",
        )
        val broken = dto.copy(transactions = listOf(orphanTransfer))
        val issues = codec.verifyRelations(broken)
        assertTrue(issues.any { it.contains("berpasangan") || it.contains("akun") })
    }
}
