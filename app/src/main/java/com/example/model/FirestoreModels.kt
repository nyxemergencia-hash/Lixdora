package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val preferredAudio: String = "sub",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WatchlistItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val slug: String = "",
    val title: String = "",
    val posterUrl: String = "",
    val contentType: String = "dorama",
    val year: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WatchProgress(
    @DocumentId val id: String = "",
    val userId: String = "",
    val doramaSlug: String = "",
    val doramaTitle: String = "",
    val posterUrl: String = "",
    val episodeSlug: String = "",
    val episodeTitle: String = "",
    val seasonNumber: Long = 1L,
    val episodeNumber: Long = 1L,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun sanitizeFirestoreDocId(raw: String): String {
    val sanitized = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").trim('_')
    return (sanitized.ifBlank { "item" }).take(120)
}
