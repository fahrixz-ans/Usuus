package com.fantrative.transactionflow.data.repository

import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.appResult
import com.fantrative.transactionflow.data.firebase.FirebaseProvider
import com.fantrative.transactionflow.data.firebase.FirestoreMappers.accountToMap
import com.fantrative.transactionflow.data.firebase.FirestorePaths
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.AccountType
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.UserProfile
import com.fantrative.transactionflow.domain.repository.UserRepository
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRepositoryImpl @Inject constructor(
    private val firebase: FirebaseProvider,
) : UserRepository {

    override fun observeProfile(uid: String): Flow<UserProfile?> = callbackFlow {
        val db = firebase.db ?: run { trySend(null); awaitClose { }; return@callbackFlow }
        val registration: ListenerRegistration =
            db.document(FirestorePaths.userDoc(uid))
                .addSnapshotListener { snapshot, _ ->
                    trySend(snapshot?.toProfile())
                }
        awaitClose { registration.remove() }
    }

    override suspend fun getProfile(uid: String): AppResult<UserProfile?> = appResult(
        "Gagal memuat profil."
    ) {
        val db = firebase.requireDb()
        db.document(FirestorePaths.userDoc(uid)).get().await().toProfile()
    }

    override suspend fun ensureUserInitialized(profile: UserProfile): AppResult<Unit> = appResult(
        "Gagal menyiapkan data awal pengguna."
    ) {
        val db = firebase.requireDb()
        val userRef = db.document(FirestorePaths.userDoc(profile.uid))
        val existing = userRef.get().await()
        if (existing.exists()) {
            // Profil sudah ada (termasuk setelah linking akun tamu): cerminan
            // status autentikasi terbaru tanpa membuat profil ganda.
            userRef.update(
                mapOf(
                    "displayName" to (existing.getString("displayName")
                        ?.takeIf { it.isNotBlank() } ?: profile.displayName),
                    "email" to profile.email,
                    "emailVerified" to profile.emailVerified,
                    "phoneNumber" to profile.phoneNumber,
                    "isAnonymous" to profile.isAnonymous,
                    "photoUrl" to (existing.getString("photoUrl") ?: profile.photoUrl),
                    "lastLoginAt" to FieldValue.serverTimestamp(),
                )
            )
            return@appResult Unit
        }
        // Data awal: profil + 2 akun default (saldo Rp0) + kategori bawaan.
        val batch = db.batch()
        batch.set(userRef, profileToMap(profile, isNew = true))
        val accountsCollection = db.collection(FirestorePaths.accounts(profile.uid))
        val saldoRef = accountsCollection.document()
        batch.set(
            saldoRef,
            accountToMap(
                Account(
                    ownerId = profile.uid,
                    name = Account.DEFAULT_BALANCE_NAME,
                    type = AccountType.BALANCE,
                ),
                isNew = true,
            )
        )
        val cashRef = accountsCollection.document()
        batch.set(
            cashRef,
            accountToMap(
                Account(
                    ownerId = profile.uid,
                    name = Account.DEFAULT_CASH_NAME,
                    type = AccountType.CASH,
                ),
                isNew = true,
            )
        )
        val categoryColors = listOf(
            "#F97316", "#0EA5E9", "#8B5CF6", "#EC4899", "#10B981",
            "#EF4444", "#14B8A6", "#6366F1", "#84CC16", "#64748B",
        )
        val categoriesCollection = db.collection(FirestorePaths.categories(profile.uid))
        Category.defaults().forEachIndexed { index, (name, type, icon) ->
            batch.set(
                categoriesCollection.document(),
                mapOf(
                    "ownerId" to profile.uid,
                    "name" to name,
                    "type" to type.name,
                    "iconKey" to icon,
                    "colorHex" to categoryColors[index % categoryColors.size],
                    "isDefault" to true,
                    "isActive" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
        }
        batch.commit().await()
        Unit
    }

    override suspend fun updateProfile(
        uid: String,
        displayName: String?,
        photoUrl: String?,
    ): AppResult<Unit> = appResult("Gagal memperbarui profil.") {
        val db = firebase.requireDb()
        val updates = mutableMapOf<String, Any>(
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        displayName?.let { updates["displayName"] = it }
        photoUrl?.let { updates["photoUrl"] = it }
        db.document(FirestorePaths.userDoc(uid)).update(updates).await()
        Unit
    }

    override suspend fun updateLastLogin(uid: String): AppResult<Unit> = appResult(
        "Gagal memperbarui waktu login."
    ) {
        val db = firebase.requireDb()
        db.document(FirestorePaths.userDoc(uid))
            .update("lastLoginAt", FieldValue.serverTimestamp())
            .await()
        Unit
    }
}

/** Mapper profil (dokumen users/{uid}). */
private fun com.google.firebase.firestore.DocumentSnapshot.toProfile(): UserProfile? =
    if (!exists()) null
    else UserProfile(
        uid = id,
        displayName = getString("displayName") ?: "",
        email = getString("email") ?: "",
        photoUrl = getString("photoUrl") ?: "",
        emailVerified = getBoolean("emailVerified") ?: false,
        phoneNumber = getString("phoneNumber") ?: "",
        isAnonymous = getBoolean("isAnonymous") ?: false,
        createdAt = (get("createdAt") as? com.google.firebase.Timestamp)
            ?.toDate()?.time ?: 0L,
        lastLoginAt = (get("lastLoginAt") as? com.google.firebase.Timestamp)
            ?.toDate()?.time ?: 0L,
    )

private fun profileToMap(p: UserProfile, isNew: Boolean): Map<String, Any?> = mapOf(
    "displayName" to p.displayName,
    "email" to p.email,
    "photoUrl" to p.photoUrl,
    "emailVerified" to p.emailVerified,
    "phoneNumber" to p.phoneNumber,
    "isAnonymous" to p.isAnonymous,
    "createdAt" to if (isNew) FieldValue.serverTimestamp() else p.createdAt,
    "lastLoginAt" to if (isNew) FieldValue.serverTimestamp() else p.lastLoginAt,
)
