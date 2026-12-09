package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.GuestPreferencesStore
import com.example.data.local.LocalProfileRepository
import com.example.data.local.backup.BackupFormat
import com.example.data.local.backup.ImportMode
import com.example.data.local.backup.LixdoraBackupManager
import com.example.data.local.db.AppSettingsEntity
import com.example.data.local.db.LixdoraDatabase
import com.example.data.local.db.LocalProfileEntity
import com.example.data.local.db.WatchlistEntity
import com.example.model.DoramaSummary
import com.example.model.LocalProgressEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalProfileBackupTest {

    private lateinit var context: Context
    private lateinit var db: LixdoraDatabase
    private lateinit var guestStore: GuestPreferencesStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(LocalProfileRepository.SNAPSHOT_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        db = Room.inMemoryDatabaseBuilder(context, LixdoraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        guestStore = GuestPreferencesStore(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `first launch creates UUID profile and second launch skips welcome without duplicates`() = runBlocking {
        val repo1 = LocalProfileRepository.createForTesting(context, db, guestStore)
        repo1.initialize()

        assertFalse(repo1.onboardingCompleted.first())
        val created = repo1.createInitialProfile("Lilyx")
        val parsedUuid = UUID.fromString(created.id)
        assertNotNull(parsedUuid)
        assertTrue(repo1.onboardingCompleted.first())

        // Simulate reopening the app with a fresh repository instance reading the same DB
        val repo2 = LocalProfileRepository.createForTesting(context, db, guestStore)
        repo2.initialize()
        assertTrue(repo2.onboardingCompleted.first())
        val restored = repo2.activeProfile.first()
        assertNotNull(restored)
        assertEquals(created.id, restored?.id)
        assertEquals("Lilyx", restored?.displayName)

        // Attempt to call createInitialProfile again must NOT duplicate or change UUID
        val secondAttempt = repo2.createInitialProfile("Otra")
        assertEquals(created.id, secondAttempt.id)
        assertEquals(1, db.lixdoraDao().getAllProfiles().size)
    }

    @Test
    fun `restored database from Auto Backup recovers existing profile and bypasses welcome screen`() = runBlocking {
        val originalUuid = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        // Simulate DB restored by Android Auto Backup with profile + watchlist, even if settings wasn't flagged
        db.lixdoraDao().upsertProfile(
            LocalProfileEntity(
                id = originalUuid,
                displayName = "Perfil Restaurado",
                avatarToken = "preset:sakura_star",
                preferredAudio = "lat",
                autoSkipIntro = true,
                createdAtEpochMs = now - 10_000L,
                updatedAtEpochMs = now,
                isActive = false
            )
        )
        db.lixdoraDao().upsertSettings(AppSettingsEntity(id = 1, onboardingCompleted = false, activeProfileId = null))
        db.lixdoraDao().upsertWatchlistItem(
            WatchlistEntity(
                profileId = originalUuid,
                slug = "goblin",
                title = "Goblin",
                posterUrl = "",
                contentType = "dorama",
                year = "2016",
                isFavorite = true,
                savedAtEpochMs = now
            )
        )

        val repo = LocalProfileRepository.createForTesting(context, db, guestStore)
        repo.initialize()

        assertTrue(repo.onboardingCompleted.first())
        val active = repo.activeProfile.first()
        assertNotNull(active)
        assertEquals(originalUuid, active?.id)
        assertEquals("lat", active?.preferredAudio)
        assertEquals(1, repo.watchlist.first().size)
        assertEquals("goblin", repo.watchlist.first().first().slug)
    }

    @Test
    fun `export JSON and ZIP validate checksum, reject tampering, merge without duplicates, and replace keeping original UUID`() = runBlocking {
        val repo = LocalProfileRepository.createForTesting(context, db, guestStore)
        repo.initialize()
        val originalProfile = repo.createInitialProfile("KDrama Fan")
        repo.setPreferredAudio("lat")
        repo.toggleWatchlist(DoramaSummary(slug = "vincenzo", title = "Vincenzo", posterUrl = "", year = "2021"))
        repo.saveWatchProgress(
            LocalProgressEntry(
                doramaSlug = "vincenzo",
                doramaTitle = "Vincenzo",
                posterUrl = "",
                episodeSlug = "vincenzo-1x4",
                episodeTitle = "Vincenzo 1x4",
                seasonNumber = 1,
                episodeNumber = 4,
                positionMs = 120_000L,
                durationMs = 3_600_000L,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )

        val dao = db.lixdoraDao()
        val exportedJson = LixdoraBackupManager.buildBackupJson(
            profile = dao.getActiveProfile()!!,
            watchlist = dao.getWatchlistForProfile(originalProfile.id),
            watchHistory = dao.getWatchHistoryForProfile(originalProfile.id),
            activityLogs = dao.getActivityLogsForProfile(originalProfile.id),
            avatarBytes = byteArrayOf(1, 2, 3, 4)
        )

        // 1. Validate JSON backup
        val parsedJson = LixdoraBackupManager.parseAndValidateBackup(exportedJson.toByteArray(Charsets.UTF_8))
        assertTrue(parsedJson.isSuccess)
        assertEquals(originalProfile.id, parsedJson.getOrThrow().profile.id)
        assertEquals(1, parsedJson.getOrThrow().watchlist.size)
        assertEquals(1, parsedJson.getOrThrow().watchHistory.size)

        // 2. Validate ZIP backup round-trip
        val zipOut = ByteArrayOutputStream()
        LixdoraBackupManager.writeBackupToStream(zipOut, BackupFormat.ZIP, exportedJson, byteArrayOf(1, 2, 3, 4))
        val parsedZip = LixdoraBackupManager.parseAndValidateBackup(zipOut.toByteArray())
        assertTrue(parsedZip.isSuccess)
        assertEquals(originalProfile.id, parsedZip.getOrThrow().profile.id)

        // 3. Reject corrupted / tampered JSON
        val tampered = exportedJson.replace("KDrama Fan", "Alterado")
        val parsedTampered = LixdoraBackupManager.parseAndValidateBackup(tampered.toByteArray(Charsets.UTF_8))
        assertTrue(parsedTampered.isFailure)

        // 4. Test MERGE & REPLACE into a fresh DB (simulating reinstall + new profile)
        val freshDb = Room.inMemoryDatabaseBuilder(context, LixdoraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val freshRepo = LocalProfileRepository.createForTesting(context, freshDb, guestStore)
            freshRepo.initialize()
            val tempProfile = freshRepo.createInitialProfile("Temp")
            freshRepo.toggleWatchlist(DoramaSummary(slug = "crash-landing", title = "Aterrizaje", posterUrl = ""))

            // Merge keeps Temp UUID, adds vincenzo without duplicating anything
            val mergeResult = freshRepo.importBackup(parsedZip.getOrThrow(), ImportMode.MERGE)
            assertTrue(mergeResult.isSuccess)
            assertEquals(tempProfile.id, mergeResult.getOrThrow().id)
            assertEquals(2, freshRepo.watchlist.first().size)

            // Replace restores original profile UUID and exact backup state
            val replaceResult = freshRepo.importBackup(parsedZip.getOrThrow(), ImportMode.REPLACE)
            assertTrue(replaceResult.isSuccess)
            assertEquals(originalProfile.id, replaceResult.getOrThrow().id)
            assertEquals("KDrama Fan", replaceResult.getOrThrow().displayName)
            assertEquals("lat", replaceResult.getOrThrow().preferredAudio)
            assertEquals(1, freshRepo.watchlist.first().size)
            assertEquals("vincenzo", freshRepo.watchlist.first().first().slug)
            assertEquals(1, freshRepo.history.first().size)
        } finally {
            freshDb.close()
        }
    }

    @Test
    fun `empty Room database automatically restores profile and watchlist from SharedPreferences auto snapshot`() = runBlocking {
        val originalId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val profile = LocalProfileEntity(
            id = originalId,
            displayName = "Reinstalado",
            avatarToken = "preset:neon_spark",
            preferredAudio = "lat",
            autoSkipIntro = true,
            createdAtEpochMs = now - 5_000L,
            updatedAtEpochMs = now,
            isActive = true
        )
        val watchlist = listOf(
            WatchlistEntity(
                profileId = originalId,
                slug = "goblin",
                title = "Goblin",
                posterUrl = "",
                contentType = "dorama",
                year = "2016",
                isFavorite = true,
                savedAtEpochMs = now
            )
        )
        val snapshotJson = LixdoraBackupManager.buildBackupJson(
            profile = profile,
            watchlist = watchlist,
            watchHistory = emptyList(),
            activityLogs = emptyList(),
            avatarBytes = null
        )
        context.getSharedPreferences(LocalProfileRepository.SNAPSHOT_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(LocalProfileRepository.KEY_SNAPSHOT_JSON, snapshotJson)
            .commit()

        val repo = LocalProfileRepository.createForTesting(context, db, guestStore)
        repo.initialize()

        assertTrue(repo.onboardingCompleted.first())
        val active = repo.activeProfile.first()
        assertNotNull(active)
        assertEquals(originalId, active?.id)
        assertEquals("Reinstalado", active?.displayName)
        assertEquals(1, repo.watchlist.first().size)
        assertEquals("goblin", repo.watchlist.first().first().slug)
    }
}
