package com.fantrative.transactionflow.domain.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionFilter
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Kursor halaman: pasangan (dateIso, createdAt) item terakhir. */
data class PageCursor(val dateIso: String, val createdAt: Long)

data class TransactionPage(val items: List<Transaction>, val nextCursor: PageCursor?)

interface TransactionRepository {

    /** Riwayat berhalaman, terbaru dulu. [cursor] null = dari awal. */
    suspend fun loadPage(
        uid: String,
        filter: TransactionFilter,
        cursor: PageCursor?,
        limit: Int = 30,
    ): AppResult<TransactionPage>

    /** Transaksi terbaru untuk beranda. */
    fun observeRecentTransactions(uid: String, limit: Long = 10): Flow<List<Transaction>>

    /** Transaksi pada satu tanggal lokal (gerbang pengingat 21.00 & kalender). */
    fun observeTransactionsOnDate(uid: String, date: LocalDate): Flow<List<Transaction>>

    /** Semua transaksi dalam rentang tanggal (laporan, kalender, ekspor). */
    suspend fun getTransactionsBetween(
        uid: String,
        from: LocalDate,
        to: LocalDate,
    ): AppResult<List<Transaction>>

    suspend fun getTransaction(uid: String, transactionId: String): AppResult<Transaction?>

    /** Pasangan transfer lawan dari satu entri transfer. */
    suspend fun findTransferCounterpart(uid: String, tx: Transaction): AppResult<Transaction?>

    /** Tambah transaksi tunggal (INCOME/EXPENSE); cache saldo akun diperbarui sekaligus. */
    suspend fun addTransaction(uid: String, tx: Transaction): AppResult<Transaction>

    /** Ubah transaksi; selisih saldo akun otomatis disesuaikan. */
    suspend fun updateTransaction(uid: String, old: Transaction, new: Transaction): AppResult<Unit>

    suspend fun deleteTransaction(uid: String, tx: Transaction): AppResult<Unit>

    /**
     * Tambah transfer: DUA entri terhubung ditulis dalam SATU batch atomik
     * beserta pembaruan saldo kedua akun. Transfer tidak pernah dihitung
     * sebagai pemasukan/pengeluaran.
     */
    suspend fun addTransfer(
        uid: String,
        fromAccountId: String,
        toAccountId: String,
        amount: Long,
        date: LocalDate,
        time: java.time.LocalTime,
        note: String,
    ): AppResult<Pair<Transaction, Transaction>>

    /** Hapus kedua entri transfer secara atomik. */
    suspend fun deleteTransfer(uid: String, outTx: Transaction, inTx: Transaction): AppResult<Unit>

    /**
     * Rekonsiliasi: sesuaikan saldo akun ke nilai nyata dengan membuat
     * transaksi penyesuaian (INCOME/EXPENSE kategori "Penyesuaian").
     */
    suspend fun recordAdjustment(
        uid: String,
        accountId: String,
        newBalance: Long,
        note: String,
    ): AppResult<Transaction>

    /** Deteksi duplikat berdasarkan data nyata (dipakai sebelum menyimpan). */
    suspend fun findPossibleDuplicate(
        uid: String,
        candidate: Transaction,
        windowHours: Int,
    ): Transaction?
}
