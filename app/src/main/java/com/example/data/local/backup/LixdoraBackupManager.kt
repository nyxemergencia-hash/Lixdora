package com.example.data.local.backup

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Base64
import com.example.data.local.db.ActivityLogEntity
import com.example.data.local.db.LocalProfileEntity
import com.example.data.local.db.WatchHistoryEntity
import com.example.data.local.db.WatchlistEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class BackupFormat {
    JSON,
    ZIP
}

enum class ImportMode {
    MERGE,
    REPLACE
}

data class ParsedLixdoraBackup(
    val schemaVersion: Int,
    val exportedAtEpochMs: Long,
    val profile: LocalProfileEntity,
    val avatarBytes: ByteArray?,
    val watchlist: List<WatchlistEntity>,
    val watchHistory: List<WatchHistoryEntity>,
    val activityLogs: List<ActivityLogEntity>
)

data class ExportResultSummary(
    val format: BackupFormat,
    val watchlistCount: Int,
    val historyCount: Int,
    val activityCount: Int,
    val destinationLabel: String
)

object LixdoraBackupManager {

    const val FORMAT_ID = "lixdora_profile_backup"
    const val CURRENT_SCHEMA_VERSION = 1
    const val AUTO_BACKUP_FILE_NAME = "lixdora_autoguardado.json"
    private const val MAX_UNCOMPRESSED_BYTES = 5 * 1024 * 1024 // 5 MB

