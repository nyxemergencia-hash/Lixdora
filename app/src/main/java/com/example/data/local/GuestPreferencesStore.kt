package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.DoramaSummary
import com.example.model.LocalProgressEntry
import com.example.model.LocalWatchlistEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.lixdoraDataStore: DataStore<Preferences> by preferencesDataStore(name = "lixdora_guest_prefs")

class GuestPreferencesStore(private val context: Context) {

    private object Keys {
        val GUEST_MODE = booleanPreferencesKey("guest_mode_enabled")
        val WATCHLIST_JSON = stringPreferencesKey("guest_watchlist_json")
        val HISTORY_JSON = stringPreferencesKey("guest_history_json")
        val PREFERRED_AUDIO = stringPreferencesKey("preferred_audio")
    }

    val isGuestMode: Flow<Boolean> = context.lixdoraDataStore.data.map { prefs ->
        prefs[Keys.GUEST_MODE] ?: false
    }

    val preferredAudio: Flow<String> = context.lixdoraDataStore.data.map { prefs ->
        prefs[Keys.PREFERRED_AUDIO] ?: "sub"
    }

    val guestWatchlist: Flow<List<LocalWatchlistEntry>> = context.lixdoraDataStore.data.map { prefs ->
        parseWatchlist(prefs[Keys.WATCHLIST_JSON].orEmpty())
    }

    val guestHistory: Flow<List<LocalProgressEntry>> = context.lixdoraDataStore.data.map { prefs ->
        parseHistory(prefs[Keys.HISTORY_JSON].orEmpty())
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

    suspend fun toggleWatchlist(item: DoramaSummary): Boolean {
        var added = false
        context.lixdoraDataStore.edit { prefs ->
            val current = parseWatchlist(prefs[Keys.WATCHLIST_JSON].orEmpty()).toMutableList()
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
            prefs[Keys.WATCHLIST_JSON] = encodeWatchlist(current)
        }
        return added
    }

    suspend fun saveHistory(entry: LocalProgressEntry) {
        context.lixdoraDataStore.edit { prefs ->
            val current = parseHistory(prefs[Keys.HISTORY_JSON].orEmpty()).toMutableList()
            current.removeAll { it.doramaSlug == entry.doramaSlug }
            current.add(0, entry)
            prefs[Keys.HISTORY_JSON] = encodeHistory(current.take(30))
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
