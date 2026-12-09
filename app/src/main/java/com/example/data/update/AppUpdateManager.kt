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
    private val GITHUB_API_REPO_REGEX = Regex(
        """^https?://api\.github\.com/repos/([^/]+)/([^/]+)/releases(?:/latest)?/?(?:\?.*)?$""",
        RegexOption.IGNORE_CASE
    )
    private val GITHUB_WEB_REPO_REGEX = Regex(
        """^https?://(?:www\.)?github\.com/([^/]+)/([^/]+)/releases.*$""",
        RegexOption.IGNORE_CASE
    )

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun deriveWebReleasesUrl(endpointUrl: String = BuildConfig.UPDATE_CHECK_URL): String? {
        val clean = endpointUrl.trim()
        if (clean.isBlank()) return null
        GITHUB_API_REPO_REGEX.find(clean)?.let { m ->
            return "https://github.com/${m.groupValues[1]}/${m.groupValues[2]}/releases"
        }
        GITHUB_WEB_REPO_REGEX.find(clean)?.let { m ->
            return "https://github.com/${m.groupValues[1]}/${m.groupValues[2]}/releases"
        }
        return null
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
            val primaryResponse = executeGet(cleanUrl, currentVersionName)
            var parsed: AppUpdateInfo? = null

            when {
                primaryResponse.code in 200..299 -> {
                    parsed = parseGitHubReleaseJson(primaryResponse.body)
                        ?: throw IllegalStateException("Respuesta de actualización inválida")
                }

                primaryResponse.code == 404 && cleanUrl.contains("/releases/latest", ignoreCase = true) -> {
                    val listUrl = cleanUrl.replace(
                        Regex("""/releases/latest/?$""", RegexOption.IGNORE_CASE),
                        "/releases?per_page=5"
                    )
                    val listResponse = executeGet(listUrl, currentVersionName)
                    when {
                        listResponse.code in 200..299 -> {
                            val trimmed = listResponse.body.trim()
                            if (trimmed == "[]") {
                                return@withContext UpdateCheckResult.UpToDate
                            }
                            parsed = parseGitHubReleasesArrayJson(trimmed)
                                ?: return@withContext UpdateCheckResult.UpToDate
                        }
                        listResponse.code == 404 -> {
                            throw IllegalStateException(
                                "El repositorio en GitHub está en privado o aún no tiene un Release público."
                            )
                        }
                        else -> throw IllegalStateException("HTTP ${listResponse.code}")
                    }
                }

                primaryResponse.code == 404 -> {
                    throw IllegalStateException(
                        "No se encontró un Release público en GitHub (revisa que el repositorio sea público y tenga un Release)."
                    )
                }

                else -> throw IllegalStateException("HTTP ${primaryResponse.code}")
            }

            if (isUpdateAvailable(parsed.versionName, parsed.buildCode, currentVersionName, currentVersionCode)) {
                UpdateCheckResult.UpdateAvailable(parsed)
            } else {
                UpdateCheckResult.UpToDate
            }
        }.getOrElse { err ->
            UpdateCheckResult.Failed(err.localizedMessage ?: "No se pudo verificar actualizaciones")
        }
    }

    private data class HttpTextResponse(val code: Int, val body: String)

    private fun executeGet(url: String, currentVersionName: String): HttpTextResponse {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Lixdora-Android/$currentVersionName")
            .build()

        return httpClient.newCall(request).execute().use { response ->
            HttpTextResponse(
                code = response.code,
                body = response.body?.string().orEmpty()
            )
        }
    }

    internal fun parseGitHubReleasesArrayJson(rawJson: String): AppUpdateInfo? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val arr = org.json.JSONArray(rawJson)
            var prereleaseCandidate: AppUpdateInfo? = null
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optBoolean("draft", false)) continue
                val parsed = parseGitHubReleaseObject(obj) ?: continue
                if (!obj.optBoolean("prerelease", false)) {
                    return@runCatching parsed
                }
                if (prereleaseCandidate == null) {
                    prereleaseCandidate = parsed
                }
            }
            prereleaseCandidate
        }.getOrNull()
    }

    internal fun parseGitHubReleaseJson(rawJson: String): AppUpdateInfo? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val root = JSONObject(rawJson)
            if (root.optBoolean("draft", false)) return@runCatching null
            parseGitHubReleaseObject(root)
        }.getOrNull()
    }

    private fun parseGitHubReleaseObject(root: JSONObject): AppUpdateInfo? {
        val rawTag = root.optString("tag_name").trim()
        val cleanVersion = rawTag.removePrefix("v").removePrefix("V").trim()
        if (cleanVersion.isBlank()) return null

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

        return AppUpdateInfo(
            versionName = cleanVersion,
            buildCode = parsedBuildCode,
            releaseNotes = body,
            apkDownloadUrl = apkUrl,
            releasePageUrl = htmlUrl
        )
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
