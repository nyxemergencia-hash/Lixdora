package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LixdoraDao {

    @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
    fun observeSettings(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettings(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: AppSettingsEntity)

    @Query("SELECT * FROM local_profiles WHERE isActive = 1 ORDER BY updatedAtEpochMs DESC LIMIT 1")
    fun observeActiveProfile(): Flow<LocalProfileEntity?>

    @Query("SELECT * FROM local_profiles ORDER BY updatedAtEpochMs DESC")
    fun observeAllProfiles(): Flow<List<LocalProfileEntity>>

    @Query("SELECT * FROM local_profiles ORDER BY updatedAtEpochMs DESC")
    suspend fun getAllProfiles(): List<LocalProfileEntity>

    @Query("SELECT * FROM local_profiles WHERE id = :id LIMIT 1")
    suspend fun getProfileById(id: String): LocalProfileEntity?

    @Query("SELECT * FROM local_profiles WHERE isActive = 1 ORDER BY updatedAtEpochMs DESC LIMIT 1")
    suspend fun getActiveProfile(): LocalProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: LocalProfileEntity)

    @Query("UPDATE local_profiles SET isActive = 0")
    suspend fun deactivateAllProfiles()

    @Query("UPDATE local_profiles SET isActive = 1, updatedAtEpochMs = :now WHERE id = :id")
    suspend fun activateProfile(id: String, now: Long)

    @Query("SELECT * FROM watchlist_items WHERE profileId = :profileId ORDER BY savedAtEpochMs DESC")
    fun observeWatchlist(profileId: String): Flow<List<WatchlistEntity>>

    @Query("SELECT * FROM watchlist_items WHERE profileId = :profileId ORDER BY savedAtEpochMs DESC")
    suspend fun getWatchlistForProfile(profileId: String): List<WatchlistEntity>

    @Query("SELECT * FROM watchlist_items WHERE profileId = :profileId AND slug = :slug LIMIT 1")
    suspend fun getWatchlistItem(profileId: String, slug: String): WatchlistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchlistItem(item: WatchlistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchlistItems(items: List<WatchlistEntity>)

    @Query("DELETE FROM watchlist_items WHERE profileId = :profileId AND slug = :slug")
    suspend fun deleteWatchlistItem(profileId: String, slug: String)

    @Query("DELETE FROM watchlist_items WHERE profileId = :profileId")
    suspend fun deleteAllWatchlistForProfile(profileId: String)

    @Query("SELECT * FROM watch_history WHERE profileId = :profileId ORDER BY updatedAtEpochMs DESC LIMIT 50")
    fun observeWatchHistory(profileId: String): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE profileId = :profileId ORDER BY updatedAtEpochMs DESC")
    suspend fun getWatchHistoryForProfile(profileId: String): List<WatchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistoryItem(item: WatchHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistoryItems(items: List<WatchHistoryEntity>)

    @Query("DELETE FROM watch_history WHERE profileId = :profileId")
    suspend fun deleteAllHistoryForProfile(profileId: String)

    @Query("SELECT * FROM activity_logs WHERE profileId = :profileId ORDER BY occurredAtEpochMs DESC LIMIT 100")
    fun observeActivityLogs(profileId: String): Flow<List<ActivityLogEntity>>

    @Query("SELECT * FROM activity_logs WHERE profileId = :profileId ORDER BY occurredAtEpochMs DESC")
    suspend fun getActivityLogsForProfile(profileId: String): List<ActivityLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivityLog(item: ActivityLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivityLogs(items: List<ActivityLogEntity>)

    @Query("DELETE FROM activity_logs WHERE profileId = :profileId")
    suspend fun deleteAllActivityLogsForProfile(profileId: String)
}
