package com.fantrative.transactionflow.data.firebase

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Helper mengubah listener Firestore menjadi Flow Kotlin. */
object FirestoreFlow {

    fun <T> Query.observe(
        onError: (Throwable) -> Unit = {},
        mapper: (DocumentSnapshot) -> T,
    ): Flow<List<T>> = callbackFlow {
        val registration: ListenerRegistration = addSnapshotListener { snapshot, error ->
            if (error != null) {
                onError(error)
                close(error)
            } else if (snapshot != null) {
                trySend(snapshot.documents.map(mapper))
            }
        }
        awaitClose { registration.remove() }
    }
}
