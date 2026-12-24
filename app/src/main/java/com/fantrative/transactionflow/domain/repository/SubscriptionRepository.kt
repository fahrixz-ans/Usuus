package com.fantrative.transactionflow.domain.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.domain.model.Subscription
import kotlinx.coroutines.flow.Flow

interface SubscriptionRepository {

    fun observeSubscriptions(uid: String): Flow<List<Subscription>>

    suspend fun getSubscriptions(uid: String): AppResult<List<Subscription>>

    suspend fun addSubscription(uid: String, subscription: Subscription): AppResult<Subscription>

    suspend fun updateSubscription(uid: String, subscription: Subscription): AppResult<Unit>

    suspend fun deleteSubscription(uid: String, subscriptionId: String): AppResult<Unit>

    /** Majukan tanggal tagihan berikutnya setelah dibayar/diperpanjang. */
    suspend fun advanceBilling(uid: String, subscriptionId: String): AppResult<Unit>

    /** Catat pembayaran langganan sebagai transaksi pengeluaran nyata. */
    suspend fun recordPayment(
        uid: String,
        subscription: Subscription,
        accountId: String,
    ): AppResult<Unit>
}
