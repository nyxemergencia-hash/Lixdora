package com.example.data.remote

import android.util.Base64
import com.example.model.CatalogPage
import com.example.model.DoramaDetail
import com.example.model.DoramaSummary
import com.example.model.EpisodeItem
import com.example.model.EpisodePlaybackData
import com.example.model.HomeFeed
import com.example.model.SeasonInfo
import com.example.model.VideoServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.example.LixdoraApplication
import okhttp3.CacheControl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

class DoramasflixClient(
    private val client: OkHttpClient = LixdoraApplication.sharedHttpClient
) {

    init {
        LixdoraApplication.registerClient(this)
    }

    private data class CachedHtml(val body: String, val timestampMs: Long)
    private data class CachedEntry<T>(val value: T, val timestampMs: Long)

    private val htmlCache = ConcurrentHashMap<String, CachedHtml>()
    private val catalogCache = ConcurrentHashMap<String, CachedEntry<CatalogPage>>()
    private val detailCache = ConcurrentHashMap<String, CachedEntry<DoramaDetail>>()
    @Volatile
    private var homeFeedCache: CachedEntry<HomeFeed>? = null
    @Volatile
    private var discoveredGenreSlugs: Map<String, String> = emptyMap()

    fun trimCaches() {
        htmlCache.clear()
        catalogCache.clear()
        detailCache.clear()
        homeFeedCache = null
    }

    companion object {
        private const val BASE_URL = "https://doramasflix.io"
        private const val HOME_SUB_ES_URL = "https://doramasflix.io/?search=sub-espa%C3%B1ol"
        private const val GRAPHQL_URL = "https://user-api.fluxcedene.net/graphql"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val CACHE_TTL_MS = 180_000L
        private const val HOME_CACHE_TTL_MS = 60_000L
        private const val SECONDARY_PAGE_TIMEOUT_MS = 9_000L
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

        private const val GQL_PAGINATION_DORAMA = """
            query PaginationDorama(${'$'}sort: SortDorama, ${'$'}limit: Int, ${'$'}filter: FilterDoramasInput, ${'$'}page: Int) {
              paginationDorama(sort: ${'$'}sort, limit: ${'$'}limit, filter: ${'$'}filter, page: ${'$'}page) {
                pageInfo { currentPage pageCount hasNextPage }
                items { name name_es slug first_air_date poster_path poster backdrop_path backdrop isFinish }
              }
            }
        """

        private const val GQL_PAGINATION_MOVIE = """
            query PaginationMovie(${'$'}sort: SortMovie, ${'$'}limit: Int, ${'$'}filter: FilterMoviesInput, ${'$'}page: Int) {
              paginationMovie(sort: ${'$'}sort, limit: ${'$'}limit, filter: ${'$'}filter, page: ${'$'}page) {
                pageInfo { currentPage pageCount hasNextPage }
                items { name name_es slug release_date poster_path poster backdrop_path backdrop }
              }
            }
        """

        private const val GQL_SEARCH_DORAMAS = """
            query SearchFullDoramas(${'$'}input: String!, ${'$'}page: Int, ${'$'}perPage: Int) {
              searchFullDoramas(input: ${'$'}input, page: ${'$'}page, perPage: ${'$'}perPage) {
                pageInfo { currentPage pageCount hasNextPage }
                items { slug name name_es poster_path poster backdrop_path backdrop first_air_date }
              }
            }
        """

        private const val GQL_SEARCH_MOVIES = """
            query SearchFullMovies(${'$'}input: String!, ${'$'}page: Int, ${'$'}perPage: Int) {
              searchFullMovies(input: ${'$'}input, page: ${'$'}page, perPage: ${'$'}perPage) {
                pageInfo { currentPage pageCount hasNextPage }
                items { slug name name_es poster_path poster backdrop_path backdrop release_date }
              }
            }
        """

        private const val GQL_DETAIL_EPISODE_SLUG = """
            query EpisodeDetailSlug(${'$'}slug: String!) {
              detailEpisode(filter: { slug: ${'$'}slug }) {
                _id
                slug
              }
            }
        """

        private const val GQL_EPISODE_LINKS = """
            query EpisodeLinksOnline(${'$'}episode_id: ID!) {
              getEpisodeLinks(id: ${'$'}episode_id, app: "com.asiapp.doramasgo") {
                links_online {
                  server
                  lang
                  link
                }
              }
            }
        """

        private const val GQL_DETAIL_MOVIE_SLUG = """
            query DetailMovieSlug(${'$'}slug: String!) {
              detailMovie(filter: { slug: ${'$'}slug }) {
                _id
                slug
                links_online {
                  lang
                  link
                  server
                }
              }
            }
        """

        private const val GQL_MOVIE_LINKS = """
            query MovieLinks(${'$'}movie_id: ID!) {
              getMovieLinks(id: ${'$'}movie_id, app: "com.asiapp.doramasgo") {
                links_online {
                  lang
                  link
                  server
                }
              }
            }
        """

        private const val GQL_DETAIL_DORAMA_SLUG = """
            query DetailDoramaSlug(${'$'}slug: String!) {
              detailDorama(filter: { slug: ${'$'}slug }) {
                _id
                slug
              }
            }
        """

        private const val GQL_PAGINATION_EPISODE = """
            query EpisodesPagination(${'$'}page: Int!, ${'$'}serie_id: ID!, ${'$'}season_number: Int!, ${'$'}limit: Int!) {
              paginationEpisode(page: ${'$'}page, limit: ${'$'}limit, filter: { serie_id: ${'$'}serie_id, season_number: ${'$'}season_number }) {
                items {
                  _id
                  slug
                  name
                  name_es
                  episode_number
                  season_number
                  still_path
                  date_string
                }
              }
            }
        """

        private val CARD_REGEX = Regex(
            """<a\b([^>]*href="(/(doramas|peliculas)/([^"?#]+))"[^>]*)>(.*?)</a>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        private val EPISODE_REGEX = Regex(
            """<a\b[^>]*href="(/capitulos/([^"?#]+))"[^>]*>(.*?)</a>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        private val IMG_REGEX = Regex("""<img[^>]+src="([^"]+)"""", RegexOption.IGNORE_CASE)
        private val ARIA_REGEX = Regex("""aria-label="([^"]+)"""", RegexOption.IGNORE_CASE)
        private val TEXT_TAG_REGEX = Regex(""">([^<]+)<""")
        private val YEAR_REGEX = Regex("""\d{4}""")
        private val SEASON_EP_SUFFIX_REGEX = Regex("""-(\d+)x(\d+)$""")
        private val STRIP_EP_SUFFIX_REGEX = Regex("""-\d+x\d+$""")
        private val RSC_PUSH_REGEX = Regex("""self\.__next_f\.push\(\[1,"(.*?)"\]\)""", RegexOption.DOT_MATCHES_ALL)
        private val GENRE_HREF_REGEX = Regex("""href="(/generos/([^"?#]+))"[^>]*>([^<]+)<""", RegexOption.IGNORE_CASE)
        private val NEXT_IMAGE_URL_REGEX = Regex("""[?&]url=([^&]+)""")
        private val NAME_ES_REGEX = Regex(""""name_es":"([^"]+)"""")
        private val H1_REGEX = Regex("""<h1[^>]*>(.*?)</h1>""", RegexOption.DOT_MATCHES_ALL)
        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val ORIGINAL_NAME_REGEX = Regex(""""name":"([^"]+)","name_es":"""")
        private val OVERVIEW_REGEX = Regex(""""overview":"([^"]{20,})"""")
        private val DESC_REGEX = Regex(""""description":"([^"]{35,})"""")
        private val META_DESC_REGEX = Regex("""<meta\s+name="description"\s+content="([^"]+)"""")
        private val POSTER_PATH_REGEX = Regex(""""poster_path":"(/[^"]+)"""")
        private val TMDB_IMG_REGEX = Regex("""https://image\.tmdb\.org/t/p/w\d+/[^"&\s]+""")
        private val BACKDROP_PATH_REGEX = Regex(""""backdrop_path":"(/[^"]+)"""")
        private val DETAIL_GENRE_REGEX = Regex("""href="/generos/[^"]+"[^>]*>([^<]+)<""")
        private val RATING_REGEX = Regex("""viewBox="0 0 576 512".*?</svg>([\d.]+)""", RegexOption.DOT_MATCHES_ALL)
        private val STATUS_REGEX = Regex("""Estado</dt><dd[^>]*>([^<]+)</dd>""")
        private val RELEASE_DATE_YEAR_REGEX = Regex(""""release_date":"(\d{4})"""")
        private val BODY_YEAR_REGEX = Regex("""\b(19\d{2}|20\d{2})\b""")
        private val SERVER_OBJECT_REGEX = Regex(
            """\{[^{}]*"link"\s*:\s*"(https?:\\?/\\?/embedshortener\.co\\?/e\\?/([^"]+))"[^{}]*\}"""
        )
        private val SERVER_FIELD_REGEX = Regex(""""server"\s*:\s*"?([^",}]+)"?""")
        private val LANG_FIELD_REGEX = Regex(""""lang"\s*:\s*"?([^",}]+)"?""")
        private val SERVER_TOKEN_REGEX = Regex(
            """"server"\s*:\s*"?([^",}]+)"?\s*,\s*"lang"\s*:\s*"?([^",}]+)"?[^\}]*?"link"\s*:\s*"(https?://embedshortener\.co/e/([^"]+))""""
        )
        private val SERVER_ALT_REGEX = Regex(
            """"link"\s*:\s*"(https?://embedshortener\.co/e/([^"]+))""""
        )
        private val URL_HOST_REGEX = Regex("""https?://(?:www\.)?([^/]+)""")

        internal fun parseServersFromPayload(
            rsc: String,
            fallbackHtml: String = ""
        ): List<VideoServer> {
            val fromRsc = parseServersInternal(rsc)
            if (fromRsc.isNotEmpty() || fallbackHtml.isBlank()) {
                return fromRsc
            }
            val unescapedHtml = fallbackHtml.replace("\\\"", "\"").replace("\\/", "/")
            return parseServersInternal(unescapedHtml)
        }

        private fun parseServersInternal(rawPayload: String): List<VideoServer> {
            if (rawPayload.isBlank()) return emptyList()
            val payload = if (rawPayload.contains("""\/""")) rawPayload.replace("""\/""", "/") else rawPayload
            val servers = mutableListOf<VideoServer>()
            val seenKeys = mutableSetOf<String>()

            fun addServerEntry(serverIdHint: String, langCodeHint: String, rawLink: String) {
                val trimmedLink = rawLink.trim()
                if (trimmedLink.isBlank()) return
                val shortenerJwt = Regex("""embedshortener\.co/e/([^"'&\s]+)""", RegexOption.IGNORE_CASE)
                    .find(trimmedLink)?.groupValues?.get(1)
                val decoded = shortenerJwt?.let { decodeEmbedShortenerJwtStatic(it) }
                val actualUrl = decoded?.first ?: trimmedLink
                if (!actualUrl.startsWith("http://", ignoreCase = true) &&
                    !actualUrl.startsWith("https://", ignoreCase = true)
                ) {
                    return
                }
                val serverId = decoded?.second?.takeIf { it.isNotBlank() } ?: serverIdHint.ifBlank { "srv" }
                val langNormalized = langCodeHint.trim().lowercase()
                if (!seenKeys.add("${langNormalized}_$actualUrl")) return

                val (isSpanish, langLabel) = when (langNormalized) {
                    "38", "lat", "latino", "es-la", "es_la", "es-mx", "es-419",
                    "audio latino", "español latino", "espanol latino" -> true to "Latino"
                    "37", "castellano", "cast", "es-es", "es_es" -> true to "Castellano"
                    "es", "esp", "espanol", "español", "spanish" -> true to "Español"
                    "13109", "ko" -> false to "Coreano • Sub"
                    "13110", "ja" -> false to "Japonés • Sub"
                    "13111", "zh" -> false to "Mandarín • Sub"
                    "13112", "th" -> false to "Tailandés • Sub"
                    "13113", "tl" -> false to "Filipino • Sub"
                    "13114", "id" -> false to "Indonés • Sub"
                    "36", "en" -> false to "Inglés • Sub"
                    "192", "sub", "subtitulado" -> false to "Original • Sub"
                    else -> false to "Original • Sub"
                }

                val isPrimeload = actualUrl.contains("primeload.co", ignoreCase = true) || serverId == "4721"
                val (friendlyName, playerUrl, priority) = when {
                    isPrimeload -> {
                        val clean = actualUrl.replace("/embed/", "/player/")
                        Triple("LixPlay HD", clean, 1)
                    }
                    actualUrl.contains("do7go", ignoreCase = true) ||
                        actualUrl.contains("dood", ignoreCase = true) ||
                        serverId == "7286" -> {
                        Triple("DoodStream", actualUrl, 2)
                    }
                    actualUrl.contains("bysefujedu", ignoreCase = true) ||
                        actualUrl.contains("filemoon", ignoreCase = true) ||
                        serverId == "958695" -> {
                        Triple("MoonStream", actualUrl, 3)
                    }
                    actualUrl.contains("voe", ignoreCase = true) || serverId == "1230" -> {
                        Triple("Voe HD", actualUrl, 4)
                    }
                    actualUrl.contains("streamwish", ignoreCase = true) || serverId == "38585" -> {
                        Triple("StreamWish", actualUrl, 5)
                    }
                    actualUrl.contains("vidhide", ignoreCase = true) || serverId == "576857" -> {
                        Triple("VidHide", actualUrl, 6)
                    }
                    actualUrl.contains("streamtape", ignoreCase = true) || serverId == "8309" -> {
                        Triple("StreamTape", actualUrl, 7)
                    }
                    actualUrl.contains("mixdrop", ignoreCase = true) || serverId == "3889" -> {
                        Triple("MixDrop", actualUrl, 8)
                    }
                    else -> {
                        val host = URL_HOST_REGEX.find(actualUrl)?.groupValues?.get(1) ?: "Servidor"
                        Triple(host.substringBefore(".").replaceFirstChar { it.uppercase() }, actualUrl, 9)
                    }
                }

                servers.add(
                    VideoServer(
                        serverId = serverId,
                        serverName = friendlyName,
                        languageLabel = langLabel,
                        isSpanish = isSpanish,
                        embedUrl = actualUrl,
                        directPlayerUrl = playerUrl,
                        isPrimeload = isPrimeload,
                        priority = priority
                    )
                )
            }

            // 1) Parse full JSON arrays ("initialLinks":[...], "links_online":[...]) safely even with nested subtitles:[{...}]
            for (marker in listOf("\"initialLinks\":[", "\"links_online\":[")) {
                var searchFrom = 0
                while (true) {
                    val idx = payload.indexOf(marker, startIndex = searchFrom)
                    if (idx == -1) break
                    val arrayStart = idx + marker.length - 1
                    val arrayText = extractBalancedJsonStatic(payload, arrayStart, '[', ']')
                    if (arrayText != null) {
                        runCatching {
                            val arr = JSONArray(arrayText)
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                val srv = obj.opt("server")?.toString().orEmpty()
                                val lang = obj.opt("lang")?.toString().orEmpty().ifBlank { "192" }
                                val link = obj.optString("link")
                                addServerEntry(srv, lang, link)
                            }
                        }
                        searchFrom = arrayStart + arrayText.length
                    } else {
                        searchFrom = idx + marker.length
                    }
                }
            }

            // 2) Fallback regexes if array framing wasn't captured
            if (servers.isEmpty()) {
                for (m in SERVER_OBJECT_REGEX.findAll(payload)) {
                    val obj = m.value
                    val fullLink = m.groupValues[1]
                    val srvId = SERVER_FIELD_REGEX.find(obj)?.groupValues?.get(1).orEmpty().ifBlank { "srv" }
                    val langCode = LANG_FIELD_REGEX.find(obj)?.groupValues?.get(1).orEmpty().ifBlank { "192" }
                    addServerEntry(srvId, langCode, fullLink)
                }
            }
            if (servers.isEmpty()) {
                for (m in SERVER_TOKEN_REGEX.findAll(payload)) {
                    addServerEntry(m.groupValues[1], m.groupValues[2], m.groupValues[3])
                }
            }
            if (servers.isEmpty()) {
                for (m in SERVER_ALT_REGEX.findAll(payload)) {
                    addServerEntry("srv", "192", m.groupValues[1])
                }
            }
            return servers.sortedBy { it.priority }
        }

        internal fun parseLinksOnlineJsonArray(arr: JSONArray?): List<VideoServer> {
            if (arr == null || arr.length() == 0) return emptyList()
            return parseServersInternal(JSONObject().put("links_online", arr).toString())
        }

        internal fun extractBalancedJsonStatic(
            source: String,
            startIndex: Int,
            open: Char,
            close: Char
        ): String? {
            if (startIndex < 0 || startIndex >= source.length || source[startIndex] != open) return null
            var depth = 0
            var inString = false
            var escape = false
            for (i in startIndex until source.length) {
                val c = source[i]
                if (escape) {
                    escape = false
                    continue
                }
                if (c == '\\' && inString) {
                    escape = true
                    continue
                }
                if (c == '"') {
                    inString = !inString
                    continue
                }
                if (!inString) {
                    if (c == open) depth++
                    else if (c == close) {
                        depth--
                        if (depth == 0) return source.substring(startIndex, i + 1)
                    }
                }
            }
            return null
        }

        private fun decodeEmbedShortenerJwtStatic(jwt: String): Pair<String, String>? {
            return runCatching {
                val parts = jwt.split(".")
                if (parts.size < 2) return null
                val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
                val json = JSONObject(String(payloadBytes, Charsets.UTF_8))
                val encodedLink = json.optString("link")
                if (encodedLink.isBlank()) return null
                val linkBytes = Base64.decode(encodedLink, Base64.DEFAULT)
                val realUrl = String(linkBytes, Charsets.UTF_8).trim()
                val serverId = json.optString("server")
                realUrl to serverId
            }.getOrNull()
        }

        internal fun buildRankedTopTen(
            mostViewedDoramas: List<DoramaSummary>,
            featuredSlides: List<DoramaSummary>,
            fallbackDoramas: List<DoramaSummary>
        ): List<DoramaSummary> {
            return (mostViewedDoramas + featuredSlides.filter { it.contentType == "dorama" } + fallbackDoramas)
                .filter { it.contentType == "dorama" && it.slug.isNotBlank() }
                .distinctBy { it.slug }
                .take(10)
        }

        internal fun parseGraphQlSummaryItems(
            itemsArray: JSONArray?,
            contentType: String
        ): List<DoramaSummary> {
            if (itemsArray == null || itemsArray.length() == 0) return emptyList()
            val section = if (contentType == "pelicula") "peliculas" else "doramas"
            val defaultBadge = if (contentType == "pelicula") "Película" else "Sub Español"
            return buildList(itemsArray.length()) {
                for (i in 0 until itemsArray.length()) {
                    val obj = itemsArray.optJSONObject(i) ?: continue
                    val slug = obj.optString("slug").trim()
                    if (slug.isBlank()) continue
                    val nameEs = obj.optString("name_es").trim()
                    val nameOrig = obj.optString("name").trim()
                    val title = decodeHtmlEntitiesStatic(
                        nameEs.ifBlank { nameOrig }.ifBlank { slug.replace("-", " ") }
                    )
                    val posterPath = obj.optString("poster_path").trim()
                    val posterDirect = obj.optString("poster").trim()
                    val backdropPath = obj.optString("backdrop_path").trim()
                    val backdropDirect = obj.optString("backdrop").trim()

                    val posterUrl = when {
                        posterPath.isNotBlank() -> toTmdbUrlStatic(posterPath, "w342")
                        posterDirect.isNotBlank() -> posterDirect
                        else -> ""
                    }
                    val backdropUrl = when {
                        backdropPath.isNotBlank() -> toTmdbUrlStatic(backdropPath, "w780")
                        backdropDirect.isNotBlank() -> backdropDirect
                        else -> posterUrl
                    }
                    val rawDate = obj.optString("first_air_date")
                        .ifBlank { obj.optString("release_date") }
                    val year = if (rawDate.length >= 4 && rawDate.take(4).all { it.isDigit() }) {
                        rawDate.take(4)
                    } else {
                        ""
                    }
                    val badge = if (contentType == "dorama" && obj.has("isFinish")) {
                        if (obj.optBoolean("isFinish")) "Finalizado" else "En emisión"
                    } else {
                        defaultBadge
                    }
                    add(
                        DoramaSummary(
                            slug = slug,
                            title = title,
                            posterUrl = posterUrl,
                            backdropUrl = backdropUrl,
                            contentType = contentType,
                            year = year,
                            badge = badge,
                            href = "/$section/$slug"
                        )
                    )
                }
            }
        }

        private fun toTmdbUrlStatic(pathOrUrl: String, width: String): String {
            if (pathOrUrl.isBlank()) return ""
            if (pathOrUrl.startsWith("http")) return pathOrUrl
            val clean = if (pathOrUrl.startsWith("/")) pathOrUrl else "/$pathOrUrl"
            return "https://image.tmdb.org/t/p/$width$clean"
        }

        private fun decodeHtmlEntitiesStatic(text: String): String {
            return text
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&#x27;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")
        }

        private fun optCleanStringStatic(obj: JSONObject, key: String): String {
            if (obj.isNull(key)) return ""
            val value = obj.optString(key, "").trim()
            return if (value.equals("null", ignoreCase = true)) "" else value
        }

        internal fun parseGraphQlEpisodesArray(
            items: JSONArray?,
            doramaTitle: String,
            fallbackStill: String,
            defaultSeasonNumber: Int
        ): List<EpisodeItem> {
            if (items == null || items.length() == 0) return emptyList()
            return buildList(items.length()) {
                for (i in 0 until items.length()) {
                    val obj = items.optJSONObject(i) ?: continue
                    val epSlug = optCleanStringStatic(obj, "slug")
                    if (epSlug.isBlank()) continue
                    val epNum = obj.optInt("episode_number", i + 1)
                    val sNum = obj.optInt("season_number", defaultSeasonNumber)
                    val rawTitle = optCleanStringStatic(obj, "name_es")
                        .ifBlank { optCleanStringStatic(obj, "name") }
                        .ifBlank { "$doramaTitle ${sNum}x$epNum" }
                    val stillPath = optCleanStringStatic(obj, "still_path")
                    val stillUrl = if (stillPath.isNotBlank()) toTmdbUrlStatic(stillPath, "w342") else fallbackStill
                    add(
                        EpisodeItem(
                            id = optCleanStringStatic(obj, "_id").ifBlank { epSlug },
                            slug = epSlug,
                            title = decodeHtmlEntitiesStatic(rawTitle),
                            seasonNumber = sNum,
                            episodeNumber = epNum,
                            stillUrl = stillUrl,
                            dateString = optCleanStringStatic(obj, "date_string"),
                            href = "/capitulos/$epSlug"
                        )
                    )
                }
            }
        }

        internal fun mergeEpisodeLists(
            primary: List<EpisodeItem>,
            secondary: List<EpisodeItem>,
            fallbackStill: String
        ): List<EpisodeItem> {
            if (primary.isEmpty() && secondary.isEmpty()) return emptyList()
            val bySlug = LinkedHashMap<String, EpisodeItem>()
            for (item in primary + secondary) {
                if (item.slug.isBlank()) continue
                val existing = bySlug[item.slug]
                if (existing == null) {
                    bySlug[item.slug] = item
                } else {
                    val pickStill = when {
                        existing.stillUrl.isNotBlank() && existing.stillUrl != fallbackStill -> existing.stillUrl
                        item.stillUrl.isNotBlank() -> item.stillUrl
                        else -> existing.stillUrl
                    }
                    val pickDate = existing.dateString.ifBlank { item.dateString }
                    val pickTitle = if (existing.title.isNotBlank() && existing.title != existing.slug) {
                        existing.title
                    } else {
                        item.title.ifBlank { existing.title }
                    }
                    bySlug[item.slug] = existing.copy(
                        title = pickTitle,
                        stillUrl = pickStill,
                        dateString = pickDate
                    )
                }
            }
            return bySlug.values.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        }
    }

    private suspend fun fetchHtml(
        url: String,
        referer: String = BASE_URL,
        useCache: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        if (useCache) {
            val cached = htmlCache[url]
            if (cached != null && (System.currentTimeMillis() - cached.timestampMs) < CACHE_TTL_MS) {
                return@withContext cached.body
            }
        }
        val request = Request.Builder()
            .url(url)
            .apply {
                if (!useCache) cacheControl(CacheControl.FORCE_NETWORK)
            }
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
            .header("Referer", referer)
            .build()
        val body = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("No se pudo cargar el contenido (HTTP ${response.code})")
            }
            response.body?.string().orEmpty()
        }
        if (useCache && body.isNotBlank() && body.length <= 512_000) {
            if (htmlCache.size >= 8) htmlCache.clear()
            htmlCache[url] = CachedHtml(body, System.currentTimeMillis())
        }
        body
    }

    private suspend fun fetchOptionalHtml(url: String, useCache: Boolean = true): String {
        return withTimeoutOrNull(SECONDARY_PAGE_TIMEOUT_MS) {
            runCatching { fetchHtml(url, useCache = useCache) }.getOrNull()
        }.orEmpty()
    }

    private suspend fun executeGraphQl(
        query: String,
        variables: JSONObject
    ): JSONObject? = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject()
            .put("query", query)
            .put("variables", variables)
            .toString()
        val request = Request.Builder()
            .url(GRAPHQL_URL)
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("Origin", BASE_URL)
            .header("Referer", "$BASE_URL/")
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val raw = response.body?.string().orEmpty()
            if (raw.isBlank()) return@use null
            runCatching { JSONObject(raw).optJSONObject("data") }.getOrNull()
        }
    }

    private suspend fun fetchDoramaGraphQlPage(
        page: Int,
        limit: Int = 48,
        sort: String = "POPULARITY_DESC",
        genreSlug: String? = null,
        labelSlug: String? = null
    ): CatalogPage? = withTimeoutOrNull(SECONDARY_PAGE_TIMEOUT_MS) {
        runCatching {
            val filterObj = JSONObject().apply {
                if (!genreSlug.isNullOrBlank()) put("genreSlug", genreSlug)
                if (!labelSlug.isNullOrBlank()) put("labelSlug", labelSlug)
            }
            val vars = JSONObject()
                .put("page", page)
                .put("limit", limit)
                .put("sort", sort)
                .put("filter", filterObj)
            val data = executeGraphQl(GQL_PAGINATION_DORAMA, vars) ?: return@runCatching null
            val pag = data.optJSONObject("paginationDorama") ?: return@runCatching null
            val items = parseGraphQlSummaryItems(pag.optJSONArray("items"), "dorama")
                .distinctBy { it.slug }
            val hasNext = pag.optJSONObject("pageInfo")?.optBoolean("hasNextPage", false) ?: false
            CatalogPage(items = items, page = page, hasNextPage = hasNext)
        }.getOrNull()
    }

    private suspend fun fetchMovieGraphQlPage(
        page: Int,
        limit: Int = 48,
        sort: String = "POPULARITY_DESC"
    ): CatalogPage? = withTimeoutOrNull(SECONDARY_PAGE_TIMEOUT_MS) {
        runCatching {
            val vars = JSONObject()
                .put("page", page)
                .put("limit", limit)
                .put("sort", sort)
                .put("filter", JSONObject())
            val data = executeGraphQl(GQL_PAGINATION_MOVIE, vars) ?: return@runCatching null
            val pag = data.optJSONObject("paginationMovie") ?: return@runCatching null
            val items = parseGraphQlSummaryItems(pag.optJSONArray("items"), "pelicula")
                .distinctBy { it.slug }
            val hasNext = pag.optJSONObject("pageInfo")?.optBoolean("hasNextPage", false) ?: false
            CatalogPage(items = items, page = page, hasNextPage = hasNext)
        }.getOrNull()
    }

    suspend fun fetchMoreHomeDoramas(page: Int): CatalogPage = withContext(Dispatchers.Default) {
        val gqlPage = fetchDoramaGraphQlPage(page = page, limit = 48, sort = "POPULARITY_DESC")
        if (gqlPage != null) return@withContext gqlPage
        CatalogPage(emptyList(), page, false)
    }

    suspend fun fetchHomeFeed(forceRefresh: Boolean = false): HomeFeed = withContext(Dispatchers.Default) {
        if (!forceRefresh) {
            val cached = homeFeedCache
            if (cached != null && (System.currentTimeMillis() - cached.timestampMs) < HOME_CACHE_TTL_MS) {
                return@withContext cached.value
            }
        }
        coroutineScope {
            val homeHtmlDef = async { fetchOptionalHtml(HOME_SUB_ES_URL, useCache = !forceRefresh) }
            val topPopDef = async { fetchDoramaGraphQlPage(page = 1, limit = 36, sort = "POPULARITY_DESC") }
            val recentDoramasDef = async { fetchDoramaGraphQlPage(page = 1, limit = 14, sort = "CREATEDAT_DESC") }
            val medicalDef = async { fetchDoramaGraphQlPage(page = 1, limit = 12, sort = "POPULARITY_DESC", labelSlug = "medico") }
            val mafiaCrimeDef = async { fetchDoramaGraphQlPage(page = 1, limit = 12, sort = "POPULARITY_DESC", genreSlug = "crimen") }
            val moviesPage1Def = async { fetchMovieGraphQlPage(page = 1, limit = 20, sort = "POPULARITY_DESC") }

            val html = homeHtmlDef.await()
            val topPop1 = topPopDef.await()?.items.orEmpty()
            val recentDoramas = recentDoramasDef.await()?.items.orEmpty()
            val medicalList = medicalDef.await()?.items.orEmpty()
            val mafiaCrimeList = mafiaCrimeDef.await()?.items.orEmpty()
            val gqlMovies = moviesPage1Def.await()?.items.orEmpty()

            discoverGenresFromHtml(html)

            val rscText = extractRscPayload(html)
            var featuredFromSlides = parseHeroSlides(rscText)
            val homeCards = parseAnchorCards(html)
            var recentEpisodes = parseRecentEpisodes(html)
            var rootCards: List<DoramaSummary> = emptyList()

            if (html.isBlank() || featuredFromSlides.isEmpty() || recentEpisodes.isEmpty()) {
                val rootHtml = fetchOptionalHtml(BASE_URL, useCache = true)
                if (html.isBlank() && rootHtml.isBlank() && topPop1.isEmpty()) {
                    throw IllegalStateException("No se pudo conectar con el servidor de catálogo")
                }
                discoverGenresFromHtml(rootHtml)
                if (featuredFromSlides.isEmpty()) {
                    featuredFromSlides = parseHeroSlides(extractRscPayload(rootHtml))
                }
                if (recentEpisodes.isEmpty()) {
                    recentEpisodes = parseRecentEpisodes(rootHtml)
                }
                if (rootHtml.isNotBlank()) {
                    rootCards = parseAnchorCards(rootHtml)
                }
            }

            val doramas = (recentDoramas.take(10) + topPop1 + homeCards + rootCards)
                .filter { it.contentType == "dorama" }
                .distinctBy { it.slug }

            val topTen = buildRankedTopTen(
                mostViewedDoramas = topPop1.take(10),
                featuredSlides = featuredFromSlides,
                fallbackDoramas = (rootCards + homeCards).filter { it.contentType == "dorama" }
            )

            val movies = (gqlMovies + homeCards + rootCards)
                .filter { it.contentType == "pelicula" }
                .distinctBy { it.slug }

            val featured = if (featuredFromSlides.isNotEmpty()) {
                featuredFromSlides
            } else {
                topTen.take(8).ifEmpty { doramas.take(8) }
            }

            HomeFeed(
                featured = featured.distinctBy { it.slug },
                topTenDoramas = topTen,
                recentEpisodes = recentEpisodes.distinctBy { it.slug },
                medicalDoramas = medicalList.distinctBy { it.slug },
                mafiaCrimeDoramas = mafiaCrimeList.distinctBy { it.slug },
                popularDoramas = doramas,
                movies = movies
            ).also { feed ->
                if (doramas.isNotEmpty() || topTen.isNotEmpty()) {
                    homeFeedCache = CachedEntry(feed, System.currentTimeMillis())
                }
            }
        }
    }

    suspend fun fetchCatalogPage(
        filterKey: String = "all",
        page: Int = 1,
        forceRefresh: Boolean = false
    ): CatalogPage = withContext(Dispatchers.Default) {
        val useCache = !forceRefresh
        val cacheKey = "${filterKey}_$page"
        if (useCache) {
            val cached = catalogCache[cacheKey]
            if (cached != null && (System.currentTimeMillis() - cached.timestampMs) < CACHE_TTL_MS) {
                return@withContext cached.value
            }
        }
        val result: CatalogPage = when {
            filterKey == "peliculas" -> {
                if (page <= 1) {
                    coroutineScope {
                        val m1Def = async { fetchMovieGraphQlPage(page = 1, limit = 48, sort = "POPULARITY_DESC") }
                        val m2Def = async { fetchMovieGraphQlPage(page = 2, limit = 48, sort = "POPULARITY_DESC") }
                        val m1 = m1Def.await()
                        val m2 = m2Def.await()
                        val gqlCombined = ((m1?.items.orEmpty()) + (m2?.items.orEmpty())).distinctBy { it.slug }
                        if (gqlCombined.isNotEmpty()) {
                            val lastPage = if (!m2?.items.isNullOrEmpty()) 2 else 1
                            val hasNext = if (lastPage == 2) m2?.hasNextPage ?: false else m1?.hasNextPage ?: false
                            return@coroutineScope CatalogPage(items = gqlCombined, page = lastPage, hasNextPage = hasNext)
                        }
                        val p1Html = runCatching { fetchHtml("$BASE_URL/peliculas", useCache = useCache) }.getOrNull().orEmpty()
                        if (p1Html.isBlank()) throw IllegalStateException("No se pudieron cargar las películas")
                        val items = parseAnchorCards(p1Html).filter { it.contentType == "pelicula" }.distinctBy { it.slug }
                        CatalogPage(items = items, page = 1, hasNextPage = false)
                    }
                } else {
                    val gql = fetchMovieGraphQlPage(page = page, limit = 48, sort = "POPULARITY_DESC")
                    if (gql != null) return@withContext gql
                    CatalogPage(emptyList(), page, false)
                }
            }

            filterKey == "doramas" -> {
                if (page <= 1) {
                    coroutineScope {
                        val d1Def = async { fetchDoramaGraphQlPage(page = 1, limit = 48, sort = "POPULARITY_DESC") }
                        val d2Def = async { fetchDoramaGraphQlPage(page = 2, limit = 48, sort = "POPULARITY_DESC") }
                        val d1 = d1Def.await()
                        val d2 = d2Def.await()
                        val gqlCombined = ((d1?.items.orEmpty()) + (d2?.items.orEmpty())).distinctBy { it.slug }
                        if (gqlCombined.isNotEmpty()) {
                            val lastPage = if (!d2?.items.isNullOrEmpty()) 2 else 1
                            val hasNext = if (lastPage == 2) d2?.hasNextPage ?: false else d1?.hasNextPage ?: false
                            return@coroutineScope CatalogPage(items = gqlCombined, page = lastPage, hasNextPage = hasNext)
                        }
                        val p1Html = runCatching { fetchHtml("$BASE_URL/doramas", useCache = useCache) }.getOrNull().orEmpty()
                        if (p1Html.isBlank()) throw IllegalStateException("No se pudieron cargar los doramas")
                        discoverGenresFromHtml(p1Html)
                        val items = parseAnchorCards(p1Html).filter { it.contentType == "dorama" }.distinctBy { it.slug }
                        CatalogPage(items = items, page = 1, hasNextPage = false)
                    }
                } else {
                    val gql = fetchDoramaGraphQlPage(page = page, limit = 48, sort = "POPULARITY_DESC")
                    if (gql != null) return@withContext gql
                    CatalogPage(emptyList(), page, false)
                }
            }

            filterKey.startsWith("genre:") -> {
                val requestedSlug = filterKey.removePrefix("genre:").trim()
                fetchGenreCatalogPage(requestedSlug, page, useCache)
            }

            filterKey.startsWith("label:") -> {
                val requestedSlug = filterKey.removePrefix("label:").trim()
                fetchLabelCatalogPage(requestedSlug, page, useCache)
            }

            filterKey.startsWith("theme:") -> {
                val themeKey = filterKey.removePrefix("theme:").trim()
                fetchThemeCatalogPage(themeKey, page, useCache)
            }

            else -> coroutineScope {
                if (page <= 1) {
                    val d1Def = async { fetchDoramaGraphQlPage(page = 1, limit = 48, sort = "POPULARITY_DESC") }
                    val d2Def = async { fetchDoramaGraphQlPage(page = 2, limit = 48, sort = "POPULARITY_DESC") }
                    val m1Def = async { fetchMovieGraphQlPage(page = 1, limit = 36, sort = "POPULARITY_DESC") }

                    val d1 = d1Def.await()
                    val d2 = d2Def.await()
                    val m1 = m1Def.await()

                    val doramaItems = ((d1?.items.orEmpty()) + (d2?.items.orEmpty())).distinctBy { it.slug }
                    val movieItems = m1?.items.orEmpty().distinctBy { it.slug }
                    if (doramaItems.isNotEmpty() || movieItems.isNotEmpty()) {
                        val combined = interleaveLists(doramaItems, movieItems)
                            .distinctBy { "${it.contentType}_${it.slug}" }
                        val lastPage = if (!d2?.items.isNullOrEmpty()) 2 else 1
                        val hasNext = (if (lastPage == 2) d2?.hasNextPage else d1?.hasNextPage) ?: false
                        return@coroutineScope CatalogPage(items = combined, page = lastPage, hasNextPage = hasNext)
                    }

                    val d1Html = runCatching { fetchHtml("$BASE_URL/doramas", useCache = useCache) }.getOrNull().orEmpty()
                    val m1Html = runCatching { fetchHtml("$BASE_URL/peliculas", useCache = useCache) }.getOrNull().orEmpty()
                    if (d1Html.isBlank() && m1Html.isBlank()) {
                        throw IllegalStateException("No se pudo cargar el catálogo")
                    }
                    discoverGenresFromHtml(d1Html)
                    val fallbackCombined = interleaveLists(
                        parseAnchorCards(d1Html).filter { it.contentType == "dorama" }.distinctBy { it.slug },
                        parseAnchorCards(m1Html).filter { it.contentType == "pelicula" }.distinctBy { it.slug }
                    ).distinctBy { "${it.contentType}_${it.slug}" }
                    CatalogPage(items = fallbackCombined, page = 1, hasNextPage = false)
                } else {
                    val doramasDef = async { fetchDoramaGraphQlPage(page = page, limit = 48, sort = "POPULARITY_DESC") }
                    val moviesDef = async { fetchMovieGraphQlPage(page = page, limit = 24, sort = "POPULARITY_DESC") }
                    val dPage = doramasDef.await()
                    val mPage = moviesDef.await()
                    val doramaItems = dPage?.items.orEmpty()
                    val movieItems = mPage?.items.orEmpty()
                    val combined = interleaveLists(doramaItems, movieItems)
                        .distinctBy { "${it.contentType}_${it.slug}" }
                    val hasNext = (dPage?.hasNextPage ?: false) || (mPage?.hasNextPage ?: false)
                    CatalogPage(items = combined, page = page, hasNextPage = hasNext)
                }
            }
        }
        if (result.items.isNotEmpty()) {
            if (catalogCache.size >= 16) catalogCache.clear()
            catalogCache[cacheKey] = CachedEntry(result, System.currentTimeMillis())
        }
        result
    }

    private suspend fun fetchGenreCatalogPage(
        requestedSlug: String,
        page: Int,
        useCache: Boolean
    ): CatalogPage {
        val candidateSlugs = resolveGenreCandidateSlugs(requestedSlug)
        for (slug in candidateSlugs) {
            if (page <= 1) {
                val (g1, g2) = coroutineScope {
                    val d1 = async { fetchDoramaGraphQlPage(page = 1, limit = 48, sort = "POPULARITY_DESC", genreSlug = slug) }
                    val d2 = async { fetchDoramaGraphQlPage(page = 2, limit = 48, sort = "POPULARITY_DESC", genreSlug = slug) }
                    d1.await() to d2.await()
                }
                val combined = ((g1?.items.orEmpty()) + (g2?.items.orEmpty())).distinctBy { it.slug }
                if (combined.isNotEmpty()) {
                    val lastPage = if (!g2?.items.isNullOrEmpty()) 2 else 1
                    val hasNext = if (lastPage == 2) g2?.hasNextPage ?: false else g1?.hasNextPage ?: false
                    return CatalogPage(items = combined, page = lastPage, hasNextPage = hasNext)
                }
                val html = runCatching { fetchHtml("$BASE_URL/generos/$slug", useCache = useCache) }.getOrNull().orEmpty()
                if (html.isNotBlank()) {
                    val cards = parseAnchorCards(html).distinctBy { "${it.contentType}_${it.slug}" }
                    if (cards.isNotEmpty()) {
                        return CatalogPage(items = cards, page = 1, hasNextPage = false)
                    }
                }
            } else {
                val gql = fetchDoramaGraphQlPage(page = page, limit = 48, sort = "POPULARITY_DESC", genreSlug = slug)
                if (gql != null && gql.items.isNotEmpty()) {
                    return gql
                }
            }
        }
        val fallbackTerm = requestedSlug.replace("-", " ")
        return searchCatalogPage(fallbackTerm, page)
    }

    private suspend fun fetchLabelCatalogPage(
        labelSlug: String,
        page: Int,
        useCache: Boolean
    ): CatalogPage {
        if (page <= 1) {
            val (l1, l2) = coroutineScope {
                val d1 = async { fetchDoramaGraphQlPage(page = 1, limit = 48, sort = "POPULARITY_DESC", labelSlug = labelSlug) }
                val d2 = async { fetchDoramaGraphQlPage(page = 2, limit = 48, sort = "POPULARITY_DESC", labelSlug = labelSlug) }
                d1.await() to d2.await()
            }
            val combined = ((l1?.items.orEmpty()) + (l2?.items.orEmpty())).distinctBy { it.slug }
            if (combined.isNotEmpty()) {
                val lastPage = if (!l2?.items.isNullOrEmpty()) 2 else 1
                val hasNext = if (lastPage == 2) l2?.hasNextPage ?: false else l1?.hasNextPage ?: false
                return CatalogPage(items = combined, page = lastPage, hasNextPage = hasNext)
            }
            val html = runCatching { fetchHtml("$BASE_URL/etiquetas/$labelSlug", useCache = useCache) }.getOrNull().orEmpty()
            if (html.isNotBlank()) {
                val cards = parseAnchorCards(html).distinctBy { "${it.contentType}_${it.slug}" }
                if (cards.isNotEmpty()) {
                    return CatalogPage(items = cards, page = 1, hasNextPage = false)
                }
            }
        } else {
            val gql = fetchDoramaGraphQlPage(page = page, limit = 48, sort = "POPULARITY_DESC", labelSlug = labelSlug)
            if (gql != null && gql.items.isNotEmpty()) {
                return gql
            }
        }
        return searchCatalogPage(labelSlug.replace("-", " "), page)
    }

    private suspend fun fetchThemeCatalogPage(
        themeKey: String,
        page: Int,
        useCache: Boolean
    ): CatalogPage = when (themeKey) {
        "medicos" -> {
            if (page <= 1) {
                coroutineScope {
                    val m1 = async { fetchDoramaGraphQlPage(page = 1, limit = 48, sort = "POPULARITY_DESC", labelSlug = "medico") }
                    val m2 = async { fetchDoramaGraphQlPage(page = 1, limit = 48, sort = "POPULARITY_DESC", labelSlug = "medicina") }
                    val r1 = m1.await()
                    val r2 = m2.await()
                    val combined = ((r1?.items.orEmpty()) + (r2?.items.orEmpty())).distinctBy { it.slug }
                    if (combined.isNotEmpty()) {
                        CatalogPage(items = combined, page = 1, hasNextPage = r1?.hasNextPage ?: false)
                    } else {
                        searchCatalogPage("medico", 1)
                    }
                }
            } else {
                fetchDoramaGraphQlPage(page = page, limit = 48, sort = "POPULARITY_DESC", labelSlug = "medico")
                    ?: CatalogPage(emptyList(), page, false)
            }
        }

        "mafia" -> {
            if (page <= 1) {
                coroutineScope {
                    val mafiaSearch = async {
                        runCatching {
                            val vars = JSONObject().put("input", "mafia").put("page", 1).put("perPage", 16)
                            val obj = executeGraphQl(GQL_SEARCH_DORAMAS, vars)?.optJSONObject("searchFullDoramas")
                            parseGraphQlSummaryItems(obj?.optJSONArray("items"), "dorama")
                        }.getOrDefault(emptyList())
                    }
                    val crimePage = async {
                        fetchDoramaGraphQlPage(page = 1, limit = 48, sort = "POPULARITY_DESC", genreSlug = "crimen")
                    }
                    val mList = mafiaSearch.await()
                    val cRes = crimePage.await()
                    val combined = (mList + cRes?.items.orEmpty()).distinctBy { it.slug }
                    if (combined.isNotEmpty()) {
                        CatalogPage(items = combined, page = 1, hasNextPage = cRes?.hasNextPage ?: true)
                    } else {
                        searchCatalogPage("mafia", 1)
                    }
                }
            } else {
                fetchDoramaGraphQlPage(page = page, limit = 48, sort = "POPULARITY_DESC", genreSlug = "crimen")
                    ?: CatalogPage(emptyList(), page, false)
            }
        }

        "legal" -> {
            if (page <= 1) {
                coroutineScope {
                    val leyesDef = async { fetchDoramaGraphQlPage(page = 1, limit = 48, sort = "POPULARITY_DESC", labelSlug = "leyes") }
                    val legalDef = async { fetchDoramaGraphQlPage(page = 1, limit = 36, sort = "POPULARITY_DESC", labelSlug = "legal") }
                    val fiscalesDef = async { fetchDoramaGraphQlPage(page = 1, limit = 36, sort = "POPULARITY_DESC", labelSlug = "fiscales") }
                    val lRes = leyesDef.await()
                    val combined = (lRes?.items.orEmpty() + legalDef.await()?.items.orEmpty() + fiscalesDef.await()?.items.orEmpty())
                        .distinctBy { it.slug }
                    if (combined.isNotEmpty()) {
                        CatalogPage(items = combined, page = 1, hasNextPage = lRes?.hasNextPage ?: false)
                    } else {
                        searchCatalogPage("abogado", 1)
                    }
                }
            } else {
                fetchDoramaGraphQlPage(page = page, limit = 48, sort = "POPULARITY_DESC", labelSlug = "leyes")
                    ?: CatalogPage(emptyList(), page, false)
            }
        }

        "suspenso" -> {
            if (page <= 1) {
                coroutineScope {
                    val thrillerDef = async { fetchDoramaGraphQlPage(page = 1, limit = 48, sort = "POPULARITY_DESC", genreSlug = "thriller") }
                    val suspDef = async { fetchDoramaGraphQlPage(page = 1, limit = 24, sort = "POPULARITY_DESC", labelSlug = "suspenso") }
                    val tRes = thrillerDef.await()
                    val combined = (tRes?.items.orEmpty() + suspDef.await()?.items.orEmpty()).distinctBy { it.slug }
                    if (combined.isNotEmpty()) {
                        CatalogPage(items = combined, page = 1, hasNextPage = tRes?.hasNextPage ?: false)
                    } else {
                        fetchGenreCatalogPage("thriller", 1, useCache)
                    }
                }
            } else {
                fetchDoramaGraphQlPage(page = page, limit = 48, sort = "POPULARITY_DESC", genreSlug = "thriller")
                    ?: CatalogPage(emptyList(), page, false)
            }
        }

        "historico" -> {
            if (page <= 1) {
                coroutineScope {
                    val histLabelDef = async { fetchDoramaGraphQlPage(page = 1, limit = 48, sort = "POPULARITY_DESC", labelSlug = "historico") }
                    val histGenreDef = async { fetchDoramaGraphQlPage(page = 1, limit = 36, sort = "POPULARITY_DESC", genreSlug = "history") }
                    val lRes = histLabelDef.await()
                    val combined = (lRes?.items.orEmpty() + histGenreDef.await()?.items.orEmpty()).distinctBy { it.slug }
                    if (combined.isNotEmpty()) {
                        CatalogPage(items = combined, page = 1, hasNextPage = lRes?.hasNextPage ?: false)
                    } else {
                        fetchGenreCatalogPage("history", 1, useCache)
                    }
                }
            } else {
                fetchDoramaGraphQlPage(page = page, limit = 48, sort = "POPULARITY_DESC", labelSlug = "historico")
                    ?: CatalogPage(emptyList(), page, false)
            }
        }

        else -> fetchGenreCatalogPage(themeKey, page, useCache)
    }

    private suspend fun resolveGenreCandidateSlugs(requestedSlug: String): List<String> {
        if (discoveredGenreSlugs.isEmpty()) {
            runCatching {
                val html = fetchHtml("$BASE_URL/doramas", useCache = true)
                discoverGenresFromHtml(html)
            }
        }
        val candidates = linkedSetOf(requestedSlug)
        val keywords = when (requestedSlug) {
            "accion" -> listOf("accion", "action")
            "romance" -> listOf("romance", "romantic", "comedia-romantica")
            "comedia" -> listOf("comedia", "comedy")
            "drama" -> listOf("drama", "melodrama")
            "fantasia" -> listOf("fantasia", "fantasy", "sci-fi-fantasy")
            "suspenso" -> listOf("suspenso", "thriller")
            "misterio" -> listOf("misterio", "mystery")
            "historico" -> listOf("historico", "epoca", "history")
            "escolar" -> listOf("escolar", "juvenil", "school")
            "ciencia-ficcion" -> listOf("ciencia-ficcion", "sci-fi", "fantasia")
            else -> listOf(requestedSlug)
        }
        discoveredGenreSlugs.forEach { (labelLower, slug) ->
            if (keywords.any { kw -> labelLower.contains(kw) || slug.contains(kw) }) {
                candidates.add(slug)
            }
        }
        return candidates.toList()
    }

    private fun discoverGenresFromHtml(html: String) {
        if (html.isBlank()) return
        val found = mutableMapOf<String, String>()
        for (m in GENRE_HREF_REGEX.findAll(html)) {
            val slug = m.groupValues[2].trim().lowercase()
            val label = decodeHtmlEntities(m.groupValues[3].trim()).lowercase()
            if (slug.isNotBlank() && label.isNotBlank()) {
                found[label] = slug
            }
        }
        if (found.isNotEmpty()) {
            discoveredGenreSlugs = discoveredGenreSlugs + found
        }
    }

    private fun hasMorePages(html: String, currentPage: Int, itemCount: Int): Boolean {
        if (html.isBlank()) return false
        val nextPage = currentPage + 1
        return html.contains("page=$nextPage") ||
            html.contains("page%3D$nextPage") ||
            itemCount >= 16
    }

    private fun interleaveLists(first: List<DoramaSummary>, second: List<DoramaSummary>): List<DoramaSummary> {
        val result = ArrayList<DoramaSummary>(first.size + second.size)
        val max = maxOf(first.size, second.size)
        for (i in 0 until max) {
            if (i < first.size) result.add(first[i])
            if (i < second.size && i % 2 == 0) result.add(second[i])
        }
        for (i in second.indices) {
            if (i % 2 != 0) result.add(second[i])
        }
        return result
    }

    suspend fun searchCatalogPage(query: String, page: Int = 1): CatalogPage =
        withContext(Dispatchers.Default) {
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@withContext CatalogPage(emptyList(), page, false)

            val gqlResult = withTimeoutOrNull(SECONDARY_PAGE_TIMEOUT_MS) {
                coroutineScope {
                    val dDef = async {
                        runCatching {
                            val vars = JSONObject().put("input", trimmed).put("page", page).put("perPage", 36)
                            executeGraphQl(GQL_SEARCH_DORAMAS, vars)?.optJSONObject("searchFullDoramas")
                        }.getOrNull()
                    }
                    val mDef = async {
                        runCatching {
                            val vars = JSONObject().put("input", trimmed).put("page", page).put("perPage", 24)
                            executeGraphQl(GQL_SEARCH_MOVIES, vars)?.optJSONObject("searchFullMovies")
                        }.getOrNull()
                    }
                    val dObj = dDef.await()
                    val mObj = mDef.await()
                    if (dObj == null && mObj == null) return@coroutineScope null
                    val dItems = parseGraphQlSummaryItems(dObj?.optJSONArray("items"), "dorama")
                    val mItems = parseGraphQlSummaryItems(mObj?.optJSONArray("items"), "pelicula")
                    val combined = interleaveLists(dItems, mItems)
                        .distinctBy { "${it.contentType}_${it.slug}" }
                    val dHasNext = dObj?.optJSONObject("pageInfo")?.optBoolean("hasNextPage", false) ?: false
                    val mHasNext = mObj?.optJSONObject("pageInfo")?.optBoolean("hasNextPage", false) ?: false
                    CatalogPage(items = combined, page = page, hasNextPage = dHasNext || mHasNext)
                }
            }
            if (gqlResult != null) return@withContext gqlResult

            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val url = if (page <= 1) "$BASE_URL/buscar?q=$encoded" else "$BASE_URL/buscar?q=$encoded&page=$page"
            val html = fetchHtml(url, useCache = true)
            val items = parseAnchorCards(html).distinctBy { "${it.contentType}_${it.slug}" }
            CatalogPage(
                items = items,
                page = page,
                hasNextPage = hasMorePages(html, page, items.size)
            )
        }

    suspend fun fetchDoramaDetail(slug: String, contentType: String = "dorama"): DoramaDetail =
        withContext(Dispatchers.Default) {
            val cacheKey = "${contentType}_$slug"
            val cached = detailCache[cacheKey]
            if (cached != null && (System.currentTimeMillis() - cached.timestampMs) < CACHE_TTL_MS) {
                return@withContext cached.value
            }

            val section = if (contentType == "pelicula") "peliculas" else "doramas"
            val (html, prefetchedSerieId) = coroutineScope {
                val htmlDef = async { fetchHtml("$BASE_URL/$section/$slug", useCache = true) }
                val serieIdDef = async {
                    if (contentType == "dorama") {
                        withTimeoutOrNull(SECONDARY_PAGE_TIMEOUT_MS) {
                            runCatching {
                                executeGraphQl(
                                    GQL_DETAIL_DORAMA_SLUG,
                                    JSONObject().put("slug", slug)
                                )?.optJSONObject("detailDorama")
                                    ?.let { optCleanStringStatic(it, "_id") }
                            }.getOrNull()
                        }
                    } else {
                        null
                    }
                }
                htmlDef.await() to serieIdDef.await()
            }
            val rsc = extractRscPayload(html)

            val title = extractDetailTitle(html, rsc, slug)
            val originalTitle = extractOriginalTitle(rsc, title)
            val synopsis = extractSynopsis(rsc, html)
            val posterUrl = extractPosterFromHtml(html, rsc)
            val backdropUrl = extractBackdropFromRsc(rsc).ifBlank { posterUrl }
            val genres = extractGenres(html)
            val rating = extractRating(html)
            val status = extractStatus(html)
            val year = extractYear(html, rsc)
            val seasons = extractSeasons(rsc)
            val rscEpisodes = extractEpisodesFromDetail(rsc, html, posterUrl, slug, title, contentType)
            val initialSeasonNum = rscEpisodes.firstOrNull()?.seasonNumber
                ?: seasons.firstOrNull()?.seasonNumber
                ?: 1

            var episodes = rscEpisodes
            if (contentType == "dorama") {
                val gqlEpisodes = fetchSeasonEpisodesViaGraphQl(
                    doramaSlug = slug,
                    doramaTitle = title,
                    fallbackStill = posterUrl,
                    seasonNumber = initialSeasonNum,
                    knownSerieId = prefetchedSerieId
                )
                if (gqlEpisodes.isNotEmpty()) {
                    episodes = mergeEpisodeLists(
                        primary = rscEpisodes,
                        secondary = gqlEpisodes,
                        fallbackStill = posterUrl
                    )
                }
            }

            DoramaDetail(
                slug = slug,
                title = title,
                originalTitle = originalTitle,
                synopsis = synopsis,
                posterUrl = posterUrl,
                backdropUrl = backdropUrl,
                contentType = contentType,
                year = year,
                status = status,
                rating = rating,
                genres = genres,
                seasons = seasons.ifEmpty { listOf(SeasonInfo(initialSeasonNum, episodes.size.coerceAtLeast(1))) },
                episodes = episodes
            ).also { detail ->
                if (detailCache.size >= 16) detailCache.clear()
                detailCache[cacheKey] = CachedEntry(detail, System.currentTimeMillis())
            }
        }

    suspend fun fetchSeasonEpisodes(
        doramaSlug: String,
        doramaTitle: String,
        fallbackStill: String,
        seasonNumber: Int
    ): List<EpisodeItem> = withContext(Dispatchers.Default) {
        val gqlEpisodes = fetchSeasonEpisodesViaGraphQl(
            doramaSlug = doramaSlug,
            doramaTitle = doramaTitle,
            fallbackStill = fallbackStill,
            seasonNumber = seasonNumber
        )
        if (gqlEpisodes.isNotEmpty()) {
            return@withContext gqlEpisodes
        }
        val probeSlug = "$doramaSlug-${seasonNumber}x1"
        val html = runCatching { fetchHtml("$BASE_URL/capitulos/$probeSlug") }.getOrNull().orEmpty()
        if (html.isNotBlank()) {
            val parsed = parseSiblingEpisodesFromHtml(html, doramaSlug, doramaTitle, fallbackStill)
                .filter { it.seasonNumber == seasonNumber }
            if (parsed.isNotEmpty()) {
                return@withContext parsed.sortedBy { it.episodeNumber }
            }
        }
        emptyList()
    }

    suspend fun fetchEpisodePlayback(
        episodeSlug: String,
        doramaSlug: String,
        doramaTitle: String,
        fallbackStill: String
    ): EpisodePlaybackData = withContext(Dispatchers.Default) {
        val normalizedPath = if (episodeSlug.startsWith("/")) episodeSlug else "/capitulos/$episodeSlug"
        val html = runCatching { fetchHtml("$BASE_URL$normalizedPath") }.getOrDefault("")
        val rsc = if (html.isNotBlank()) extractRscPayload(html) else ""

        var servers = if (html.isNotBlank()) parseServersFromPayload(rsc, html) else emptyList()
        val cleanDoramaSlug = doramaSlug.ifBlank {
            episodeSlug.replace(Regex("""-\d+x\d+$"""), "")
        }

        if (servers.isEmpty()) {
            servers = fetchEpisodeLinksViaGraphQl(episodeSlug)
        }
        if (servers.isEmpty() && cleanDoramaSlug.isNotBlank()) {
            servers = fetchMovieLinksViaGraphQl(cleanDoramaSlug)
        }

        val siblingsFromHtml = if (html.isNotBlank()) {
            parseSiblingEpisodesFromHtml(
                html = html,
                doramaSlug = cleanDoramaSlug,
                doramaTitle = doramaTitle,
                fallbackStill = fallbackStill
            )
        } else {
            emptyList()
        }

        val currentParsed = Regex("""-(\d+)x(\d+)$""").find(episodeSlug)
        val curSeason = currentParsed?.groupValues?.get(1)?.toIntOrNull() ?: 1
        val curEp = currentParsed?.groupValues?.get(2)?.toIntOrNull() ?: 1

        var sortedSiblings = siblingsFromHtml
            .distinctBy { it.slug }
            .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))

        val initialCurIdx = sortedSiblings.indexOfFirst { it.slug == episodeSlug }
        val needsFullSeasonSiblings = currentParsed != null &&
            cleanDoramaSlug.isNotBlank() &&
            (initialCurIdx == -1 || initialCurIdx == sortedSiblings.lastIndex) &&
            sortedSiblings.size <= 12
        if (needsFullSeasonSiblings) {
            val gqlSiblings = fetchSeasonEpisodesViaGraphQl(
                doramaSlug = cleanDoramaSlug,
                doramaTitle = doramaTitle,
                fallbackStill = fallbackStill,
                seasonNumber = curSeason
            )
            if (gqlSiblings.isNotEmpty()) {
                sortedSiblings = mergeEpisodeLists(
                    primary = sortedSiblings,
                    secondary = gqlSiblings,
                    fallbackStill = fallbackStill
                )
            }
        }

        val curIdx = sortedSiblings.indexOfFirst { it.slug == episodeSlug }
        val prevEp = when {
            curIdx > 0 -> sortedSiblings[curIdx - 1]
            curEp > 1 -> EpisodeItem(
                id = "$cleanDoramaSlug-${curSeason}x${curEp - 1}",
                slug = "$cleanDoramaSlug-${curSeason}x${curEp - 1}",
                title = "$doramaTitle ${curSeason}x${curEp - 1}",
                seasonNumber = curSeason,
                episodeNumber = curEp - 1,
                stillUrl = fallbackStill
            )
            else -> null
        }

        val nextEp = when {
            curIdx >= 0 && curIdx + 1 < sortedSiblings.size -> sortedSiblings[curIdx + 1]
            else -> null
        }

        EpisodePlaybackData(
            episodeSlug = episodeSlug,
            servers = servers,
            siblingEpisodes = sortedSiblings,
            prevEpisode = prevEp,
            nextEpisode = nextEp
        )
    }

    private suspend fun fetchEpisodeLinksViaGraphQl(episodeSlug: String): List<VideoServer> =
        withTimeoutOrNull(SECONDARY_PAGE_TIMEOUT_MS) {
            runCatching {
                val detailData = executeGraphQl(
                    GQL_DETAIL_EPISODE_SLUG,
                    JSONObject().put("slug", episodeSlug)
                )
                val episodeId = detailData?.optJSONObject("detailEpisode")
                    ?.optString("_id")
                    ?.trim()
                    .orEmpty()
                if (episodeId.isBlank()) return@runCatching emptyList()

                val linksData = executeGraphQl(
                    GQL_EPISODE_LINKS,
                    JSONObject().put("episode_id", episodeId)
                )
                val linksArr = linksData?.optJSONObject("getEpisodeLinks")
                    ?.optJSONArray("links_online")
                parseLinksOnlineJsonArray(linksArr)
            }.getOrDefault(emptyList())
        }.orEmpty()

    private suspend fun fetchMovieLinksViaGraphQl(movieSlug: String): List<VideoServer> =
        withTimeoutOrNull(SECONDARY_PAGE_TIMEOUT_MS) {
            runCatching {
                val detailData = executeGraphQl(
                    GQL_DETAIL_MOVIE_SLUG,
                    JSONObject().put("slug", movieSlug)
                )
                val movieObj = detailData?.optJSONObject("detailMovie") ?: return@runCatching emptyList()
                val inlineServers = parseLinksOnlineJsonArray(movieObj.optJSONArray("links_online"))
                val movieId = movieObj.optString("_id").trim()
                if (movieId.isBlank()) return@runCatching inlineServers

                val linksData = executeGraphQl(
                    GQL_MOVIE_LINKS,
                    JSONObject().put("movie_id", movieId)
                )
                val fetchedServers = parseLinksOnlineJsonArray(
                    linksData?.optJSONObject("getMovieLinks")?.optJSONArray("links_online")
                )
                (inlineServers + fetchedServers)
                    .distinctBy { "${it.isSpanish}_${it.directPlayerUrl}" }
                    .sortedBy { it.priority }
            }.getOrDefault(emptyList())
        }.orEmpty()

    private suspend fun fetchSeasonEpisodesViaGraphQl(
        doramaSlug: String,
        doramaTitle: String,
        fallbackStill: String,
        seasonNumber: Int,
        knownSerieId: String? = null
    ): List<EpisodeItem> = withTimeoutOrNull(12_000L) {
        runCatching {
            val serieId = knownSerieId?.takeIf { it.isNotBlank() } ?: run {
                val detailData = executeGraphQl(
                    GQL_DETAIL_DORAMA_SLUG,
                    JSONObject().put("slug", doramaSlug)
                )
                detailData?.optJSONObject("detailDorama")
                    ?.let { optCleanStringStatic(it, "_id") }
                    .orEmpty()
            }
            if (serieId.isBlank()) return@runCatching emptyList()

            val collectedBySlug = LinkedHashMap<String, EpisodeItem>()
            var page = 1
            val maxPages = 25
            while (page <= maxPages) {
                val pagData = executeGraphQl(
                    GQL_PAGINATION_EPISODE,
                    JSONObject()
                        .put("page", page)
                        .put("limit", 100)
                        .put("serie_id", serieId)
                        .put("season_number", seasonNumber)
                )
                val items = pagData?.optJSONObject("paginationEpisode")
                    ?.optJSONArray("items") ?: break
                if (items.length() == 0) break

                val parsedPage = parseGraphQlEpisodesArray(
                    items = items,
                    doramaTitle = doramaTitle,
                    fallbackStill = fallbackStill,
                    defaultSeasonNumber = seasonNumber
                )
                var addedInPage = 0
                for (ep in parsedPage) {
                    if (collectedBySlug.putIfAbsent(ep.slug, ep) == null) {
                        addedInPage++
                    }
                }
                if (addedInPage == 0) break
                page++
            }
            collectedBySlug.values.sortedBy { it.episodeNumber }
        }.getOrDefault(emptyList())
    }.orEmpty()

    private fun parseSiblingEpisodesFromHtml(
        html: String,
        doramaSlug: String,
        doramaTitle: String,
        fallbackStill: String
    ): List<EpisodeItem> {
        val cleanTitle = doramaTitle.ifBlank {
            doramaSlug.split("-").joinToString(" ") { p -> p.replaceFirstChar { it.uppercase() } }
        }

        return EPISODE_REGEX.findAll(html).mapNotNull { match ->
            val href = match.groupValues[1]
            val slug = match.groupValues[2].trim()
            if (doramaSlug.isNotBlank() && !slug.startsWith("$doramaSlug-")) return@mapNotNull null
            val body = match.groupValues[3]
            val rawImg = IMG_REGEX.find(body)?.groupValues?.get(1).orEmpty()
            val stillUrl = unwrapNextImageUrl(rawImg).ifBlank { fallbackStill }
            val parsedNums = SEASON_EP_SUFFIX_REGEX.find(slug) ?: return@mapNotNull null
            val seasonNum = parsedNums.groupValues[1].toIntOrNull() ?: 1
            val epNum = parsedNums.groupValues[2].toIntOrNull() ?: 1

            EpisodeItem(
                id = slug,
                slug = slug,
                title = "$cleanTitle ${seasonNum}x$epNum",
                seasonNumber = seasonNum,
                episodeNumber = epNum,
                stillUrl = stillUrl,
                href = href
            )
        }.toList()
    }

    private fun extractRscPayload(html: String): String {
        if (html.isBlank()) return ""
        val out = StringBuilder(minOf(html.length / 2, 65_536))
        for (match in RSC_PUSH_REGEX.findAll(html)) {
            appendUnescapedRscChunk(match.groupValues[1], out)
            out.append('\n')
        }
        return out.toString()
    }

    private fun appendUnescapedRscChunk(chunk: String, out: StringBuilder) {
        var i = 0
        val len = chunk.length
        while (i < len) {
            val c = chunk[i]
            if (c == '\\' && i + 1 < len) {
                when (val next = chunk[i + 1]) {
                    '"' -> {
                        out.append('"')
                        i += 2
                        continue
                    }
                    '\\' -> {
                        out.append('\\')
                        i += 2
                        continue
                    }
                    'n' -> {
                        out.append('\n')
                        i += 2
                        continue
                    }
                    'u' -> {
                        if (i + 5 < len) {
                            when {
                                chunk.regionMatches(i + 2, "003c", 0, 4, ignoreCase = true) -> {
                                    out.append('<')
                                    i += 6
                                    continue
                                }
                                chunk.regionMatches(i + 2, "003e", 0, 4, ignoreCase = true) -> {
                                    out.append('>')
                                    i += 6
                                    continue
                                }
                                chunk.regionMatches(i + 2, "0026", 0, 4, ignoreCase = true) -> {
                                    out.append('&')
                                    i += 6
                                    continue
                                }
                            }
                        }
                    }
                }
            }
            out.append(c)
            i++
        }
    }

    private fun parseHeroSlides(rsc: String): List<DoramaSummary> {
        val marker = "\"slides\":["
        val start = rsc.indexOf(marker)
        if (start == -1) return emptyList()
        val arrayStart = start + marker.length - 1
        val jsonArrayText = extractBalancedJson(rsc, arrayStart, '[', ']') ?: return emptyList()
        return runCatching {
            val arr = JSONArray(jsonArrayText)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val href = obj.optString("href")
                    val title = obj.optString("title")
                    val rawImage = obj.optString("imageUrl")
                    val rawType = obj.optString("type")
                    if (href.isBlank() || title.isBlank()) continue
                    val isMovie = href.startsWith("/peliculas/") || rawType.contains("Pel", ignoreCase = true)
                    val slug = href.substringAfterLast("/").trim()
                    val backdrop = toTmdbUrl(rawImage, "w1280")
                    val poster = toTmdbUrl(rawImage, "w342")
                    add(
                        DoramaSummary(
                            slug = slug,
                            title = decodeHtmlEntities(title),
                            posterUrl = poster,
                            backdropUrl = backdrop,
                            contentType = if (isMovie) "pelicula" else "dorama",
                            badge = if (isMovie) "Película" else "Sub Español",
                            href = href
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseAnchorCards(html: String): List<DoramaSummary> {
        val results = mutableListOf<DoramaSummary>()
        for (match in CARD_REGEX.findAll(html)) {
            val attrs = match.groupValues[1]
            val href = match.groupValues[2]
            val section = match.groupValues[3]
            val slug = match.groupValues[4].trim()
            val body = match.groupValues[5]

            if (slug.isBlank() || slug.contains("/")) continue

            val rawImg = IMG_REGEX.find(body)?.groupValues?.get(1).orEmpty()
            val posterUrl = unwrapNextImageUrl(rawImg)
            val ariaLabel = ARIA_REGEX.find(attrs)?.groupValues?.get(1).orEmpty()
                .removePrefix("Ver ")
                .trim()

            val texts = TEXT_TAG_REGEX.findAll(body)
                .map { decodeHtmlEntities(it.groupValues[1].trim()) }
                .filter { it.isNotBlank() }
                .toList()

            val year = texts.firstOrNull { it.matches(YEAR_REGEX) }.orEmpty()
            val badge = texts.firstOrNull {
                it.equals("En emisión", true) ||
                    it.equals("Finalizado", true) ||
                    it.equals("Sub Español", true)
            } ?: "Sub Español"

            val titleFromTexts = texts.firstOrNull { text ->
                !text.equals("Dorama", true) &&
                    !text.equals("Película", true) &&
                    !text.equals("En emisión", true) &&
                    !text.equals("Finalizado", true) &&
                    !text.matches(YEAR_REGEX)
            }

            val title = decodeHtmlEntities(
                when {
                    !titleFromTexts.isNullOrBlank() -> titleFromTexts
                    ariaLabel.isNotBlank() -> ariaLabel
                    else -> slug.replace("-", " ").replaceFirstChar { it.uppercase() }
                }
            )

            val contentType = if (section == "peliculas") "pelicula" else "dorama"
            val backdrop = if (posterUrl.contains("/w342/")) {
                posterUrl.replace("/w342/", "/w780/")
            } else {
                posterUrl
            }

            results.add(
                DoramaSummary(
                    slug = slug,
                    title = title,
                    posterUrl = posterUrl,
                    backdropUrl = backdrop,
                    contentType = contentType,
                    year = year,
                    badge = badge,
                    href = href
                )
            )
        }
        return results
    }

    private fun parseRecentEpisodes(html: String): List<EpisodeItem> {
        return EPISODE_REGEX.findAll(html).mapNotNull { match ->
            val href = match.groupValues[1]
            val slug = match.groupValues[2].trim()
            val body = match.groupValues[3]
            val rawImg = IMG_REGEX.find(body)?.groupValues?.get(1).orEmpty()
            val stillUrl = unwrapNextImageUrl(rawImg)
            val parsedNums = SEASON_EP_SUFFIX_REGEX.find(slug)
            val seasonNum = parsedNums?.groupValues?.get(1)?.toIntOrNull() ?: 1
            val epNum = parsedNums?.groupValues?.get(2)?.toIntOrNull() ?: 1
            val baseName = slug
                .replace(STRIP_EP_SUFFIX_REGEX, "")
                .split("-")
                .joinToString(" ") { part ->
                    part.replaceFirstChar { ch -> ch.uppercase() }
                }
            EpisodeItem(
                id = slug,
                slug = slug,
                title = "$baseName ${seasonNum}x$epNum",
                seasonNumber = seasonNum,
                episodeNumber = epNum,
                stillUrl = stillUrl,
                href = href
            )
        }.toList()
    }

    private fun extractDetailTitle(html: String, rsc: String, slug: String): String {
        val nameEsMatch = NAME_ES_REGEX.find(rsc)?.groupValues?.get(1)
        if (!nameEsMatch.isNullOrBlank()) return decodeHtmlEntities(nameEsMatch)
        val h1Match = H1_REGEX
            .find(html)?.groupValues?.get(1)
            ?.replace(HTML_TAG_REGEX, "")
            ?.trim()
        if (!h1Match.isNullOrBlank()) return decodeHtmlEntities(h1Match)
        return slug.replace("-", " ").replaceFirstChar { it.uppercase() }
    }

    private fun extractOriginalTitle(rsc: String, fallback: String): String {
        val nameMatch = ORIGINAL_NAME_REGEX.find(rsc)?.groupValues?.get(1)
        return decodeHtmlEntities(nameMatch ?: fallback)
    }

    private fun extractSynopsis(rsc: String, html: String): String {
        val overviewMatch = OVERVIEW_REGEX.find(rsc)?.groupValues?.get(1)
        if (!overviewMatch.isNullOrBlank()) {
            return decodeHtmlEntities(overviewMatch).replace(HTML_TAG_REGEX, "").trim()
        }
        val descMatches = DESC_REGEX.findAll(rsc)
        for (m in descMatches) {
            val candidate = m.groupValues[1]
            if (!candidate.contains("{brand}") && !candidate.contains("Doramasflix")) {
                return decodeHtmlEntities(candidate).replace(HTML_TAG_REGEX, "").trim()
            }
        }
        val metaDesc = META_DESC_REGEX.find(html)?.groupValues?.get(1)
        return decodeHtmlEntities(metaDesc ?: "Dorama disponible en Sub Español en Lixdora.")
    }

    private fun extractPosterFromHtml(html: String, rsc: String): String {
        val posterPath = POSTER_PATH_REGEX.find(rsc)?.groupValues?.get(1)
        if (!posterPath.isNullOrBlank()) return toTmdbUrl(posterPath, "w342")
        val tmdbImg = TMDB_IMG_REGEX.find(html)?.value
        return tmdbImg.orEmpty()
    }

    private fun extractBackdropFromRsc(rsc: String): String {
        val backdropPath = BACKDROP_PATH_REGEX.find(rsc)?.groupValues?.get(1)
        return if (!backdropPath.isNullOrBlank()) toTmdbUrl(backdropPath, "w1280") else ""
    }

    private fun extractGenres(html: String): List<String> {
        return DETAIL_GENRE_REGEX.findAll(html)
            .map { decodeHtmlEntities(it.groupValues[1].trim()) }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }

    private fun extractRating(html: String): String {
        val ratingMatch = RATING_REGEX.find(html)?.groupValues?.get(1)
        return ratingMatch ?: "4.8"
    }

    private fun extractStatus(html: String): String {
        return STATUS_REGEX.find(html)?.groupValues?.get(1)?.trim() ?: "Disponible"
    }

    private fun extractYear(html: String, rsc: String): String {
        val releaseDate = RELEASE_DATE_YEAR_REGEX.find(rsc)?.groupValues?.get(1)
        if (!releaseDate.isNullOrBlank()) return releaseDate
        return BODY_YEAR_REGEX.find(html)?.groupValues?.get(1).orEmpty()
    }

    private fun extractSeasons(rsc: String): List<SeasonInfo> {
        val marker = "\"seasons\":["
        val idx = rsc.indexOf(marker)
        if (idx == -1) return emptyList()
        val arrayText = extractBalancedJson(rsc, idx + marker.length - 1, '[', ']') ?: return emptyList()
        return runCatching {
            val arr = JSONArray(arrayText)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        SeasonInfo(
                            seasonNumber = obj.optInt("season_number", i + 1),
                            numberOfEpisodes = obj.optInt("number_of_episodes", 0)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun extractEpisodesFromDetail(
        rsc: String,
        html: String,
        fallbackStill: String,
        slug: String,
        title: String,
        contentType: String
    ): List<EpisodeItem> {
        val marker = "\"initialEpisodes\":["
        val idx = rsc.indexOf(marker)
        if (idx != -1) {
            val arrayText = extractBalancedJson(rsc, idx + marker.length - 1, '[', ']')
            if (arrayText != null) {
                val parsed = runCatching {
                    val arr = JSONArray(arrayText)
                    buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val epSlug = obj.optString("slug")
                            if (epSlug.isBlank()) continue
                            add(
                                EpisodeItem(
                                    id = obj.optString("id", epSlug),
                                    slug = epSlug,
                                    title = decodeHtmlEntities(obj.optString("title", epSlug)),
                                    seasonNumber = obj.optInt("season_number", 1),
                                    episodeNumber = obj.optInt("episode_number", i + 1),
                                    stillUrl = obj.optString("stillUrl").ifBlank { fallbackStill },
                                    dateString = obj.optString("dateString"),
                                    href = obj.optString("href", "/capitulos/$epSlug")
                                )
                            )
                        }
                    }
                }.getOrDefault(emptyList())
                if (parsed.isNotEmpty()) return parsed.sortedBy { it.episodeNumber }
            }
        }

        val fromHtml = parseRecentEpisodes(html).distinctBy { it.slug }.sortedBy { it.episodeNumber }
        if (fromHtml.isNotEmpty()) return fromHtml

        return if (contentType == "pelicula") {
            listOf(
                EpisodeItem(
                    id = "${slug}-1x1",
                    slug = "${slug}-1x1",
                    title = "$title (Película)",
                    seasonNumber = 1,
                    episodeNumber = 1,
                    stillUrl = fallbackStill,
                    href = "/capitulos/${slug}-1x1"
                )
            )
        } else {
            emptyList()
        }
    }

    private fun parseServersFromPayload(rsc: String, html: String): List<VideoServer> =
        Companion.parseServersFromPayload(rsc, html)

    private fun unwrapNextImageUrl(raw: String): String {
        if (raw.isBlank()) return ""
        if (raw.startsWith("http")) return decodeHtmlEntities(raw)
        if (raw.contains("/_next/image")) {
            val urlParam = NEXT_IMAGE_URL_REGEX.find(raw)?.groupValues?.get(1)
            if (!urlParam.isNullOrBlank()) {
                return runCatching { URLDecoder.decode(urlParam, "UTF-8") }.getOrDefault("")
            }
        }
        return if (raw.startsWith("/")) "$BASE_URL$raw" else raw
    }

    private fun toTmdbUrl(pathOrUrl: String, width: String): String {
        if (pathOrUrl.isBlank()) return ""
        if (pathOrUrl.startsWith("http")) return pathOrUrl
        val clean = if (pathOrUrl.startsWith("/")) pathOrUrl else "/$pathOrUrl"
        return "https://image.tmdb.org/t/p/$width$clean"
    }

    private fun extractBalancedJson(source: String, startIndex: Int, open: Char, close: Char): String? =
        extractBalancedJsonStatic(source, startIndex, open, close)

    private fun decodeHtmlEntities(text: String): String {
        return text
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
    }
}
