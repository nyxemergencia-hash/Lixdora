package com.example.data.update

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionName: String,
    val buildCode: Int,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val releasePageUrl: String
) {
    val preferredInstallUrl: String
        get() = apkDownloadUrl?.takeIf { it.isNotBlank() } ?: releasePageUrl
}

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data object NotConfigured : UpdateCheckResult
    data class Failed(val message: String) : UpdateCheckResult
}

object AppUpdateManager {

    private val BUILD_NUMBER_REGEX = Regex("""Build\s+(\d+)""", RegexOption.IGNORE_CASE)

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun checkForUpdate(
        endpointUrl: String = BuildConfig.UPDATE_CHECK_URL,
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanUrl = endpointUrl.trim()
        if (cleanUrl.isBlank()) {
            return@withContext UpdateCheckResult.NotConfigured
        }

        runCatching {
            val request = Request.Builder()
                .url(cleanUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Lixdora-Android/$currentVersionName")
                .build()

            val body = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code}")
                }
                response.body?.string().orEmpty()
            }

            val parsed = parseGitHubReleaseJson(body)
                ?: throw IllegalStateException("Respuesta de actualización inválida")

            if (isUpdateAvailable(parsed.versionName, parsed.buildCode, currentVersionName, currentVersionCode)) {
                UpdateCheckResult.UpdateAvailable(parsed)
            } else {
                UpdateCheckResult.UpToDate
            }
        }.getOrElse { err ->
            UpdateCheckResult.Failed(err.localizedMessage ?: "No se pudo verificar actualizaciones")
        }
    }

    internal fun parseGitHubReleaseJson(rawJson: String): AppUpdateInfo? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val root = JSONObject(rawJson)
            if (root.optBoolean("draft", false)) return@runCatching null

            val rawTag = root.optString("tag_name").trim()
            val cleanVersion = rawTag.removePrefix("v").removePrefix("V").trim()
            if (cleanVersion.isBlank()) return@runCatching null

            val releaseName = root.optString("name").trim()
            val body = root.optString("body").trim()
            val htmlUrl = root.optString("html_url").trim()

            val parsedBuildCode = BUILD_NUMBER_REGEX.find(releaseName)?.groupValues?.get(1)?.toIntOrNull()
                ?: BUILD_NUMBER_REGEX.find(body)?.groupValues?.get(1)?.toIntOrNull()
                ?: 0

            val assets = root.optJSONArray("assets")
            var apkUrl: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    val downloadUrl = asset.optString("browser_download_url")
                    if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotBlank()) {
                        apkUrl = downloadUrl
                        break
                    }
                }
            }

            AppUpdateInfo(
                versionName = cleanVersion,
                buildCode = parsedBuildCode,
                releaseNotes = body,
                apkDownloadUrl = apkUrl,
                releasePageUrl = htmlUrl
            )
        }.getOrNull()
    }

    internal fun isUpdateAvailable(
        remoteVersionName: String,
        remoteBuildCode: Int,
        currentVersionName: String,
        currentVersionCode: Int
    ): Boolean {
        val cmp = compareSemanticVersions(remoteVersionName, currentVersionName)
        return when {
            cmp > 0 -> true
            cmp < 0 -> false
            else -> remoteBuildCode > currentVersionCode
        }
    }

    internal fun compareSemanticVersions(remote: String, current: String): Int {
        val rParts = remote.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val cParts = current.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r.compareTo(c)
        }
        return 0
    }
}
