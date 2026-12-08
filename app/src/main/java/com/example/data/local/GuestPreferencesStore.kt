package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.DoramaSummary
import com.example.model.LocalProgressEntry
import com.example.model.LocalWatchlistEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

private val Context.lixdoraDataStore: DataStore<Preferences> by preferencesDataStore(name = "lixdora_guest_prefs")

class GuestPreferencesStore(private val context: Context) {

    private object Keys {
        val GUEST_MODE = booleanPreferencesKey("guest_mode_enabled")
        val WATCHLIST_JSON = stringPreferencesKey("guest_watchlist_json")
        val HISTORY_JSON = stringPreferencesKey("guest_history_json")
        val PREFERRED_AUDIO = stringPreferencesKey("preferred_audio")
    }

    private fun avatarKey(uid: String) = stringPreferencesKey("avatar_path_$uid")
    private fun watchlistKey(uid: String?) =
        if (uid.isNullOrBlank()) Keys.WATCHLIST_JSON else stringPreferencesKey("watchlist_$uid")

    private fun historyKey(uid: String?) =
        if (uid.isNullOrBlank()) Keys.HISTORY_JSON else stringPreferencesKey("history_$uid")

    val isGuestMode: Flow<Boolean> = context.lixdoraDataStore.data.map { prefs ->
        prefs[Keys.GUEST_MODE] ?: false
    }

    val preferredAudio: Flow<String> = context.lixdoraDataStore.data.map { prefs ->
        prefs[Keys.PREFERRED_AUDIO] ?: "sub"
    }

    fun observeWatchlist(uid: String?): Flow<List<LocalWatchlistEntry>> =
        context.lixdoraDataStore.data.map { prefs ->
            parseWatchlist(prefs[watchlistKey(uid)].orEmpty())
        }

    fun observeHistory(uid: String?): Flow<List<LocalProgressEntry>> =
        context.lixdoraDataStore.data.map { prefs ->
            parseHistory(prefs[historyKey(uid)].orEmpty())
        }

    fun observeLocalAvatar(uid: String?): Flow<String?> = context.lixdoraDataStore.data.map { prefs ->
        if (uid.isNullOrBlank()) null else prefs[avatarKey(uid)]
    }

