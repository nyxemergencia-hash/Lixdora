package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.R
import com.example.model.DoramaSummary
import com.example.model.WatchProgress
import com.example.model.WatchlistItem
import com.example.model.sanitizeFirestoreDocId
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class UserSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Usuario no autenticado con Google.")
    }

    fun observeWatchlist(userId: String): Flow<List<WatchlistItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Sesión cambiada; acceso denegado." }
        val path = "users/$uid/watchlist"
        emitAll(
            db.collection("users").document(uid).collection("watchlist")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchlistItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeHistory(userId: String): Flow<List<WatchProgress>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Sesión cambiada; acceso denegado." }
        val path = "users/$uid/history"
        emitAll(
            db.collection("users").document(uid).collection("history")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchProgress::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val displayName = (user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "Usuario Lixdora").take(80)
            val photoUrl = user.photoUrl?.toString()?.take(500)

            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "photoUrl" to photoUrl,
                    "preferredAudio" to "sub",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updatePayload = mapOf(
                    "displayName" to displayName,
                    "photoUrl" to photoUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Log.w("UserSyncRepo", "Profile sync failed", e)
            Result.failure(e)
        }
    }

    suspend fun toggleWatchlist(item: DoramaSummary): Result<Boolean> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/watchlist"
        return try {
            val uid = requireUserId()
            val docId = sanitizeFirestoreDocId(item.slug)
            val docRef = db.collection("users").document(uid)
                .collection("watchlist").document(docId)
            docPath = docRef.path

            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.delete().await()
                Result.success(false)
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "slug" to item.slug.take(160),
                    "title" to item.title.ifBlank { item.slug }.take(200),
                    "posterUrl" to item.posterUrl.take(500),
                    "contentType" to if (item.contentType == "pelicula") "pelicula" else "dorama",
                    "year" to item.year.take(20),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveWatchProgress(
        doramaSlug: String,
        doramaTitle: String,
        posterUrl: String,
        episodeSlug: String,
        episodeTitle: String,
        seasonNumber: Int,
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/history"
        return try {
            val uid = requireUserId()
            val docId = sanitizeFirestoreDocId(doramaSlug)
            val docRef = db.collection("users").document(uid)
                .collection("history").document(docId)
            docPath = docRef.path

            val safePos = positionMs.coerceIn(0L, 86_400_000L)
            val safeDur = durationMs.coerceIn(0L, 86_400_000L)
            val safeSeason = seasonNumber.coerceIn(0, 100).toLong()
            val safeEp = episodeNumber.coerceIn(0, 2000).toLong()

            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "doramaTitle" to doramaTitle.ifBlank { doramaSlug }.take(200),
                        "posterUrl" to posterUrl.take(500),
                        "episodeSlug" to episodeSlug.take(200),
                        "episodeTitle" to episodeTitle.ifBlank { episodeSlug }.take(200),
                        "seasonNumber" to safeSeason,
                        "episodeNumber" to safeEp,
                        "positionMs" to safePos,
                        "durationMs" to safeDur,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "doramaSlug" to doramaSlug.take(160),
                        "doramaTitle" to doramaTitle.ifBlank { doramaSlug }.take(200),
                        "posterUrl" to posterUrl.take(500),
                        "episodeSlug" to episodeSlug.take(200),
                        "episodeTitle" to episodeTitle.ifBlank { episodeSlug }.take(200),
                        "seasonNumber" to safeSeason,
                        "episodeNumber" to safeEp,
                        "positionMs" to safePos,
                        "durationMs" to safeDur,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