    fun suggestedFileName(format: BackupFormat, nowMs: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(nowMs))
        val ext = if (format == BackupFormat.ZIP) "zip" else "json"
        return "lixdora_respaldo_$stamp.$ext"
    }

    fun buildBackupJson(
        profile: LocalProfileEntity,
        watchlist: List<WatchlistEntity>,
        watchHistory: List<WatchHistoryEntity>,
        activityLogs: List<ActivityLogEntity>,
        avatarBytes: ByteArray?,
        exportedAtEpochMs: Long = System.currentTimeMillis(),
        prettyPrint: Boolean = true
    ): String {
        val avatarBase64 = avatarBytes?.takeIf { it.isNotEmpty() }?.let {
            Base64.encodeToString(it, Base64.NO_WRAP)
        }

        val dedupWatchlist = watchlist.distinctBy { it.slug }
        val dedupHistory = watchHistory.distinctBy { it.doramaSlug }
        val dedupLogs = activityLogs.distinctBy { it.id }

        val checksum = computeChecksum(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            profile = profile,
            watchlist = dedupWatchlist,
            watchHistory = dedupHistory,
            activityLogs = dedupLogs,
            avatarBase64 = avatarBase64
        )

        val root = JSONObject().apply {
            put("format", FORMAT_ID)
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            put("exportedAtEpochMs", exportedAtEpochMs)
            put("checksumSha256", checksum)
            put(
                "profile",
                JSONObject().apply {
                    put("id", profile.id)
                    put("displayName", profile.displayName)
                    put("avatarToken", profile.avatarToken ?: JSONObject.NULL)
                    put("preferredAudio", profile.preferredAudio)
                    put("autoSkipIntro", profile.autoSkipIntro)
                    put("createdAtEpochMs", profile.createdAtEpochMs)
                    put("updatedAtEpochMs", profile.updatedAtEpochMs)
                }
            )
            if (avatarBase64 != null) {
                put("avatarBase64", avatarBase64)
            }
            put(
                "watchlist",
                JSONArray().apply {
                    dedupWatchlist.forEach { item ->
                        put(
                            JSONObject().apply {
                                put("slug", item.slug)
                                put("title", item.title)
                                put("posterUrl", item.posterUrl)
                                put("contentType", item.contentType)
                                put("year", item.year)
                                put("isFavorite", item.isFavorite)
                                put("savedAtEpochMs", item.savedAtEpochMs)
                            }
                        )
                    }
                }
            )
            put(
                "watchHistory",
                JSONArray().apply {
                    dedupHistory.forEach { entry ->
                        put(
                            JSONObject().apply {
                                put("doramaSlug", entry.doramaSlug)
                                put("doramaTitle", entry.doramaTitle)
                                put("posterUrl", entry.posterUrl)
                                put("episodeSlug", entry.episodeSlug)
                                put("episodeTitle", entry.episodeTitle)
                                put("seasonNumber", entry.seasonNumber)
                                put("episodeNumber", entry.episodeNumber)
                                put("positionMs", entry.positionMs)
                                put("durationMs", entry.durationMs)
                                put("updatedAtEpochMs", entry.updatedAtEpochMs)
                            }
                        )
                    }
                }
            )
            put(
                "activityLogs",
                JSONArray().apply {
                    dedupLogs.forEach { log ->
                        put(
                            JSONObject().apply {
                                put("id", log.id)
                                put("eventType", log.eventType)
                                put("targetSlug", log.targetSlug)
                                put("targetTitle", log.targetTitle)
                                put("detail", log.detail)
                                put("occurredAtEpochMs", log.occurredAtEpochMs)
                            }
                        )
                    }
                }
            )
        }

        return if (prettyPrint) root.toString(2) else root.toString()
    }

    fun writeBackupToStream(
        output: OutputStream,
        format: BackupFormat,
        jsonPayload: String,
        avatarBytes: ByteArray?
    ) {
        when (format) {
            BackupFormat.JSON -> {
                output.write(jsonPayload.toByteArray(Charsets.UTF_8))
                output.flush()
            }
            BackupFormat.ZIP -> {
                ZipOutputStream(output).use { zos ->
                    zos.putNextEntry(ZipEntry("backup.json"))
                    zos.write(jsonPayload.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()

                    if (avatarBytes != null && avatarBytes.isNotEmpty()) {
                        zos.putNextEntry(ZipEntry("avatar.jpg"))
                        zos.write(avatarBytes)
                        zos.closeEntry()
                    }
                    zos.finish()
                }
            }
        }
    }

    fun saveToPublicDownloads(
        context: Context,
        fileName: String,
        format: BackupFormat,
        jsonPayload: String,
        avatarBytes: ByteArray?
    ): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Result.failure(
                IllegalStateException("En esta versión de Android usa el selector de carpeta para guardar el respaldo.")
            )
        }
        return runCatching {
            val mimeType = if (format == BackupFormat.ZIP) "application/zip" else "application/json"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Lixdora")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("No se pudo crear el archivo en Descargas/Lixdora")

            try {
                resolver.openOutputStream(itemUri)?.use { os ->
                    writeBackupToStream(os, format, jsonPayload, avatarBytes)
                } ?: throw IllegalStateException("No se pudo escribir el archivo en Descargas/Lixdora")

                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
            } catch (e: Exception) {
                resolver.delete(itemUri, null, null)
                throw e
            }
            "Descargas/Lixdora/$fileName"
        }
    }

    /**
     * Updates a single fixed auto-backup file inside Descargas/Lixdora so user data stays
     * stored on the device even if the app is later uninstalled.
     */
    fun upsertAutoBackupToDownloads(context: Context, jsonPayload: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Result.success(Unit)
        }
        return runCatching {
            val resolver = context.contentResolver
            val relPath = "${Environment.DIRECTORY_DOWNLOADS}/Lixdora/"
            val existingUri = findDownloadsFileUri(context, AUTO_BACKUP_FILE_NAME)

            if (existingUri != null) {
                runCatching {
                    resolver.openOutputStream(existingUri, "wt")?.use { os ->
                        os.write(jsonPayload.toByteArray(Charsets.UTF_8))
                        os.flush()
                    } ?: error("Null output stream")
                    return@runCatching
                }
            }

            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, AUTO_BACKUP_FILE_NAME)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, relPath.trimEnd('/'))
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("No se pudo guardar el respaldo automático.")
            try {
                resolver.openOutputStream(itemUri)?.use { os ->
                    os.write(jsonPayload.toByteArray(Charsets.UTF_8))
                    os.flush()
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
            } catch (e: Exception) {
                resolver.delete(itemUri, null, null)
                throw e
            }
        }
    }

    fun tryReadAutoBackupFromDownloads(context: Context): ParsedLixdoraBackup? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val resolver = context.contentResolver
            val projection = arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME)
            val selection = "${MediaStore.Downloads.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("lixdora_autoguardado%.json")
            resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                "${MediaStore.Downloads.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                var best: ParsedLixdoraBackup? = null
                while (cursor.moveToNext()) {
                    val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cursor.getLong(idCol))
                    val bytes = runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() ?: continue
                    val parsed = parseAndValidateBackup(bytes).getOrNull() ?: continue
                    if (best == null || parsed.exportedAtEpochMs > best.exportedAtEpochMs) {
                        best = parsed
                    }
                }
                best
            }
        }.getOrNull()
    }

    private fun findDownloadsFileUri(context: Context, displayName: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        val projection = arrayOf(MediaStore.Downloads._ID)
        val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ?"
        val args = arrayOf(displayName)
        return resolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            args,
            "${MediaStore.Downloads.DATE_MODIFIED} DESC"
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID))
            ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
        }
    }

    fun applyDownloadsInitialUri(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val hintUri = Uri.parse(
                    "content://com.android.externalstorage.documents/document/primary%3ADownload%2FLixdora"
                )
                intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, hintUri)
            }
        }
    }

    fun parseAndValidateBackup(rawBytes: ByteArray): Result<ParsedLixdoraBackup> = runCatching {
        if (rawBytes.isEmpty() || rawBytes.size > MAX_UNCOMPRESSED_BYTES) {
            throw IllegalArgumentException("El archivo está vacío o supera el tamaño permitido.")
        }

        val isZip = rawBytes.size >= 4 &&
            rawBytes[0] == 0x50.toByte() &&
            rawBytes[1] == 0x4B.toByte() &&
            rawBytes[2] == 0x03.toByte() &&
            rawBytes[3] == 0x04.toByte()

        var jsonText: String? = null
        var zipAvatarBytes: ByteArray? = null

        if (isZip) {
            ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
                var totalRead = 0
                var entry = zis.nextEntry
                while (entry != null) {
                    val cleanName = entry.name.substringAfterLast('/')
                    if (!entry.isDirectory && (cleanName == "backup.json" || cleanName == "avatar.jpg")) {
                        val buffer = ByteArray(8192)
                        val baos = ByteArrayOutputStream()
                        var count: Int
                        while (zis.read(buffer).also { count = it } != -1) {
                            totalRead += count
                            if (totalRead > MAX_UNCOMPRESSED_BYTES) {
                                throw IllegalArgumentException("El archivo ZIP de respaldo supera el límite permitido.")
                            }
                            baos.write(buffer, 0, count)
                        }
                        if (cleanName == "backup.json") {
                            jsonText = baos.toString(Charsets.UTF_8.name())
                        } else if (cleanName == "avatar.jpg") {
                            zipAvatarBytes = baos.toByteArray()
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } else {
            jsonText = String(rawBytes, Charsets.UTF_8)
        }

        val rawJson = jsonText?.trim()
            ?: throw IllegalArgumentException("No se encontró información válida de Lixdora en este archivo.")

        val root = JSONObject(rawJson)
        val format = root.optString("format")
        if (format != FORMAT_ID) {
            throw IllegalArgumentException("Este archivo no es un respaldo compatible de Lixdora.")
        }

        val schemaVersion = root.optInt("schemaVersion", -1)
        if (schemaVersion < 1 || schemaVersion > CURRENT_SCHEMA_VERSION) {
            throw IllegalArgumentException("Versión de respaldo incompatible (v$schemaVersion).")
        }

        val profileObj = root.optJSONObject("profile")
            ?: throw IllegalArgumentException("El respaldo no contiene datos de perfil.")

        val rawId = profileObj.optString("id").trim()
        val profileId = runCatching { UUID.fromString(rawId).toString() }.getOrElse {
            throw IllegalArgumentException("El identificador UUID del perfil es inválido o está dañado.")
        }

        val displayName = profileObj.optString("displayName").trim().take(40)
            .ifBlank { "Mi Perfil" }
        val avatarToken = profileObj.optString("avatarToken")
            .takeIf { it.isNotBlank() && it != "null" }
        val preferredAudio = if (profileObj.optString("preferredAudio") == "lat") "lat" else "sub"
        val autoSkipIntro = profileObj.optBoolean("autoSkipIntro", true)
        val createdAt = profileObj.optLong("createdAtEpochMs", System.currentTimeMillis())
        val updatedAt = profileObj.optLong("updatedAtEpochMs", System.currentTimeMillis())

        val profile = LocalProfileEntity(
            id = profileId,
            displayName = displayName,
            avatarToken = avatarToken,
            preferredAudio = preferredAudio,
            autoSkipIntro = autoSkipIntro,
            createdAtEpochMs = createdAt,
            updatedAtEpochMs = updatedAt,
            isActive = true
        )

        val avatarBase64 = root.optString("avatarBase64").takeIf { it.isNotBlank() && it != "null" }
        val decodedAvatarBytes = avatarBase64?.let {
            runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull()
        } ?: zipAvatarBytes

        val watchlistArr = root.optJSONArray("watchlist") ?: JSONArray()
        val watchlist = buildList {
            for (i in 0 until watchlistArr.length()) {
                val obj = watchlistArr.optJSONObject(i) ?: continue
                val slug = obj.optString("slug").trim()
                if (slug.isBlank()) continue
                add(
                    WatchlistEntity(
                        profileId = profileId,
                        slug = slug,
                        title = obj.optString("title", slug),
                        posterUrl = obj.optString("posterUrl", ""),
                        contentType = obj.optString("contentType", "dorama"),
                        year = obj.optString("year", ""),
                        isFavorite = obj.optBoolean("isFavorite", true),
                        savedAtEpochMs = obj.optLong("savedAtEpochMs", System.currentTimeMillis())
                    )
                )
            }
        }.distinctBy { it.slug }

        val historyArr = root.optJSONArray("watchHistory") ?: JSONArray()
        val watchHistory = buildList {
            for (i in 0 until historyArr.length()) {
                val obj = historyArr.optJSONObject(i) ?: continue
                val doramaSlug = obj.optString("doramaSlug").trim()
                val episodeSlug = obj.optString("episodeSlug").trim()
                if (doramaSlug.isBlank() || episodeSlug.isBlank()) continue
                add(
                    WatchHistoryEntity(
                        profileId = profileId,
                        doramaSlug = doramaSlug,
                        doramaTitle = obj.optString("doramaTitle", doramaSlug),
                        posterUrl = obj.optString("posterUrl", ""),
                        episodeSlug = episodeSlug,
                        episodeTitle = obj.optString("episodeTitle", episodeSlug),
                        seasonNumber = obj.optInt("seasonNumber", 1).coerceAtLeast(1),
                        episodeNumber = obj.optInt("episodeNumber", 1).coerceAtLeast(1),
                        positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
                        durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                        updatedAtEpochMs = obj.optLong("updatedAtEpochMs", System.currentTimeMillis())
                    )
                )
            }
        }.distinctBy { it.doramaSlug }

        val logsArr = root.optJSONArray("activityLogs") ?: JSONArray()
        val activityLogs = buildList {
            for (i in 0 until logsArr.length()) {
                val obj = logsArr.optJSONObject(i) ?: continue
                val logId = obj.optString("id").trim().ifBlank { UUID.randomUUID().toString() }
                add(
                    ActivityLogEntity(
                        id = logId,
                        profileId = profileId,
                        eventType = obj.optString("eventType", "ACTIVITY"),
                        targetSlug = obj.optString("targetSlug", ""),
                        targetTitle = obj.optString("targetTitle", ""),
                        detail = obj.optString("detail", ""),
                        occurredAtEpochMs = obj.optLong("occurredAtEpochMs", System.currentTimeMillis())
                    )
                )
            }
        }.distinctBy { it.id }

        val expectedChecksum = computeChecksum(
            schemaVersion = schemaVersion,
            profile = profile,
            watchlist = watchlist,
            watchHistory = watchHistory,
            activityLogs = activityLogs,
            avatarBase64 = avatarBase64
        )
        val actualChecksum = root.optString("checksumSha256")
        if (actualChecksum.isBlank() || !actualChecksum.equals(expectedChecksum, ignoreCase = true)) {
            throw IllegalArgumentException("El respaldo está dañado o fue alterado (error de verificación).")
        }

        ParsedLixdoraBackup(
            schemaVersion = schemaVersion,
            exportedAtEpochMs = root.optLong("exportedAtEpochMs", System.currentTimeMillis()),
            profile = profile,
            avatarBytes = decodedAvatarBytes,
            watchlist = watchlist,
            watchHistory = watchHistory,
            activityLogs = activityLogs
        )
    }

    private fun computeChecksum(
        schemaVersion: Int,
        profile: LocalProfileEntity,
        watchlist: List<WatchlistEntity>,
        watchHistory: List<WatchHistoryEntity>,
        activityLogs: List<ActivityLogEntity>,
        avatarBase64: String?
    ): String {
        val canonical = buildString {
            append(FORMAT_ID).append('|')
            append(schemaVersion).append('|')
            append(profile.id).append('|')
            append(profile.displayName).append('|')
            append(profile.preferredAudio).append('|')
            append(profile.autoSkipIntro).append('|')
            append(profile.createdAtEpochMs).append('|')
            append(watchlist.size).append(':')
            watchlist.forEach { append(it.slug).append(',') }
            append('|').append(watchHistory.size).append(':')
            watchHistory.forEach {
                append(it.doramaSlug).append('@').append(it.episodeSlug).append('#').append(it.positionMs).append(',')
            }
            append('|').append(activityLogs.size).append('|')
            append(avatarBase64?.length ?: 0)
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
