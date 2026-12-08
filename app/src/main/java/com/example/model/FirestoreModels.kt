package com.example.model

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class UserProfile(
    val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val preferredAudio: String = "sub"
)

fun sanitizeFirestoreDocId(raw: String): String {
    val sanitized = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").trim('_')
    return (sanitized.ifBlank { "item" }).take(120)
}
