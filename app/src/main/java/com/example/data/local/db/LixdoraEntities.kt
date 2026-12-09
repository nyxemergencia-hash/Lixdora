package com.example.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "local_profiles")
data class LocalProfileEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val avatarToken: String?,
    val preferredAudio: String = "sub",
    val autoSkipIntro: Boolean = true,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val isActive: Boolean = true
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val onboardingCompleted: Boolean = false,
    val activeProfileId: String? = null,
    val updatedAtEpochMs: Long = 0L
)

@Entity(
    tableName = "watchlist_items",
    primaryKeys = ["profileId", "slug"],
    indices = [Index(value = ["profileId"])]
)
data class WatchlistEntity(
    val profileId: String,
    val slug: String,
    val title: String,
    val posterUrl: String,
    val contentType: String = "dorama",
    val year: String = "",
    val isFavorite: Boolean = true,
    val savedAtEpochMs: Long
)

@Entity(
    tableName = "watch_history",
    primaryKeys = ["profileId", "doramaSlug"],
    indices = [Index(value = ["profileId"])]
)
data class WatchHistoryEntity(
    val profileId: String,
    val doramaSlug: String,
    val doramaTitle: String,
    val posterUrl: String,
    val episodeSlug: String,
    val episodeTitle: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "activity_logs",
    indices = [Index(value = ["profileId", "occurredAtEpochMs"])]
)
data class ActivityLogEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val eventType: String,
    val targetSlug: String,
    val targetTitle: String,
    val detail: String,
    val occurredAtEpochMs: Long
)