    suspend fun saveLocalAvatar(uid: String, sourceUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val targetFile = File(context.filesDir, "avatar_${uid}_${System.currentTimeMillis()}.jpg")
            context.filesDir.listFiles()
                ?.filter { it.name.startsWith("avatar_${uid}_") }
                ?.forEach { it.delete() }

            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                val decoded = BitmapFactory.decodeStream(input)
                    ?: throw IllegalStateException("No se pudo leer la imagen seleccionada")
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
                FileOutputStream(targetFile).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
                }
                if (scaled !== decoded) scaled.recycle()
                decoded.recycle()
            } ?: throw IllegalStateException("No se pudo abrir la imagen")

            val path = targetFile.absolutePath
            context.lixdoraDataStore.edit { prefs ->
                prefs[avatarKey(uid)] = path
            }
            path
        }
    }

    suspend fun clearLocalAvatar(uid: String) {
        withContext(Dispatchers.IO) {
            context.filesDir.listFiles()
                ?.filter { it.name.startsWith("avatar_${uid}_") }
                ?.forEach { it.delete() }
        }
        context.lixdoraDataStore.edit { prefs ->
            prefs.remove(avatarKey(uid))
        }
    }

    suspend fun migrateGuestDataToUser(uid: String): Boolean {
        if (uid.isBlank()) return false
        var migrated = false
        context.lixdoraDataStore.edit { prefs ->
            val guestW = parseWatchlist(prefs[Keys.WATCHLIST_JSON].orEmpty())
            val guestH = parseHistory(prefs[Keys.HISTORY_JSON].orEmpty())
            if (guestW.isNotEmpty() || guestH.isNotEmpty()) {
                val userW = parseWatchlist(prefs[watchlistKey(uid)].orEmpty()).toMutableList()
                guestW.forEach { entry ->
                    if (userW.none { it.slug == entry.slug }) {
                        userW.add(entry)
                    }
                }
                prefs[watchlistKey(uid)] = encodeWatchlist(userW)

                val userH = parseHistory(prefs[historyKey(uid)].orEmpty()).toMutableList()
                guestH.forEach { entry ->
                    if (userH.none { it.doramaSlug == entry.doramaSlug }) {
                        userH.add(entry)
                    }
                }
                prefs[historyKey(uid)] = encodeHistory(userH.take(30))

                prefs.remove(Keys.WATCHLIST_JSON)
                prefs.remove(Keys.HISTORY_JSON)
                migrated = true
            }
        }
        return migrated
    }

    suspend fun setGuestMode(enabled: Boolean) {
        context.lixdoraDataStore.edit { prefs ->
            prefs[Keys.GUEST_MODE] = enabled
        }
    }

    suspend fun setPreferredAudio(audio: String) {
        context.lixdoraDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_AUDIO] = audio
        }
    }

    suspend fun toggleWatchlist(uid: String?, item: DoramaSummary): Boolean {
        var added = false
        val key = watchlistKey(uid)
        context.lixdoraDataStore.edit { prefs ->
            val current = parseWatchlist(prefs[key].orEmpty()).toMutableList()
            val idx = current.indexOfFirst { it.slug == item.slug }
            if (idx >= 0) {
                current.removeAt(idx)
                added = false
            } else {
                current.add(
                    0,
                    LocalWatchlistEntry(
                        slug = item.slug,
                        title = item.title,
                        posterUrl = item.posterUrl,
                        contentType = item.contentType,
                        year = item.year,
                        savedAtEpochMs = System.currentTimeMillis()
                    )
                )
                added = true
            }
            prefs[key] = encodeWatchlist(current)
        }
        return added
    }

    suspend fun saveHistory(uid: String?, entry: LocalProgressEntry) {
        val key = historyKey(uid)
        context.lixdoraDataStore.edit { prefs ->
            val current = parseHistory(prefs[key].orEmpty()).toMutableList()
            current.removeAll { it.doramaSlug == entry.doramaSlug }
            current.add(0, entry)
            prefs[key] = encodeHistory(current.take(30))
        }
    }

    private fun parseWatchlist(raw: String): List<LocalWatchlistEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        LocalWatchlistEntry(
                            slug = obj.optString("slug"),
                            title = obj.optString("title"),
                            posterUrl = obj.optString("posterUrl"),
                            contentType = obj.optString("contentType", "dorama"),
                            year = obj.optString("year"),
                            savedAtEpochMs = obj.optLong("savedAtEpochMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeWatchlist(list: List<LocalWatchlistEntry>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("slug", item.slug)
                    put("title", item.title)
                    put("posterUrl", item.posterUrl)
                    put("contentType", item.contentType)
                    put("year", item.year)
                    put("savedAtEpochMs", item.savedAtEpochMs)
                }
            )
        }
        return arr.toString()
    }

    private fun parseHistory(raw: String): List<LocalProgressEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        LocalProgressEntry(
                            doramaSlug = obj.optString("doramaSlug"),
                            doramaTitle = obj.optString("doramaTitle"),
                            posterUrl = obj.optString("posterUrl"),
                            episodeSlug = obj.optString("episodeSlug"),
                            episodeTitle = obj.optString("episodeTitle"),
                            seasonNumber = obj.optInt("seasonNumber", 1),
                            episodeNumber = obj.optInt("episodeNumber", 1),
                            positionMs = obj.optLong("positionMs", 0L),
                            durationMs = obj.optLong("durationMs", 0L),
                            updatedAtEpochMs = obj.optLong("updatedAtEpochMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeHistory(list: List<LocalProgressEntry>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("doramaSlug", item.doramaSlug)
                    put("doramaTitle", item.doramaTitle)
                    put("posterUrl", item.posterUrl)
                    put("episodeSlug", item.episodeSlug)
                    put("episodeTitle", item.episodeTitle)
                    put("seasonNumber", item.seasonNumber)
                    put("episodeNumber", item.episodeNumber)
                    put("positionMs", item.positionMs)
                    put("durationMs", item.durationMs)
                    put("updatedAtEpochMs", item.updatedAtEpochMs)
                }
            )
        }
        return arr.toString()
    }
}
