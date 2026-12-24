package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.BalancePoint
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransferDirection
import com.fantrative.transactionflow.domain.model.TransactionType

/**
 * MESIN SALDO (ledger). Sumber kebenaran saldo adalah daftar transaksi;
 * [Account.balanceCurrent] hanyalah cache tampilan yang dihitung ulang dari sini.
 *
 * Prinsip anti penghitungan ganda:
 * - INCOME hanya menambah akun yang dipilih.
 * - EXPENSE hanya mengurangi akun yang dipilih.
 * - TRANSFER terdiri dari dua entri (OUT + IN) dengan transferId sama;
 *   akun asal hanya berkurang oleh entri OUT, akun tujuan hanya bertambah
 *   oleh entri IN, dan transfer tidak pernah masuk hitungan pemasukan/pengeluaran.
 */
object BalanceEngine {

    /** Perubahan saldo sebuah akun dari satu transaksi. */
    fun deltaForAccount(tx: Transaction, accountId: String): Long = when (tx.type) {
        TransactionType.INCOME ->
            if (tx.accountId == accountId) tx.amount else 0L

        TransactionType.EXPENSE ->
            if (tx.accountId == accountId) -tx.amount else 0L

        TransactionType.TRANSFER -> when {
            tx.direction == TransferDirection.OUT && tx.accountId == accountId -> -tx.amount
            tx.direction == TransferDirection.IN && tx.accountId == accountId -> tx.amount
            else -> 0L
        }
    }

    /** Saldo akun dihitung dari saldo awal + seluruh ledger. */
    fun computeBalance(account: Account, transactions: List<Transaction>): Long =
        account.balanceStart + transactions.sumOf { deltaForAccount(it, account.id) }

    /** Saldo banyak akun sekaligus (akun nonaktif tetap dihitung). */
    fun computeBalances(
        accounts: List<Account>,
        transactions: List<Transaction>,
    ): Map<String, Long> {
        val accountIds = accounts.map { it.id }.toSet()
        val deltas = HashMap<String, Long>()
        for (tx in transactions) {
            if (tx.accountId in accountIds) {
                deltas[tx.accountId] = (deltas[tx.accountId] ?: 0L) +
                    deltaForAccount(tx, tx.accountId)
            }
            if (tx.counterAccountId in accountIds && tx.counterAccountId != tx.accountId) {
                deltas[tx.counterAccountId] = (deltas[tx.counterAccountId] ?: 0L) +
                    deltaForAccount(tx, tx.counterAccountId)
            }
        }
        return accounts.associate { account ->
            account.id to (account.balanceStart + (deltas[account.id] ?: 0L))
        }
    }

    /**
     * Validasi pasangan transfer: transferId sama, nominal sama, akun saling
     * bertukar, arah keluar/masuk benar. Mengembalikan null bila valid.
     */
    fun validateTransferPair(out: Transaction, inc: Transaction): String? {
        if (out.type != TransactionType.TRANSFER || inc.type != TransactionType.TRANSFER) {
            return "Kedua entri harus bertipe TRANSFER."
        }
        if (out.direction != TransferDirection.OUT || inc.direction != TransferDirection.IN) {
            return "Arah transfer tidak konsisten."
        }
        if (out.transferId.isBlank() || out.transferId != inc.transferId) {
            return "Kedua entri harus memiliki transferId yang sama."
        }
        if (out.amount != inc.amount || out.amount <= 0L) {
            return "Nominal kedua entri transfer harus sama dan lebih dari 0."
        }
        if (out.accountId == inc.accountId) {
            return "Akun asal dan tujuan tidak boleh sama."
        }
        if (out.counterAccountId != inc.accountId || inc.counterAccountId != out.accountId) {
            return "Akun asal/tujuan pada kedua entri tidak saling terhubung."
        }
        if (out.date != inc.date) {
            return "Tanggal kedua entri transfer harus sama."
        }
        return null
    }

    /**
     * Total pemasukan & pengeluaran NYATA.
     * Transfer dikeluarkan sepenuhnya agar tidak pernah terhitung dua kali.
     */
    fun incomeExpenseTotals(transactions: List<Transaction>): Pair<Long, Long> {
        var income = 0L
        var expense = 0L
        for (tx in transactions) {
            when (tx.type) {
                TransactionType.INCOME -> income += tx.amount
                TransactionType.EXPENSE -> expense += tx.amount
                TransactionType.TRANSFER -> Unit // dikecualikan
            }
        }
        return income to expense
    }

    /** Total keseluruhan uang = jumlah saldo seluruh akun aktif. */
    fun totalActiveBalance(balances: Map<String, Long>, accounts: List<Account>): Long =
        accounts.filter { it.isActive }
            .sumOf { balances[it.id] ?: it.balanceCurrent }

    /** Riwayat saldo berjalan (grafik & audit), urut tanggal naik. */
    fun balanceHistory(
        account: Account,
        transactions: List<Transaction>,
    ): List<BalancePoint> {
        val sorted = transactions
            .filter { it.accountId == account.id || it.counterAccountId == account.id }
            .sortedWith(compareBy({ it.date }, { it.time }))
        var running = account.balanceStart
        val points = mutableListOf<BalancePoint>()
        var lastDateKey: String? = null
        for (tx in sorted) {
            running += deltaForAccount(tx, account.id)
            if (tx.date.toString() != lastDateKey) {
                points.add(BalancePoint(tx.date.toString(), tx.date, running, tx.id))
                lastDateKey = tx.date.toString()
            }
        }
        return points
    }
}
