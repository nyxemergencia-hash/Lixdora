package com.example.data.update

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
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

    private val BUILD_NUMBER_REGEX = Regex(
        """(?:Build|Compilaci[oó]n)\s*[:#-]?\s*(\d+)""",
        RegexOption.IGNORE_CASE
    )
    private val SEMVER_REGEX = Regex("""(\d+(?:\.\d+)+)""")
    private val GITHUB_WEB_REPO_REGEX = Regex(
        """^https?://(?:www\.)?github\.com/([^/]+)/([^/?#]+?)(?:\.git)?(?:/releases(?:/latest|/tag/[^/?#]+)?)?/?$""",
        RegexOption.IGNORE_CASE
    )
    private val GITHUB_API_LATEST_REGEX = Regex(
        """^(https?://api\.github\.com/repos/[^/]+/[^/]+)/releases/latest/?(?:\?.*)?$""",
        RegexOption.IGNORE_CASE
    )

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun checkForUpdate(
        endpointUrl: String = BuildConfig.UPDATE_CHECK_URL,
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanUrl = normalizeEndpointUrl(endpointUrl)
        if (cleanUrl.isBlank()) {
            return@withContext UpdateCheckResult.NotConfigured
        }

        runCatching {
            val primaryResponse = executeGet(cleanUrl, currentVersionName)
            var candidate: AppUpdateInfo? = null

            if (primaryResponse.code in 200..299) {
                candidate = parseResponseBodyStrict(primaryResponse.body)
            } else if (primaryResponse.code != 404) {
                throw IllegalStateException("No se pudo comprobar (código ${primaryResponse.code}).")
            }

            // If /releases/latest returned 404, lacked an APK asset, or pointed to an older/same release
            // (for example, a cached latest pointer or a newer prerelease), query the full releases list.
            val latestMatch = GITHUB_API_LATEST_REGEX.find(cleanUrl)
            val needsListFallback = latestMatch != null && (
                candidate == null ||
                    !isUpdateAvailable(
                        candidate.versionName,
                        candidate.buildCode,
                        currentVersionName,
                        currentVersionCode
                    )
                )

            if (needsListFallback) {
                val listUrl = "${latestMatch.groupValues[1]}/releases?per_page=30"
                val listResponse = executeGet(listUrl, currentVersionName)
                when {
                    listResponse.code in 200..299 -> {
                        val listCandidate = parseResponseBodyStrict(listResponse.body)
                        if (listCandidate != null) {
                            candidate = pickNewerCandidate(candidate, listCandidate)
                        }
                    }
                    listResponse.code == 404 && primaryResponse.code == 404 -> {
                        throw IllegalStateException("No hay actualizaciones públicas disponibles por ahora.")
                    }
                    primaryResponse.code == 404 -> {
                        throw IllegalStateException("No se pudo comprobar (código ${listResponse.code}).")
                    }
                }
            } else if (primaryResponse.code == 404) {
                throw IllegalStateException("No hay actualizaciones públicas disponibles por ahora.")
            }

            val finalCandidate = candidate ?: return@withContext UpdateCheckResult.UpToDate
            if (isUpdateAvailable(
                    finalCandidate.versionName,
                    finalCandidate.buildCode,
                    currentVersionName,
                    currentVersionCode
                )
            ) {
                UpdateCheckResult.UpdateAvailable(finalCandidate)
            } else {
                UpdateCheckResult.UpToDate
            }
        }.getOrElse { err ->
            UpdateCheckResult.Failed(err.localizedMessage ?: "No se pudo verificar actualizaciones")
        }
    }

    internal fun normalizeEndpointUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        val webMatch = GITHUB_WEB_REPO_REGEX.find(trimmed)
        if (webMatch != null) {
            val owner = webMatch.groupValues[1]
            val repo = webMatch.groupValues[2]
            return "https://api.github.com/repos/$owner/$repo/releases?per_page=30"
        }
        return trimmed
    }

    private data class HttpTextResponse(val code: Int, val body: String)

    private fun executeGet(url: String, currentVersionName: String): HttpTextResponse {
        val request = Request.Builder()
            .url(url)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Cache-Control", "no-cache")
            .header("Pragma", "no-cache")
            .header("Accept", "application/json, application/vnd.github+json")
            .header("User-Agent", "Lixdora-Android/$currentVersionName")
            .build()

        return httpClient.newCall(request).execute().use { response ->
            HttpTextResponse(
                code = response.code,
                body = response.body?.string().orEmpty()
            )
        }
    }

    private fun parseResponseBodyStrict(rawBody: String): AppUpdateInfo? {
        val trimmed = rawBody.trim()
        if (trimmed.isBlank()) {
            throw IllegalStateException("El servidor de actualizaciones devolvió una respuesta vacía.")
        }
        return when {
            trimmed.startsWith("[") -> {
                if (trimmed == "[]") null else parseGitHubReleasesArrayJson(trimmed)
            }
            trimmed.startsWith("{") -> {
                parseGitHubReleaseJson(trimmed)
            }
            else -> {
                throw IllegalStateException("Formato de actualizaciones no válido.")
            }
        }
    }

    internal fun parseGitHubReleasesArrayJson(rawJson: String): AppUpdateInfo? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val arr = JSONArray(rawJson)
            var bestStable: AppUpdateInfo? = null
            var bestPrerelease: AppUpdateInfo? = null
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optBoolean("draft", false)) continue
                val parsed = parseGitHubReleaseObject(obj) ?: continue
                if (obj.optBoolean("prerelease", false)) {
                    bestPrerelease = pickNewerCandidate(bestPrerelease, parsed)
                } else {
                    bestStable = pickNewerCandidate(bestStable, parsed)
                }
            }
            pickNewerCandidate(bestStable, bestPrerelease, preferFirstOnTie = true)
        }.getOrNull()
    }

    internal fun parseGitHubReleaseJson(rawJson: String): AppUpdateInfo? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val trimmed = rawJson.trim()
            if (trimmed.startsWith("[")) {
                return@runCatching parseGitHubReleasesArrayJson(trimmed)
            }
            val root = JSONObject(trimmed)
            if (root.optBoolean("draft", false)) return@runCatching null
            parseGitHubReleaseObject(root)
        }.getOrNull()
    }

    private fun pickNewerCandidate(
        first: AppUpdateInfo?,
        second: AppUpdateInfo?,
        preferFirstOnTie: Boolean = false
    ): AppUpdateInfo? {
        if (first == null) return second
        if (second == null) return first
        if (isUpdateAvailable(second.versionName, second.buildCode, first.versionName, first.buildCode)) {
            return second
        }
        if (isUpdateAvailable(first.versionName, first.buildCode, second.versionName, second.buildCode)) {
            return first
        }
        return if (preferFirstOnTie) first else second
    }

    private fun parseGitHubReleaseObject(root: JSONObject): AppUpdateInfo? {
        val rawVersionField = root.optString("versionName").trim()
        val rawTag = root.optString("tag_name").trim()
        val releaseName = root.optString("name").trim()
        val body = root.optString("body").ifBlank { root.optString("releaseNotes") }.trim()

        var apkUrl: String? = root.optString("apkUrl").trim().takeIf { it.isNotBlank() }
        var matchedAssetName = ""
        if (apkUrl == null) {
            val assets = root.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name").trim()
                    val downloadUrl = asset.optString("browser_download_url").trim()
                    val contentType = asset.optString("content_type").trim()
                    val cleanDownloadPath = downloadUrl.substringBefore('?')
                    val isApk = name.endsWith(".apk", ignoreCase = true) ||
                        cleanDownloadPath.endsWith(".apk", ignoreCase = true) ||
                        contentType.equals("application/vnd.android.package-archive", ignoreCase = true)
                    if (isApk && downloadUrl.isNotBlank()) {
                        apkUrl = downloadUrl
                        matchedAssetName = name
                        break
                    }
                }
            }
        }
        // Only advertise an update when a direct APK download link exists (never redirect to GitHub web pages)
        if (apkUrl.isNullOrBlank()) return null

        val cleanVersion = extractSemanticVersion(rawVersionField)
            ?: extractSemanticVersion(rawTag)
            ?: extractSemanticVersion(releaseName)
            ?: extractSemanticVersion(matchedAssetName)
            ?: return null

        val parsedBuildCode = root.optInt("buildCode", 0).takeIf { it > 0 }
            ?: BUILD_NUMBER_REGEX.find(releaseName)?.groupValues?.get(1)?.toIntOrNull()
            ?: BUILD_NUMBER_REGEX.find(body)?.groupValues?.get(1)?.toIntOrNull()
            ?: 0

        return AppUpdateInfo(
            versionName = cleanVersion,
            buildCode = parsedBuildCode,
            releaseNotes = body,
            apkDownloadUrl = apkUrl,
            releasePageUrl = ""
        )
    }

    internal fun extractSemanticVersion(rawText: String): String? {
        if (rawText.isBlank()) return null
        return SEMVER_REGEX.find(rawText.trim())?.groupValues?.get(1)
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
        val rClean = extractSemanticVersion(remote) ?: remote
        val cClean = extractSemanticVersion(current) ?: current
        val rParts = rClean.split('.').map { it.toIntOrNull() ?: 0 }
        val cParts = cClean.split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r.compareTo(c)
        }
        return 0
    }

    fun startApkDownload(context: Context, info: AppUpdateInfo): Boolean {
        val apkUrl = info.apkDownloadUrl?.trim()?.takeIf { it.isNotBlank() } ?: return false
        val fileName = "Lixdora-v${info.versionName}.apk"
        return runCatching {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                ?: return false
            val request = DownloadManager.Request(Uri.parse(apkUrl))
                .setTitle("Lixdora v${info.versionName}")
                .setDescription("Descargando actualización sin perder tus datos")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)

            val setPublicOk = runCatching {
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }.isSuccess
            if (!setPublicOk) {
                request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
            }

            dm.enqueue(request)
            true
        }.getOrDefault(false)
    }
}
