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
import okhttp3.CacheControl
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class DoramasflixClient {

    private data class CachedHtml(val body: String, val timestampMs: Long)

    private val client = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 16
                maxRequestsPerHost = 6
            }
        )
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .build()

    private val htmlCache = ConcurrentHashMap<String, CachedHtml>()
    @Volatile
    private var discoveredGenreSlugs: Map<String, String> = emptyMap()

    companion object {
        private const val BASE_URL = "https://doramasflix.io"
        private const val HOME_SUB_ES_URL = "https://doramasflix.io/?search=sub-espa%C3%B1ol"
        private const val CACHE_TTL_MS = 180_000L
        private const val SECONDARY_PAGE_TIMEOUT_MS = 9_000L
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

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
        private val SERVER_TOKEN_REGEX = Regex(
            """"server":"([^"]+)","lang":"([^"]+)"[^\}]*?"link":"(https://embedshortener\.co/e/([^"]+))""""
        )
        private val SERVER_ALT_REGEX = Regex(
            """"link":"(https://embedshortener\.co/e/([^"]+))""""
        )
        private val URL_HOST_REGEX = Regex("""https?://(?:www\.)?([^/]+)""")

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
                throw IllegalStateException("HTTP ${response.code} al conectar con Doramasflix")
            }
            response.body?.string().orEmpty()
        }
        if (useCache && body.isNotBlank()) {
            if (htmlCache.size > 40) htmlCache.clear()
            htmlCache[url] = CachedHtml(body, System.currentTimeMillis())
        }
        body
    }

    private suspend fun fetchOptionalHtml(url: String, useCache: Boolean = true): String {
        return withTimeoutOrNull(SECONDARY_PAGE_TIMEOUT_MS) {
            runCatching { fetchHtml(url, useCache = useCache) }.getOrNull()
        }.orEmpty()
    }

    suspend fun fetchHomeFeed(): HomeFeed = withContext(Dispatchers.Default) {
        coroutineScope {
            val homeHtmlDef = async { fetchHtml(HOME_SUB_ES_URL, useCache = false) }
            val mainRootDef = async { fetchOptionalHtml(BASE_URL, useCache = true) }
            val topViewsDef = async { fetchOptionalHtml("$BASE_URL/doramas?sort=views", useCache = true) }
            val doramasP1Def = async { fetchOptionalHtml("$BASE_URL/doramas", useCache = true) }
            val doramasP2Def = async { fetchOptionalHtml("$BASE_URL/doramas?page=2", useCache = true) }
            val doramasP3Def = async { fetchOptionalHtml("$BASE_URL/doramas?page=3", useCache = true) }
            val doramasP4Def = async { fetchOptionalHtml("$BASE_URL/doramas?page=4", useCache = true) }
            val doramasP5Def = async { fetchOptionalHtml("$BASE_URL/doramas?page=5", useCache = true) }
            val moviesP1Def = async { fetchOptionalHtml("$BASE_URL/peliculas", useCache = true) }
            val moviesP2Def = async { fetchOptionalHtml("$BASE_URL/peliculas?page=2", useCache = true) }

            val html = homeHtmlDef.await()
            val rootHtml = mainRootDef.await()
            val topViewsHtml = topViewsDef.await()
            val doramasP1Html = doramasP1Def.await()
            val doramasP2Html = doramasP2Def.await()
            val doramasP3Html = doramasP3Def.await()
            val doramasP4Html = doramasP4Def.await()
            val doramasP5Html = doramasP5Def.await()
            val moviesP1Html = moviesP1Def.await()
            val moviesP2Html = moviesP2Def.await()

            discoverGenresFromHtml(html)
            discoverGenresFromHtml(doramasP1Html)

            val rscText = extractRscPayload(html.ifBlank { rootHtml })
            val featuredFromSlides = parseHeroSlides(rscText).ifEmpty {
                parseHeroSlides(extractRscPayload(rootHtml))
            }
            val homeCards = parseAnchorCards(html)
            val rootCards = parseAnchorCards(rootHtml)
            val topViewCards = parseAnchorCards(topViewsHtml)
            val p1Cards = parseAnchorCards(doramasP1Html)
            val p2Cards = parseAnchorCards(doramasP2Html)
            val p3Cards = parseAnchorCards(doramasP3Html)
            val p4Cards = parseAnchorCards(doramasP4Html)
            val p5Cards = parseAnchorCards(doramasP5Html)
            val movieCards = parseAnchorCards(moviesP1Html) + parseAnchorCards(moviesP2Html)

            val recentEpisodes = parseRecentEpisodes(html)
                .ifEmpty { parseRecentEpisodes(rootHtml) }

            val doramas = (homeCards + rootCards + p1Cards + p2Cards + p3Cards + p4Cards + p5Cards)
                .filter { it.contentType == "dorama" }
                .distinctBy { it.slug }

            val topTen = buildRankedTopTen(
                mostViewedDoramas = topViewCards.filter { it.contentType == "dorama" },
                featuredSlides = featuredFromSlides,
                fallbackDoramas = (rootCards + homeCards + p1Cards).filter { it.contentType == "dorama" }
            )

            val movies = (homeCards + rootCards + movieCards)
                .filter { it.contentType == "pelicula" }
                .distinctBy { it.slug }

            val featured = if (featuredFromSlides.isNotEmpty()) {
                featuredFromSlides
            } else {
                doramas.take(8)
            }

            HomeFeed(
                featured = featured.distinctBy { it.slug },
                topTenDoramas = topTen,
                recentEpisodes = recentEpisodes.distinctBy { it.slug },
                popularDoramas = doramas,
                movies = movies
            )
        }
    }

    suspend fun fetchCatalogPage(
        filterKey: String = "all",
        page: Int = 1,
        forceRefresh: Boolean = false
    ): CatalogPage = withContext(Dispatchers.Default) {
        val useCache = !forceRefresh
        when {
            filterKey == "peliculas" -> {
                if (page <= 1) {
                    coroutineScope {
                        val p1Def = async { runCatching { fetchHtml("$BASE_URL/peliculas", useCache = useCache) }.getOrNull().orEmpty() }
                        val p2Def = async { runCatching { fetchHtml("$BASE_URL/peliculas?page=2", useCache = useCache) }.getOrNull().orEmpty() }
                        val p1Html = p1Def.await()
                        val p2Html = p2Def.await()
                        if (p1Html.isBlank() && p2Html.isBlank()) {
                            throw IllegalStateException("No se pudieron cargar las películas de Doramasflix")
                        }
                        val items = (parseAnchorCards(p1Html) + parseAnchorCards(p2Html))
                            .filter { it.contentType == "pelicula" }
                            .distinctBy { it.slug }
                        val lastNonBlank = p2Html.ifBlank { p1Html }
                        val lastPage = if (p2Html.isNotBlank()) 2 else 1
                        CatalogPage(
                            items = items,
                            page = lastPage,
                            hasNextPage = hasMorePages(lastNonBlank, lastPage, items.size / lastPage)
                        )
                    }
                } else {
                    val url = "$BASE_URL/peliculas?page=$page"
                    val html = fetchHtml(url, useCache = useCache)
                    val items = parseAnchorCards(html)
                        .filter { it.contentType == "pelicula" }
                        .distinctBy { it.slug }
                    CatalogPage(
                        items = items,
                        page = page,
                        hasNextPage = hasMorePages(html, page, items.size)
                    )
                }
            }

            filterKey == "doramas" -> {
                if (page <= 1) {
                    coroutineScope {
                        val p1Def = async { runCatching { fetchHtml("$BASE_URL/doramas", useCache = useCache) }.getOrNull().orEmpty() }
                        val p2Def = async { fetchOptionalHtml("$BASE_URL/doramas?page=2", useCache = useCache) }
                        val p3Def = async { fetchOptionalHtml("$BASE_URL/doramas?page=3", useCache = useCache) }
                        val p4Def = async { fetchOptionalHtml("$BASE_URL/doramas?page=4", useCache = useCache) }
                        val p5Def = async { fetchOptionalHtml("$BASE_URL/doramas?page=5", useCache = useCache) }
                        val p1Html = p1Def.await()
                        val p2Html = p2Def.await()
                        val p3Html = p3Def.await()
                        val p4Html = p4Def.await()
                        val p5Html = p5Def.await()
                        if (p1Html.isBlank() && p2Html.isBlank() && p3Html.isBlank()) {
                            throw IllegalStateException("No se pudieron cargar los doramas de Doramasflix")
                        }
                        discoverGenresFromHtml(p1Html)
                        val pagesHtml = listOf(p1Html, p2Html, p3Html, p4Html, p5Html)
                        val parsedPerPage = pagesHtml.map { h ->
                            parseAnchorCards(h).filter { it.contentType == "dorama" }
                        }
                        val items = parsedPerPage.flatten().distinctBy { it.slug }
                        val lastNonEmptyIdx = parsedPerPage.indexOfLast { it.isNotEmpty() }.coerceAtLeast(0)
                        val lastPage = lastNonEmptyIdx + 1
                        CatalogPage(
                            items = items,
                            page = lastPage,
                            hasNextPage = hasMorePages(pagesHtml[lastNonEmptyIdx], lastPage, parsedPerPage[lastNonEmptyIdx].size)
                        )
                    }
                } else {
                    val url = "$BASE_URL/doramas?page=$page"
                    val html = fetchHtml(url, useCache = useCache)
                    discoverGenresFromHtml(html)
                    val items = parseAnchorCards(html)
                        .filter { it.contentType == "dorama" }
                        .distinctBy { it.slug }
                    CatalogPage(
                        items = items,
                        page = page,
                        hasNextPage = hasMorePages(html, page, items.size)
                    )
                }
            }

            filterKey.startsWith("genre:") -> {
                val requestedSlug = filterKey.removePrefix("genre:").trim()
                fetchGenreCatalogPage(requestedSlug, page, useCache)
            }

            else -> coroutineScope {
                if (page <= 1) {
                    val d1Def = async { runCatching { fetchHtml("$BASE_URL/doramas", useCache = useCache) }.getOrNull().orEmpty() }
                    val d2Def = async { fetchOptionalHtml("$BASE_URL/doramas?page=2", useCache = useCache) }
                    val d3Def = async { fetchOptionalHtml("$BASE_URL/doramas?page=3", useCache = useCache) }
                    val d4Def = async { fetchOptionalHtml("$BASE_URL/doramas?page=4", useCache = useCache) }
                    val d5Def = async { fetchOptionalHtml("$BASE_URL/doramas?page=5", useCache = useCache) }
                    val m1Def = async { fetchOptionalHtml("$BASE_URL/peliculas", useCache = useCache) }
                    val m2Def = async { fetchOptionalHtml("$BASE_URL/peliculas?page=2", useCache = useCache) }

                    val dPages = listOf(d1Def.await(), d2Def.await(), d3Def.await(), d4Def.await(), d5Def.await())
                    val m1 = m1Def.await()
                    val m2 = m2Def.await()

                    if (dPages[0].isBlank() && m1.isBlank()) {
                        throw IllegalStateException("No se pudo cargar el catálogo de Doramasflix")
                    }
                    discoverGenresFromHtml(dPages[0])

                    val dParsedPerPage = dPages.map { h ->
                        parseAnchorCards(h).filter { it.contentType == "dorama" }
                    }
                    val doramaItems = dParsedPerPage.flatten().distinctBy { it.slug }
                    val movieItems = (parseAnchorCards(m1) + parseAnchorCards(m2))
                        .filter { it.contentType == "pelicula" }
                        .distinctBy { it.slug }

                    val combined = interleaveLists(doramaItems, movieItems)
                        .distinctBy { "${it.contentType}_${it.slug}" }
                    val lastNonEmptyIdx = dParsedPerPage.indexOfLast { it.isNotEmpty() }.coerceAtLeast(0)
                    val lastDoramaPage = lastNonEmptyIdx + 1
                    val hasNext = hasMorePages(
                        dPages[lastNonEmptyIdx],
                        lastDoramaPage,
                        dParsedPerPage[lastNonEmptyIdx].size
                    )

                    CatalogPage(
                        items = combined,
                        page = lastDoramaPage,
                        hasNextPage = hasNext
                    )
                } else {
                    val doramasDef = async {
                        runCatching { fetchHtml("$BASE_URL/doramas?page=$page", useCache = useCache) }.getOrNull().orEmpty()
                    }
                    val moviesDef = async {
                        runCatching { fetchHtml("$BASE_URL/peliculas?page=$page", useCache = useCache) }.getOrNull().orEmpty()
                    }
                    val doramasHtml = doramasDef.await()
                    val moviesHtml = moviesDef.await()
                    if (doramasHtml.isBlank() && moviesHtml.isBlank()) {
                        return@coroutineScope CatalogPage(emptyList(), page, false)
                    }
                    discoverGenresFromHtml(doramasHtml)
                    val doramaItems = parseAnchorCards(doramasHtml).filter { it.contentType == "dorama" }
                    val movieItems = parseAnchorCards(moviesHtml).filter { it.contentType == "pelicula" }
                    val combined = interleaveLists(doramaItems, movieItems)
                        .distinctBy { "${it.contentType}_${it.slug}" }
                    val hasNext = hasMorePages(doramasHtml, page, doramaItems.size) ||
                        hasMorePages(moviesHtml, page, movieItems.size)
                    CatalogPage(
                        items = combined,
                        page = page,
                        hasNextPage = hasNext
                    )
                }
            }
        }
    }

    private suspend fun fetchGenreCatalogPage(
        requestedSlug: String,
        page: Int,
        useCache: Boolean
    ): CatalogPage {
        val candidateSlugs = resolveGenreCandidateSlugs(requestedSlug)
        for (slug in candidateSlugs) {
            if (page <= 1) {
                val pair = coroutineScope {
                    val p1Def = async { runCatching { fetchHtml("$BASE_URL/generos/$slug", useCache = useCache) }.getOrNull().orEmpty() }
                    val p2Def = async { runCatching { fetchHtml("$BASE_URL/generos/$slug?page=2", useCache = useCache) }.getOrNull().orEmpty() }
                    p1Def.await() to p2Def.await()
                }
                val p1Html = pair.first
                val p2Html = pair.second
                if (p1Html.isNotBlank()) {
                    val p1Cards = parseAnchorCards(p1Html)
                    val p2Cards = parseAnchorCards(p2Html)
                    val cards = (p1Cards + p2Cards).distinctBy { "${it.contentType}_${it.slug}" }
                    if (cards.isNotEmpty()) {
                        val lastPage = if (p2Cards.isNotEmpty()) 2 else 1
                        val checkHtml = if (lastPage == 2) p2Html else p1Html
                        val checkCount = if (lastPage == 2) p2Cards.size else p1Cards.size
                        return CatalogPage(
                            items = cards,
                            page = lastPage,
                            hasNextPage = hasMorePages(checkHtml, lastPage, checkCount)
                        )
                    }
                }
            } else {
                val url = "$BASE_URL/generos/$slug?page=$page"
                val html = runCatching { fetchHtml(url, useCache = useCache) }.getOrNull().orEmpty()
                if (html.isNotBlank()) {
                    val cards = parseAnchorCards(html).distinctBy { "${it.contentType}_${it.slug}" }
                    return CatalogPage(
                        items = cards,
                        page = page,
                        hasNextPage = hasMorePages(html, page, cards.size)
                    )
                }
            }
        }
        val fallbackTerm = requestedSlug.replace("-", " ")
        return searchCatalogPage(fallbackTerm, page)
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
            val section = if (contentType == "pelicula") "peliculas" else "doramas"
            val html = fetchHtml("$BASE_URL/$section/$slug", useCache = true)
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
            val episodes = extractEpisodesFromDetail(rsc, html, posterUrl, slug, title, contentType)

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
                seasons = seasons.ifEmpty { listOf(SeasonInfo(1, episodes.size.coerceAtLeast(1))) },
                episodes = episodes
            )
        }

    suspend fun fetchSeasonEpisodes(
        doramaSlug: String,
        doramaTitle: String,
        fallbackStill: String,
        seasonNumber: Int
    ): List<EpisodeItem> = withContext(Dispatchers.Default) {
        val probeSlug = "$doramaSlug-${seasonNumber}x1"
        val html = runCatching { fetchHtml("$BASE_URL/capitulos/$probeSlug") }.getOrNull().orEmpty()
        if (html.isBlank()) return@withContext emptyList()
        val parsed = parseSiblingEpisodesFromHtml(html, doramaSlug, doramaTitle, fallbackStill)
            .filter { it.seasonNumber == seasonNumber }
        parsed.sortedBy { it.episodeNumber }
    }

    suspend fun fetchEpisodePlayback(
        episodeSlug: String,
        doramaSlug: String,
        doramaTitle: String,
        fallbackStill: String
    ): EpisodePlaybackData = withContext(Dispatchers.Default) {
        val normalizedPath = if (episodeSlug.startsWith("/")) episodeSlug else "/capitulos/$episodeSlug"
        val html = fetchHtml("$BASE_URL$normalizedPath")
        val rsc = extractRscPayload(html)

        val servers = parseServersFromPayload(rsc)
        val cleanDoramaSlug = doramaSlug.ifBlank {
            episodeSlug.replace(Regex("""-\d+x\d+$"""), "")
        }

        val siblingsFromHtml = parseSiblingEpisodesFromHtml(
            html = html,
            doramaSlug = cleanDoramaSlug,
            doramaTitle = doramaTitle,
            fallbackStill = fallbackStill
        )

        val currentParsed = Regex("""-(\d+)x(\d+)$""").find(episodeSlug)
        val curSeason = currentParsed?.groupValues?.get(1)?.toIntOrNull() ?: 1
        val curEp = currentParsed?.groupValues?.get(2)?.toIntOrNull() ?: 1

        val sortedSiblings = siblingsFromHtml
            .distinctBy { it.slug }
            .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))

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
        val raw = buildString {
            RSC_PUSH_REGEX.findAll(html).forEach { match ->
                append(match.groupValues[1])
                append('\n')
            }
        }
        return raw
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\n", "\n")
            .replace("\\u003c", "<")
            .replace("\\u003e", ">")
            .replace("\\u0026", "&")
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

    private fun parseServersFromPayload(rsc: String): List<VideoServer> {
        val servers = mutableListOf<VideoServer>()
        val seenKeys = mutableSetOf<String>()

        fun addFromJwt(serverIdHint: String, langCodeHint: String, fullEmbedShortener: String, jwt: String) {
            val decoded = decodeEmbedShortenerJwt(jwt) ?: return
            val actualUrl = decoded.first
            val serverId = decoded.second.ifBlank { serverIdHint }
            val langNormalized = langCodeHint.trim().lowercase()
            if (!seenKeys.add("${langNormalized}_$actualUrl")) return

            val (isSpanish, langLabel) = when (langNormalized) {
                "38", "lat", "latino" -> true to "Latino"
                "37", "castellano" -> true to "Castellano"
                "es", "espanol", "español" -> true to "Español"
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
                    embedUrl = actualUrl.ifBlank { fullEmbedShortener },
                    directPlayerUrl = playerUrl,
                    isPrimeload = isPrimeload,
                    priority = priority
                )
            )
        }

        for (m in SERVER_TOKEN_REGEX.findAll(rsc)) {
            addFromJwt(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
        }
        if (servers.isEmpty()) {
            for (m in SERVER_ALT_REGEX.findAll(rsc)) {
                addFromJwt("srv", "192", m.groupValues[1], m.groupValues[2])
            }
        }
        return servers.sortedBy { it.priority }
    }

    private fun decodeEmbedShortenerJwt(jwt: String): Pair<String, String>? {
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

    private fun extractBalancedJson(source: String, startIndex: Int, open: Char, close: Char): String? {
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
