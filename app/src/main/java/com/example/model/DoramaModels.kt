package com.example.model

data class DoramaSummary(
    val slug: String,
    val title: String,
    val posterUrl: String,
    val backdropUrl: String = posterUrl,
    val contentType: String = "dorama", // "dorama" or "pelicula"
    val year: String = "",
    val badge: String = "Sub Español",
    val href: String = "/doramas/$slug"
)

data class SeasonInfo(
    val seasonNumber: Int,
    val numberOfEpisodes: Int
)

data class EpisodeItem(
    val id: String,
    val slug: String,
    val title: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val stillUrl: String,
    val dateString: String = "",
    val href: String = "/capitulos/$slug"
)

data class DoramaDetail(
    val slug: String,
    val title: String,
    val originalTitle: String,
    val synopsis: String,
    val posterUrl: String,
    val backdropUrl: String,
    val contentType: String,
    val year: String,
    val status: String,
    val rating: String,
    val genres: List<String>,
    val seasons: List<SeasonInfo>,
    val episodes: List<EpisodeItem>
)

data class VideoServer(
    val serverId: String,
    val serverName: String,
    val languageLabel: String,
    val isSpanish: Boolean,
    val embedUrl: String,
    val directPlayerUrl: String,
    val isPrimeload: Boolean,
    val priority: Int
)

data class EpisodePlaybackData(
    val episodeSlug: String,
    val servers: List<VideoServer>,
    val siblingEpisodes: List<EpisodeItem>,
    val prevEpisode: EpisodeItem?,
    val nextEpisode: EpisodeItem?
)

data class HomeFeed(
    val featured: List<DoramaSummary>,
    val topTenDoramas: List<DoramaSummary> = emptyList(),
    val recentEpisodes: List<EpisodeItem>,
    val medicalDoramas: List<DoramaSummary> = emptyList(),
    val mafiaCrimeDoramas: List<DoramaSummary> = emptyList(),
    val popularDoramas: List<DoramaSummary>,
    val movies: List<DoramaSummary>
)

data class CatalogPage(
    val items: List<DoramaSummary>,
    val page: Int,
    val hasNextPage: Boolean
)

data class LocalWatchlistEntry(
    val slug: String,
    val title: String,
    val posterUrl: String,
    val contentType: String,
    val year: String,
    val savedAtEpochMs: Long
)

data class LocalProgressEntry(
    val doramaSlug: String,
    val doramaTitle: String,
    val posterUrl: String,
    val episodeSlug: String,
    val episodeTitle: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtEpochMs: Long
)
