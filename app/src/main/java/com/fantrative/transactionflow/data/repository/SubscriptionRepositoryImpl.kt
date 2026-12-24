package com.fantrative.transactionflow.data.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestoreFlow.observe
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.subscriptionToMap
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.toSubscription
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.transactionToMap
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.domain.model.Subscription
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.repository.SubscriptionRepository
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SubscriptionRepositoryImpl @Inject constructor(
    private val firebase: FirebaseProvider,
) : SubscriptionRepository {

    private val db get() = firebase.requireDb()

    override fun observeSubscriptions(uid: String): Flow<List<Subscription>> =
        db.collection(FirestorePaths.subscriptions(uid)).observe { it.toSubscription() }

    override suspend fun getSubscriptions(uid: String): AppResult<List<Subscription>> = appResult(
        "Gagal memuat langganan."
    ) {
        db.collection(FirestorePaths.subscriptions(uid)).get().await()
            .documents.map { it.toSubscription() }
    }

    override suspend fun addSubscription(
        uid: String,
        subscription: Subscription,
    ): AppResult<Subscription> = appResult("Gagal menambah langganan.") {
        val ref = db.collection(FirestorePaths.subscriptions(uid)).document()
        val newSubscription = subscription.copy(id = ref.id, ownerId = uid)
        ref.set(subscriptionToMap(newSubscription, isNew = true)).await()
        newSubscription
    }

    override suspend fun updateSubscription(
        uid: String,
        subscription: Subscription,
    ): AppResult<Unit> = appResult("Gagal memperbarui langganan.") {
        db.document(FirestorePaths.subscription(uid, subscription.id))
            .set(subscriptionToMap(subscription, isNew = false)).await()
        Unit
    }

    override suspend fun deleteSubscription(
        uid: String,
        subscriptionId: String,
    ): AppResult<Unit> = appResult("Gagal menghapus langganan.") {
        db.document(FirestorePaths.subscription(uid, subscriptionId)).delete().await()
        Unit
    }

    override suspend fun advanceBilling(uid: String, subscriptionId: String): AppResult<Unit> =
        appResult("Gagal memajukan tanggal tagihan langganan.") {
            val ref = db.document(FirestorePaths.subscription(uid, subscriptionId))
            val subscription = ref.get().await().toSubscription()
            require(subscription.id.isNotEmpty()) { "Langganan tidak ditemukan." }
            ref.update(
                mapOf(
                    "nextBillingDateIso" to subscription.nextDateAfter(subscription.nextBillingDate).toString(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Unit
        }

    override suspend fun recordPayment(
        uid: String,
        subscription: Subscription,
        accountId: String,
    ): AppResult<Unit> = appResult("Gagal mencatat pembayaran langganan.") {
        val accountSnapshot = db.document(FirestorePaths.account(uid, accountId)).get().await()
        require(accountSnapshot.exists()) { "Akun tidak ditemukan." }
        val txRef = db.collection(FirestorePaths.transactions(uid)).document()
        val tx = Transaction(
            id = txRef.id,
            ownerId = uid,
            type = TransactionType.EXPENSE,
            amount = subscription.amount,
            categoryId = subscription.categoryId,
            categoryName = "Langganan",
            name = subscription.name,
            accountId = accountId,
            accountName = accountSnapshot.getString("name") ?: "",
            note = "Pembayaran langganan ${subscription.name}",
        )
        val batch = db.batch()
        batch.set(txRef, transactionToMap(tx, isNew = true))
        batch.update(
            db.document(FirestorePaths.account(uid, accountId)),
            mapOf(
                "balanceCurrent" to FieldValue.increment(-subscription.amount),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        batch.update(
            db.document(FirestorePaths.subscription(uid, subscription.id)),
            mapOf(
                "nextBillingDateIso" to subscription.nextDateAfter(subscription.nextBillingDate).toString(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        batch.commit().await()
        Unit
    }
}
