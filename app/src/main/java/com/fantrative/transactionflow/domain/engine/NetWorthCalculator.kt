package com.fantrative.transactionflow.domain.engine

import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Debt
import com.fantrative.transactionflow.domain.model.DebtStatus
import com.fantrative.transactionflow.domain.model.Receivable
import com.fantrative.transactionflow.domain.model.ReceivableStatus

/** Hasil pelacak net worth. */
data class NetWorthResult(
    val assets: Long,
    val liabilities: Long,
    val receivables: Long,
) {
    val netWorth: Long get() = assets - liabilities
    val netPosition: Long get() = netWorth + receivables
}

/**
 * Net Worth Tracker:
 * Aset = jumlah saldo seluruh akun aktif.
 * Liabilitas = sisa utang aktif.
 * Piutang = sisa piutang aktif (uang yang belum diterima).
 */
object NetWorthCalculator {

    fun compute(
        accounts: List<Account>,
        balances: Map<String, Long>,
        debts: List<Debt>,
        receivables: List<Receivable>,
    ): NetWorthResult {
        val assets = accounts.filter { it.isActive }.sumOf { balances[it.id] ?: it.balanceCurrent }
        val liabilities = debts
            .filter { it.status == DebtStatus.ACTIVE }
            .sumOf { it.amountRemaining }
        val receivableTotal = receivables
            .filter { it.status == ReceivableStatus.ACTIVE }
            .sumOf { it.amountRemaining }
        return NetWorthResult(assets, liabilities, receivableTotal)
    }
}
