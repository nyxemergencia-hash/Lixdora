package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import com.example.data.local.backup.BackupFormat
import com.example.data.local.backup.ExportResultSummary
import com.example.data.local.backup.ImportMode
import com.example.data.local.backup.LixdoraBackupManager
import com.example.data.local.backup.ParsedLixdoraBackup
import com.example.data.local.db.ActivityLogEntity
import com.example.data.local.db.AppSettingsEntity
import com.example.data.local.db.LixdoraDatabase
import com.example.data.local.db.LocalProfileEntity
import com.example.data.local.db.WatchHistoryEntity
import com.example.data.local.db.WatchlistEntity
import com.example.model.DoramaSummary
import com.example.model.LocalProgressEntry
import com.example.model.LocalWatchlistEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class LocalProfileRepository private constructor(
    private val appContext: Context,
    private val database: LixdoraDatabase,
    private val legacyGuestStore: GuestPreferencesStore
) {
    private val dao = database.lixdoraDao()
    private val mirrorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var mirrorJob: Job? = null
    @Volatile
    private var lastSavedEpisodeSlug: String? = null
    @Volatile
    private var lastSavedPositionMs: Long = -1L
    @Volatile
    private var lastSavedWallMs: Long = 0L
    @Volatile
    private var lastMirroredKey: String? = null
    private val snapshotPrefs by lazy {
        appContext.getSharedPreferences(SNAPSHOT_PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val avatarsDir: File
        get() = File(appContext.filesDir, "avatars")

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    private val _needsFirstLaunchNotice = MutableStateFlow(false)
    val needsFirstLaunchNotice: StateFlow<Boolean> = _needsFirstLaunchNotice.asStateFlow()

    val onboardingCompleted: Flow<Boolean> = dao.observeSettings()
        .map { settings -> settings?.onboardingCompleted == true }
        .distinctUntilChanged()

    val activeProfile: Flow<LocalProfileEntity?> = dao.observeActiveProfile().distinctUntilChanged()

    private val activeProfileId: Flow<String?> = activeProfile
        .map { it?.id }
        .distinctUntilChanged()

    val watchlist: Flow<List<LocalWatchlistEntry>> = activeProfileId.flatMapLatest { profileId ->
        if (profileId == null) {
            flowOf(emptyList())
        } else {
            dao.observeWatchlist(profileId).map { list ->
                list.map { item ->
                    LocalWatchlistEntry(
                        slug = item.slug,
                        title = item.title,
                        posterUrl = item.posterUrl,
                        contentType = item.contentType,
                        year = item.year,
                        savedAtEpochMs = item.savedAtEpochMs
                    )
                }
            }
        }
    }

    val history: Flow<List<LocalProgressEntry>> = activeProfileId.flatMapLatest { profileId ->
        if (profileId == null) {
            flowOf(emptyList())
        } else {
            dao.observeWatchHistory(profileId).map { list ->
                list.map { entry ->
                    LocalProgressEntry(
                        doramaSlug = entry.doramaSlug,
                        doramaTitle = entry.doramaTitle,
                        posterUrl = entry.posterUrl,
                        episodeSlug = entry.episodeSlug,
                        episodeTitle = entry.episodeTitle,
                        seasonNumber = entry.seasonNumber,
                        episodeNumber = entry.episodeNumber,
                        positionMs = entry.positionMs,
                        durationMs = entry.durationMs,
                        updatedAtEpochMs = entry.updatedAtEpochMs
                    )
                }
            }
        }
    }

    val activityLogs: Flow<List<ActivityLogEntity>> = activeProfileId.flatMapLatest { profileId ->
        if (profileId == null) flowOf(emptyList()) else dao.observeActivityLogs(profileId)
    }

    fun getAvatarFile(profileId: String?): File? {
        if (profileId.isNullOrBlank()) return null
        val file = File(avatarsDir, "$profileId.jpg")
        return file.takeIf { it.exists() }
    }

    suspend fun initialize(): Unit = withContext(Dispatchers.IO) {
        if (_isInitialized.value) return@withContext
        runCatching {
            ensureRestoredAndMigrated()
        }.onFailure { err ->
            Log.e(TAG, "Error initializing local profile database", err)
        }
        _isInitialized.value = true
    }

    fun markFirstLaunchNoticeSeen() {
        _needsFirstLaunchNotice.value = false
        snapshotPrefs.edit().putBoolean(KEY_WELCOME_NOTICE_SEEN, true).apply()
    }

    /**
     * Detects existing profiles in Room, SharedPreferences Auto Backup snapshot,
     * or Descargas/Lixdora auto-saved files, restoring transparently without duplicating data.
     */
    private suspend fun ensureRestoredAndMigrated() {
        val alreadyMigratedLegacy = snapshotPrefs.getBoolean(KEY_LEGACY_MIGRATED, false)
        val initialProfiles = database.withTransaction { dao.getAllProfiles() }
        if (initialProfiles.isNotEmpty() && alreadyMigratedLegacy) {
            database.withTransaction {
                val settings = dao.getSettings()
                val now = System.currentTimeMillis()
                val restoredActive = initialProfiles.firstOrNull { it.isActive }
                    ?: settings?.activeProfileId?.let { id -> initialProfiles.firstOrNull { it.id == id } }
                    ?: initialProfiles.first()
                if (!restoredActive.isActive) {
                    dao.deactivateAllProfiles()
                    dao.activateProfile(restoredActive.id, now)
                }
                if (settings?.onboardingCompleted != true || settings.activeProfileId != restoredActive.id) {
                    dao.upsertSettings(
                        AppSettingsEntity(
                            id = 1,
                            onboardingCompleted = true,
                            activeProfileId = restoredActive.id,
                            updatedAtEpochMs = now
                        )
                    )
                }
                _needsFirstLaunchNotice.value = false
            }
            return
        }

        val legacyWatchlist = runCatching { legacyGuestStore.observeWatchlist(null).first() }
            .getOrDefault(emptyList())
        val legacyHistory = runCatching { legacyGuestStore.observeHistory(null).first() }
            .getOrDefault(emptyList())
        val legacyAudio = runCatching { legacyGuestStore.preferredAudio.first() }
            .getOrDefault("sub")

        database.withTransaction {
            val allProfiles = dao.getAllProfiles()
            val settings = dao.getSettings()
            val now = System.currentTimeMillis()

            if (allProfiles.isNotEmpty()) {
                val restoredActive = allProfiles.firstOrNull { it.isActive }
                    ?: settings?.activeProfileId?.let { id -> allProfiles.firstOrNull { it.id == id } }
                    ?: allProfiles.first()

                if (!restoredActive.isActive) {
                    dao.deactivateAllProfiles()
                    dao.activateProfile(restoredActive.id, now)
                }
                if (settings?.onboardingCompleted != true || settings.activeProfileId != restoredActive.id) {
                    dao.upsertSettings(
                        AppSettingsEntity(
                            id = 1,
                            onboardingCompleted = true,
                            activeProfileId = restoredActive.id,
                            updatedAtEpochMs = now
                        )
                    )
                }
                mergeLegacyIntoProfile(restoredActive.id, legacyWatchlist, legacyHistory)
                snapshotPrefs.edit().putBoolean(KEY_LEGACY_MIGRATED, true).apply()
                _needsFirstLaunchNotice.value = false
                return@withTransaction
            }

            // Try restoring from SharedPreferences snapshot or MediaStore Downloads auto-backup
            val autoSnapshot = readSnapshotBackupFromPrefs()
                ?: LixdoraBackupManager.tryReadAutoBackupFromDownloads(appContext)

            if (autoSnapshot != null) {
                restoreParsedBackupInTransaction(autoSnapshot, now, eventLabel = "AUTO_RESTORED")
                snapshotPrefs.edit().putBoolean(KEY_LEGACY_MIGRATED, true).apply()
                _needsFirstLaunchNotice.value = false
                return@withTransaction
            }

            if (legacyWatchlist.isNotEmpty() || legacyHistory.isNotEmpty()) {
                // Upgrade from older app version preserving existing user data automatically
                val upgradedId = UUID.randomUUID().toString()
                dao.upsertProfile(
                    LocalProfileEntity(
                        id = upgradedId,
                        displayName = "Mi Perfil",
                        avatarToken = "preset:violet_moon",
                        preferredAudio = if (legacyAudio == "lat") "lat" else "sub",
                        autoSkipIntro = true,
                        createdAtEpochMs = now,
                        updatedAtEpochMs = now,
                        isActive = true
                    )
                )
                dao.upsertSettings(
                    AppSettingsEntity(
                        id = 1,
                        onboardingCompleted = true,
                        activeProfileId = upgradedId,
                        updatedAtEpochMs = now
                    )
                )
                mergeLegacyIntoProfile(upgradedId, legacyWatchlist, legacyHistory)
                dao.insertActivityLog(
                    ActivityLogEntity(
                        id = UUID.randomUUID().toString(),
                        profileId = upgradedId,
                        eventType = "PROFILE_MIGRATED",
                        targetSlug = upgradedId,
                        targetTitle = "Mi Perfil",
                        detail = "Datos previos conservados al actualizar",
                        occurredAtEpochMs = now
                    )
                )
                snapshotPrefs.edit().putBoolean(KEY_LEGACY_MIGRATED, true).apply()
                _needsFirstLaunchNotice.value = false
            }
        }
    }

    private suspend fun restoreParsedBackupInTransaction(
        parsed: ParsedLixdoraBackup,
        now: Long,
        eventLabel: String
    ): LocalProfileEntity {
        dao.deactivateAllProfiles()
        if (parsed.avatarBytes != null && parsed.avatarBytes.isNotEmpty()) {
            writeAvatarBytes(parsed.profile.id, parsed.avatarBytes)
        }
        val restored = parsed.profile.copy(
            avatarToken = if (parsed.avatarBytes != null && parsed.avatarBytes.isNotEmpty()) {
                "local:avatar"
            } else {
                parsed.profile.avatarToken
            },
            updatedAtEpochMs = now,
            isActive = true
        )
        dao.upsertProfile(restored)
        dao.deleteAllWatchlistForProfile(restored.id)
        dao.deleteAllHistoryForProfile(restored.id)
        dao.deleteAllActivityLogsForProfile(restored.id)

        if (parsed.watchlist.isNotEmpty()) {
            dao.upsertWatchlistItems(parsed.watchlist.map { it.copy(profileId = restored.id) })
        }
        if (parsed.watchHistory.isNotEmpty()) {
            dao.upsertHistoryItems(parsed.watchHistory.map { it.copy(profileId = restored.id) })
        }
        if (parsed.activityLogs.isNotEmpty()) {
            dao.insertActivityLogs(parsed.activityLogs.map { it.copy(profileId = restored.id) })
        }
        dao.upsertSettings(
            AppSettingsEntity(
                id = 1,
                onboardingCompleted = true,
                activeProfileId = restored.id,
                updatedAtEpochMs = now
            )
        )
        dao.insertActivityLog(
            ActivityLogEntity(
                id = UUID.randomUUID().toString(),
                profileId = restored.id,
                eventType = eventLabel,
                targetSlug = restored.id,
                targetTitle = restored.displayName,
                detail = "Perfil restaurado automáticamente en el dispositivo",
                occurredAtEpochMs = now
            )
        )
        return restored
    }

    private suspend fun mergeLegacyIntoProfile(
        profileId: String,
        legacyWatchlist: List<LocalWatchlistEntry>,
        legacyHistory: List<LocalProgressEntry>
    ) {
        if (legacyWatchlist.isEmpty() && legacyHistory.isEmpty()) return
        val existingWatchlist = dao.getWatchlistForProfile(profileId).map { it.slug }.toSet()
        val newWatchlist = legacyWatchlist
            .filter { it.slug.isNotBlank() && it.slug !in existingWatchlist }
            .map {
                WatchlistEntity(
                    profileId = profileId,
                    slug = it.slug,
                    title = it.title,
                    posterUrl = it.posterUrl,
                    contentType = it.contentType,
                    year = it.year,
                    isFavorite = true,
                    savedAtEpochMs = it.savedAtEpochMs.takeIf { ts -> ts > 0L } ?: System.currentTimeMillis()
                )
            }
        if (newWatchlist.isNotEmpty()) {
            dao.upsertWatchlistItems(newWatchlist)
        }

        val existingHistory = dao.getWatchHistoryForProfile(profileId).associateBy { it.doramaSlug }
        val newHistory = legacyHistory.mapNotNull { entry ->
            val current = existingHistory[entry.doramaSlug]
            if (current == null || entry.updatedAtEpochMs > current.updatedAtEpochMs) {
                WatchHistoryEntity(
                    profileId = profileId,
                    doramaSlug = entry.doramaSlug,
                    doramaTitle = entry.doramaTitle,
                    posterUrl = entry.posterUrl,
                    episodeSlug = entry.episodeSlug,
                    episodeTitle = entry.episodeTitle,
                    seasonNumber = entry.seasonNumber,
                    episodeNumber = entry.episodeNumber,
                    positionMs = entry.positionMs,
                    durationMs = entry.durationMs,
                    updatedAtEpochMs = entry.updatedAtEpochMs
                )
            } else {
                null
            }
        }
        if (newHistory.isNotEmpty()) {
            dao.upsertHistoryItems(newHistory)
        }
    }

    suspend fun createInitialProfile(
        requestedName: String = "",
        markFreshLaunchNotice: Boolean = false
    ): LocalProfileEntity =
        withContext(Dispatchers.IO) {
            val cleanName = requestedName.trim().take(40).ifBlank { "Mi Perfil" }
            val now = System.currentTimeMillis()

            val resultProfile = database.withTransaction {
                // Guard against duplicate creation if a profile already exists or was restored
                val existing = dao.getAllProfiles()
                if (existing.isNotEmpty()) {
                    val active = existing.firstOrNull { it.isActive } ?: existing.first()
                    dao.deactivateAllProfiles()
                    dao.activateProfile(active.id, now)
                    dao.upsertSettings(
                        AppSettingsEntity(
                            id = 1,
                            onboardingCompleted = true,
                            activeProfileId = active.id,
                            updatedAtEpochMs = now
                        )
                    )
                    return@withTransaction active
                }

                val newId = UUID.randomUUID().toString()
                val newProfile = LocalProfileEntity(
                    id = newId,
                    displayName = cleanName,
                    avatarToken = "preset:violet_moon",
                    preferredAudio = "sub",
                    autoSkipIntro = true,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                    isActive = true
                )
                dao.upsertProfile(newProfile)
                dao.upsertSettings(
                    AppSettingsEntity(
                        id = 1,
                        onboardingCompleted = true,
                        activeProfileId = newId,
                        updatedAtEpochMs = now
                    )
                )
                dao.insertActivityLog(
                    ActivityLogEntity(
                        id = UUID.randomUUID().toString(),
                        profileId = newId,
                        eventType = "PROFILE_CREATED",
                        targetSlug = newId,
                        targetTitle = cleanName,
                        detail = "Perfil local creado con identificador único",
                        occurredAtEpochMs = now
                    )
                )
                if (markFreshLaunchNotice && !snapshotPrefs.getBoolean(KEY_WELCOME_NOTICE_SEEN, false)) {
                    _needsFirstLaunchNotice.value = true
                }
                newProfile
            }
            scheduleDeviceMirrorSync(immediate = true)
            resultProfile
        }

    suspend fun updateProfile(
        displayName: String,
        selectedAvatarToken: String?,
        pickedImageUri: Uri?
    ): Result<LocalProfileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val active = dao.getActiveProfile()
                ?: throw IllegalStateException("No hay un perfil local activo.")
            val cleanName = displayName.trim().take(40)
            if (cleanName.length < 2) {
                throw IllegalArgumentException("El nombre debe tener al menos 2 caracteres.")
            }

            var finalToken = selectedAvatarToken
            if (pickedImageUri != null) {
                saveCompressedAvatar(active.id, pickedImageUri)
                finalToken = "local:avatar"
            } else if (selectedAvatarToken != null && selectedAvatarToken != "local:avatar") {
                deleteLocalAvatarFile(active.id)
            }

            val now = System.currentTimeMillis()
            val updated = active.copy(
                displayName = cleanName,
                avatarToken = finalToken,
                updatedAtEpochMs = now
            )
            database.withTransaction {
                dao.upsertProfile(updated)
                dao.upsertSettings(
                    AppSettingsEntity(
                        id = 1,
                        onboardingCompleted = true,
                        activeProfileId = updated.id,
                        updatedAtEpochMs = now
                    )
                )
            }
            updated.also {
                scheduleDeviceMirrorSync()
            }
        }
    }

    suspend fun setPreferredAudio(audio: String) = withContext(Dispatchers.IO) {
        val active = dao.getActiveProfile() ?: run {
            ensureRestoredAndMigrated()
            dao.getActiveProfile()
        } ?: return@withContext
        val cleanAudio = if (audio == "lat") "lat" else "sub"
        val now = System.currentTimeMillis()
        database.withTransaction {
            dao.upsertProfile(active.copy(preferredAudio = cleanAudio, updatedAtEpochMs = now))
        }
        scheduleDeviceMirrorSync()
    }

    suspend fun setAutoSkipIntro(enabled: Boolean) = withContext(Dispatchers.IO) {
        val active = dao.getActiveProfile() ?: return@withContext
        val now = System.currentTimeMillis()
        database.withTransaction {
            dao.upsertProfile(active.copy(autoSkipIntro = enabled, updatedAtEpochMs = now))
        }
        scheduleDeviceMirrorSync()
    }

    suspend fun toggleWatchlist(item: DoramaSummary): Boolean = withContext(Dispatchers.IO) {
        val active = dao.getActiveProfile() ?: return@withContext false
        val now = System.currentTimeMillis()
        database.withTransaction {
            val existing = dao.getWatchlistItem(active.id, item.slug)
            if (existing != null) {
                dao.deleteWatchlistItem(active.id, item.slug)
                dao.insertActivityLog(
                    ActivityLogEntity(
                        id = UUID.randomUUID().toString(),
                        profileId = active.id,
                        eventType = "REMOVED_FAVORITE",
                        targetSlug = item.slug,
                        targetTitle = item.title,
                        detail = "Quitado de Mi Lista",
                        occurredAtEpochMs = now
                    )
                )
                false
            } else {
                dao.upsertWatchlistItem(
                    WatchlistEntity(
                        profileId = active.id,
                        slug = item.slug,
                        title = item.title,
                        posterUrl = item.posterUrl,
                        contentType = item.contentType,
                        year = item.year,
                        isFavorite = true,
                        savedAtEpochMs = now
                    )
                )
                dao.insertActivityLog(
                    ActivityLogEntity(
                        id = UUID.randomUUID().toString(),
                        profileId = active.id,
                        eventType = "ADDED_FAVORITE",
                        targetSlug = item.slug,
                        targetTitle = item.title,
                        detail = "Guardado en Mi Lista y Favoritos",
                        occurredAtEpochMs = now
                    )
                )
                true
            }
        }.also {
            scheduleDeviceMirrorSync()
        }
    }

    suspend fun saveWatchProgress(entry: LocalProgressEntry) = withContext(Dispatchers.IO) {
        val nowWall = System.currentTimeMillis()
        val sameEpisode = entry.episodeSlug == lastSavedEpisodeSlug
        val smallDelta = kotlin.math.abs(entry.positionMs - lastSavedPositionMs) < 15_000L
        if (sameEpisode && smallDelta && (nowWall - lastSavedWallMs) < 30_000L) {
            return@withContext
        }

        val active = dao.getActiveProfile() ?: return@withContext
        val now = entry.updatedAtEpochMs.takeIf { it > 0L } ?: nowWall
        lastSavedEpisodeSlug = entry.episodeSlug
        lastSavedPositionMs = entry.positionMs
        lastSavedWallMs = nowWall

        database.withTransaction {
            dao.upsertHistoryItem(
                WatchHistoryEntity(
                    profileId = active.id,
                    doramaSlug = entry.doramaSlug,
                    doramaTitle = entry.doramaTitle,
                    posterUrl = entry.posterUrl,
                    episodeSlug = entry.episodeSlug,
                    episodeTitle = entry.episodeTitle,
                    seasonNumber = entry.seasonNumber,
                    episodeNumber = entry.episodeNumber,
                    positionMs = entry.positionMs,
                    durationMs = entry.durationMs,
                    updatedAtEpochMs = now
                )
            )
            dao.insertActivityLog(
                ActivityLogEntity(
                    id = "${active.id}_${entry.episodeSlug}",
                    profileId = active.id,
                    eventType = "WATCHED_EPISODE",
                    targetSlug = entry.episodeSlug,
                    targetTitle = entry.episodeTitle,
                    detail = "${entry.doramaTitle} (${entry.seasonNumber}x${entry.episodeNumber})",
                    occurredAtEpochMs = now
                )
            )
        }
        scheduleDeviceMirrorSync(delayMs = 45_000L)
    }

    suspend fun exportBackupToUri(uri: Uri, format: BackupFormat): Result<ExportResultSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bundle = prepareExportBundle(format)
                appContext.contentResolver.openOutputStream(uri)?.use { os ->
                    LixdoraBackupManager.writeBackupToStream(
                        output = os,
                        format = format,
                        jsonPayload = bundle.jsonPayload,
                        avatarBytes = bundle.avatarBytes
                    )
                } ?: throw IllegalStateException("No se pudo abrir la ubicación elegida para guardar.")

                logBackupEvent(bundle.profile.id, "BACKUP_EXPORTED", "Respaldo ${format.name} guardado")
                bundle.summary.copy(destinationLabel = uri.lastPathSegment ?: "Archivo seleccionado")
            }
        }

    suspend fun exportBackupToPublicDownloads(format: BackupFormat): Result<ExportResultSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bundle = prepareExportBundle(format)
                val fileName = LixdoraBackupManager.suggestedFileName(format)
                val savedLabel = LixdoraBackupManager.saveToPublicDownloads(
                    context = appContext,
                    fileName = fileName,
                    format = format,
                    jsonPayload = bundle.jsonPayload,
                    avatarBytes = bundle.avatarBytes
                ).getOrThrow()

                logBackupEvent(bundle.profile.id, "BACKUP_EXPORTED", "Guardado en $savedLabel")
                bundle.summary.copy(destinationLabel = savedLabel)
            }
        }

    suspend fun inspectBackupUri(uri: Uri): Result<ParsedLixdoraBackup> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawBytes = appContext.contentResolver.openInputStream(uri)?.use { input ->
                    input.readBytes()
                } ?: throw IllegalStateException("No se pudo leer el archivo seleccionado.")
                LixdoraBackupManager.parseAndValidateBackup(rawBytes).getOrThrow()
            }
        }

    suspend fun inspectBackupBytes(rawBytes: ByteArray): Result<ParsedLixdoraBackup> =
        withContext(Dispatchers.IO) {
            LixdoraBackupManager.parseAndValidateBackup(rawBytes)
        }

    suspend fun importBackup(
        parsed: ParsedLixdoraBackup,
        mode: ImportMode
    ): Result<LocalProfileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            database.withTransaction {
                val currentActive = dao.getActiveProfile()
                val effectiveProfile = when {
                    currentActive == null || mode == ImportMode.REPLACE -> {
                        // Preserve original UUID from backup
                        dao.deactivateAllProfiles()
                        if (parsed.avatarBytes != null && parsed.avatarBytes.isNotEmpty()) {
                            writeAvatarBytes(parsed.profile.id, parsed.avatarBytes)
                        }
                        val restored = parsed.profile.copy(
                            avatarToken = if (parsed.avatarBytes != null && parsed.avatarBytes.isNotEmpty()) {
                                "local:avatar"
                            } else {
                                parsed.profile.avatarToken
                            },
                            updatedAtEpochMs = now,
                            isActive = true
                        )
                        dao.upsertProfile(restored)
                        dao.deleteAllWatchlistForProfile(restored.id)
                        dao.deleteAllHistoryForProfile(restored.id)
                        dao.deleteAllActivityLogsForProfile(restored.id)

                        if (parsed.watchlist.isNotEmpty()) {
                            dao.upsertWatchlistItems(parsed.watchlist.map { it.copy(profileId = restored.id) })
                        }
                        if (parsed.watchHistory.isNotEmpty()) {
                            dao.upsertHistoryItems(parsed.watchHistory.map { it.copy(profileId = restored.id) })
                        }
                        if (parsed.activityLogs.isNotEmpty()) {
                            dao.insertActivityLogs(parsed.activityLogs.map { it.copy(profileId = restored.id) })
                        }
                        restored
                    }

                    else -> {
                        // MERGE: keep active profile UUID (or same UUID if matched) and merge without duplicates
                        val targetId = currentActive.id
                        val existingWatchlist = dao.getWatchlistForProfile(targetId).associateBy { it.slug }
                        val toUpsertWatchlist = parsed.watchlist.mapNotNull { item ->
                            val cur = existingWatchlist[item.slug]
                            if (cur == null) {
                                item.copy(profileId = targetId)
                            } else if (item.savedAtEpochMs > cur.savedAtEpochMs) {
                                cur.copy(
                                    isFavorite = cur.isFavorite || item.isFavorite,
                                    savedAtEpochMs = item.savedAtEpochMs
                                )
                            } else {
                                null
                            }
                        }
                        if (toUpsertWatchlist.isNotEmpty()) {
                            dao.upsertWatchlistItems(toUpsertWatchlist)
                        }

                        val existingHistory = dao.getWatchHistoryForProfile(targetId).associateBy { it.doramaSlug }
                        val toUpsertHistory = parsed.watchHistory.mapNotNull { entry ->
                            val cur = existingHistory[entry.doramaSlug]
                            if (cur == null || entry.updatedAtEpochMs > cur.updatedAtEpochMs) {
                                entry.copy(profileId = targetId)
                            } else {
                                null
                            }
                        }
                        if (toUpsertHistory.isNotEmpty()) {
                            dao.upsertHistoryItems(toUpsertHistory)
                        }

                        val existingLogIds = dao.getActivityLogsForProfile(targetId).map { it.id }.toSet()
                        val toInsertLogs = parsed.activityLogs
                            .filter { it.id !in existingLogIds }
                            .map { it.copy(profileId = targetId) }
                        if (toInsertLogs.isNotEmpty()) {
                            dao.insertActivityLogs(toInsertLogs)
                        }

                        if (parsed.avatarBytes != null && getAvatarFile(targetId) == null) {
                            writeAvatarBytes(targetId, parsed.avatarBytes)
                        }

                        val mergedProfile = currentActive.copy(
                            updatedAtEpochMs = now,
                            isActive = true
                        )
                        dao.upsertProfile(mergedProfile)
                        mergedProfile
                    }
                }

                dao.upsertSettings(
                    AppSettingsEntity(
                        id = 1,
                        onboardingCompleted = true,
                        activeProfileId = effectiveProfile.id,
                        updatedAtEpochMs = now
                    )
                )
                dao.insertActivityLog(
                    ActivityLogEntity(
                        id = UUID.randomUUID().toString(),
                        profileId = effectiveProfile.id,
                        eventType = "BACKUP_IMPORTED",
                        targetSlug = parsed.profile.id,
                        targetTitle = parsed.profile.displayName,
                        detail = if (mode == ImportMode.REPLACE) "Perfil restaurado (${parsed.profile.id.take(8)})" else "Datos fusionados sin duplicados",
                        occurredAtEpochMs = now
                    )
                )
                effectiveProfile
            }.also {
                markFirstLaunchNoticeSeen()
                scheduleDeviceMirrorSync(immediate = true)
            }
        }
    }

    private fun readSnapshotBackupFromPrefs(): ParsedLixdoraBackup? {
        val raw = snapshotPrefs.getString(KEY_SNAPSHOT_JSON, null)?.takeIf { it.isNotBlank() } ?: return null
        return LixdoraBackupManager.parseAndValidateBackup(raw.toByteArray(Charsets.UTF_8)).getOrNull()
    }

    private fun scheduleDeviceMirrorSync(immediate: Boolean = false, delayMs: Long = 1_500L) {
        mirrorJob?.cancel()
        mirrorJob = mirrorScope.launch {
            if (!immediate) delay(delayMs)
            runCatching {
                val bundle = prepareExportBundle(BackupFormat.JSON, prettyPrint = false)
                val fingerprint = "${bundle.profile.id}:${bundle.summary.watchlistCount}:${bundle.summary.historyCount}:${bundle.summary.activityCount}:${bundle.profile.displayName}:${bundle.profile.preferredAudio}:${bundle.jsonPayload.length}"
                if (!immediate && fingerprint == lastMirroredKey) return@runCatching
                lastMirroredKey = fingerprint
                snapshotPrefs.edit().putString(KEY_SNAPSHOT_JSON, bundle.jsonPayload).apply()
                LixdoraBackupManager.upsertAutoBackupToDownloads(appContext, bundle.jsonPayload)
            }.onFailure { err ->
                Log.w(TAG, "Auto-mirror sync skipped", err)
            }
        }
    }

    private data class ExportBundle(
        val profile: LocalProfileEntity,
        val jsonPayload: String,
        val avatarBytes: ByteArray?,
        val summary: ExportResultSummary
    )

    private suspend fun prepareExportBundle(
        format: BackupFormat,
        prettyPrint: Boolean = true
    ): ExportBundle {
        val profile = dao.getActiveProfile()
            ?: throw IllegalStateException("Crea tu perfil primero para poder exportarlo.")
        val watchlist = dao.getWatchlistForProfile(profile.id)
        val history = dao.getWatchHistoryForProfile(profile.id)
        val logs = dao.getActivityLogsForProfile(profile.id)
        val avatarBytes = getAvatarFile(profile.id)?.takeIf { it.exists() }?.readBytes()

        val jsonPayload = LixdoraBackupManager.buildBackupJson(
            profile = profile,
            watchlist = watchlist,
            watchHistory = history,
            activityLogs = logs,
            avatarBytes = avatarBytes,
            prettyPrint = prettyPrint
        )

        return ExportBundle(
            profile = profile,
            jsonPayload = jsonPayload,
            avatarBytes = avatarBytes,
            summary = ExportResultSummary(
                format = format,
                watchlistCount = watchlist.size,
                historyCount = history.size,
                activityCount = logs.size,
                destinationLabel = ""
            )
        )
    }

    private suspend fun logBackupEvent(profileId: String, type: String, detail: String) {
        dao.insertActivityLog(
            ActivityLogEntity(
                id = UUID.randomUUID().toString(),
                profileId = profileId,
                eventType = type,
                targetSlug = profileId,
                targetTitle = "Respaldo Lixdora",
                detail = detail,
                occurredAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    private fun saveCompressedAvatar(profileId: String, sourceUri: Uri) {
        val bytes = appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
            val decoded = BitmapFactory.decodeStream(input)
                ?: throw IllegalStateException("No se pudo leer la imagen seleccionada.")
            val maxSide = 320
            val scale = minOf(
                maxSide.toFloat() / decoded.width.coerceAtLeast(1),
                maxSide.toFloat() / decoded.height.coerceAtLeast(1),
                1.0f
            )
            val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (scale < 1.0f) {
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            } else {
                decoded
            }
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos)
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            baos.toByteArray()
        } ?: throw IllegalStateException("No se pudo abrir la imagen seleccionada.")

        writeAvatarBytes(profileId, bytes)
    }

    private fun writeAvatarBytes(profileId: String, bytes: ByteArray) {
        if (!avatarsDir.exists()) avatarsDir.mkdirs()
        val target = File(avatarsDir, "$profileId.jpg")
        FileOutputStream(target).use { out ->
            out.write(bytes)
            out.flush()
        }
    }

    private fun deleteLocalAvatarFile(profileId: String) {
        val target = File(avatarsDir, "$profileId.jpg")
        if (target.exists()) target.delete()
    }

    companion object {
        private const val TAG = "LocalProfileRepo"
        internal const val SNAPSHOT_PREFS_NAME = "lixdora_auto_snapshot_prefs"
        internal const val KEY_SNAPSHOT_JSON = "snapshot_json"
        internal const val KEY_WELCOME_NOTICE_SEEN = "welcome_notice_seen"
        private const val KEY_LEGACY_MIGRATED = "legacy_migrated"

        @Volatile
        private var INSTANCE: LocalProfileRepository? = null

        fun getInstance(context: Context): LocalProfileRepository {
            return INSTANCE ?: synchronized(this) {
                val appCtx = context.applicationContext
                INSTANCE ?: LocalProfileRepository(
                    appContext = appCtx,
                    database = LixdoraDatabase.getInstance(appCtx),
                    legacyGuestStore = GuestPreferencesStore(appCtx)
                ).also { INSTANCE = it }
            }
        }

        fun createForTesting(
            context: Context,
            database: LixdoraDatabase,
            legacyGuestStore: GuestPreferencesStore
        ): LocalProfileRepository {
            return LocalProfileRepository(context.applicationContext, database, legacyGuestStore)
        }
    }
}
