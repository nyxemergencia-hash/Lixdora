package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.model.DoramaSummary
import com.example.model.EpisodeItem
import com.example.model.HomeFeed
import com.example.model.LocalProgressEntry
import com.example.model.UiState
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonVioletGlow
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OrchidPink
import com.example.ui.theme.PlumBorder
import com.example.ui.theme.PlumSurface
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.TextSecondary

private val STRIP_EP_SUFFIX_REGEX = Regex("""-\d+x\d+$""")

private val CARD_SHAPE_14 = RoundedCornerShape(14.dp)
private val CHIP_SHAPE_8 = RoundedCornerShape(8.dp)
private val BADGE_SHAPE_6 = RoundedCornerShape(6.dp)
private val BADGE_SHAPE_7 = RoundedCornerShape(7.dp)

private val PLUM_CARD_BORDER = BorderStroke(1.dp, PlumBorder)
private val POSTER_CARD_BORDER = BorderStroke(1.dp, PlumBorder.copy(alpha = 0.7f))
private val TOP3_RANK_BORDER = BorderStroke(1.5.dp, ElectricViolet)
private val TOP_RANK_BORDER = BorderStroke(1.dp, PlumBorder.copy(alpha = 0.75f))

private val TOP_BAR_SCRIM_BRUSH = Brush.verticalGradient(
    listOf(ObsidianBlack.copy(alpha = 0.86f), Color.Transparent)
)
private val HERO_SCRIM_BRUSH = Brush.verticalGradient(
    0.0f to ObsidianBlack.copy(alpha = 0.35f),
    0.45f to ObsidianBlack.copy(alpha = 0.25f),
    0.78f to ObsidianBlack.copy(alpha = 0.85f),
    1.0f to ObsidianBlack
)
private val ACCENT_BAR_BRUSH = Brush.verticalGradient(listOf(OrchidPink, ElectricViolet))
private val TOP_RANK_BRUSH = Brush.verticalGradient(
    listOf(OrchidPink, ElectricViolet, DeepVioletContainer)
)
private val EPISODE_SCRIM_BRUSH = Brush.verticalGradient(
    listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.7f))
)
private val PLAY_CIRCLE_BG = ObsidianBlack.copy(alpha = 0.72f)
private val YEAR_BADGE_BG = ObsidianBlack.copy(alpha = 0.78f)
private val EP_BADGE_BG = DeepVioletContainer.copy(alpha = 0.92f)

private val HOME_THEMES = listOf(
    "theme:medicos" to "Médicos",
    "theme:mafia" to "Mafia y Crimen",
    "theme:legal" to "Abogados",
    "label:venganza" to "Venganza",
    "label:policial" to "Policial",
    "genre:accion" to "Acción",
    "genre:romance" to "Romance",
    "genre:fantasia" to "Fantasía",
    "theme:historico" to "Histórico",
    "label:escolar" to "Escolar",
    "theme:suspenso" to "Suspenso",
    "all" to "Todos"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    homeState: UiState<HomeFeed>,
    isRefreshing: Boolean,
    isLoadingMoreDoramas: Boolean,
    hasMoreHomeDoramas: Boolean,
    historyState: UiState<List<LocalProgressEntry>>,
    savedSlugs: Set<String>,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMoreDoramas: () -> Unit,
    onResumeCheck: () -> Unit,
    onSearchClick: () -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenDetail: (slug: String, contentType: String) -> Unit,
    onPlayEpisode: (
        doramaSlug: String,
        doramaTitle: String,
        posterUrl: String,
        episodeSlug: String,
        episodeTitle: String,
        season: Int,
        episode: Int
    ) -> Unit,
    onToggleWatchlist: (DoramaSummary) -> Unit
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onResumeCheck()
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        when (homeState) {
            is UiState.Loading -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = ElectricViolet)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Cargando doramas Sub Español…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            is UiState.Error -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = homeState.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                        modifier = Modifier.testTag("home_retry_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.retry))
                    }
                }
            }

            is UiState.Success -> {
                val feed = homeState.data
                val rawHistory = (historyState as? UiState.Success)?.data.orEmpty()
                val history = remember(rawHistory) { rawHistory.distinctBy { it.doramaSlug } }
                val uniqueTopTen = remember(feed.topTenDoramas, feed.popularDoramas) {
                    (feed.topTenDoramas.ifEmpty { feed.popularDoramas })
                        .distinctBy { it.slug }
                        .take(10)
                }
                val uniqueRecentEpisodes = remember(feed.recentEpisodes) {
                    feed.recentEpisodes.distinctBy { it.slug }
                }
                val uniqueMedical = remember(feed.medicalDoramas) {
                    feed.medicalDoramas.distinctBy { it.slug }
                }
                val uniqueMafiaCrime = remember(feed.mafiaCrimeDoramas) {
                    feed.mafiaCrimeDoramas.distinctBy { it.slug }
                }
                val uniqueDoramas = remember(feed.popularDoramas) {
                    feed.popularDoramas.distinctBy { it.slug }
                }
                val uniqueMovies = remember(feed.movies) {
                    feed.movies.distinctBy { it.slug }
                }
                val doramaGridRows = remember(uniqueDoramas) {
                    uniqueDoramas.chunked(3)
                }

                val listState = rememberLazyListState()
                val shouldLoadMoreHome by remember(
                    doramaGridRows.size,
                    hasMoreHomeDoramas,
                    isLoadingMoreDoramas
                ) {
                    derivedStateOf {
                        if (!hasMoreHomeDoramas || isLoadingMoreDoramas || doramaGridRows.isEmpty()) {
                            false
                        } else {
                            val totalItems = listState.layoutInfo.totalItemsCount
                            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                            totalItems > 0 && lastVisible >= (totalItems - 4).coerceAtLeast(0)
                        }
                    }
                }

                LaunchedEffect(shouldLoadMoreHome) {
                    if (shouldLoadMoreHome) {
                        onLoadMoreDoramas()
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    if (feed.featured.isNotEmpty()) {
                        item(key = "hero_carousel", contentType = "hero") {
                            HeroCarousel(
                                items = feed.featured,
                                savedSlugs = savedSlugs,
                                onOpenDetail = onOpenDetail,
                                onToggleWatchlist = onToggleWatchlist
                            )
                        }
                    }

                    if (history.isNotEmpty()) {
                        item(key = "continue_watching", contentType = "continue_row") {
                            SectionTitle(text = stringResource(R.string.section_continue))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = history,
                                    key = { "hist_${it.doramaSlug}" },
                                    contentType = { "continue_card" }
                                ) { entry ->
                                    ContinueWatchingCard(
                                        entry = entry,
                                        onClick = {
                                            onPlayEpisode(
                                                entry.doramaSlug,
                                                entry.doramaTitle,
                                                entry.posterUrl,
                                                entry.episodeSlug,
                                                entry.episodeTitle,
                                                entry.seasonNumber,
                                                entry.episodeNumber
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (uniqueTopTen.isNotEmpty()) {
                        item(key = "top_ten_doramas", contentType = "top_ten_row") {
                            SectionTitle(
                                text = "Top 10 Doramas más vistos",
                                badgeText = "TOP 1-10",
                                showHotIcon = true
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                itemsIndexed(
                                    items = uniqueTopTen,
                                    key = { _, item -> "top10_${item.slug}" },
                                    contentType = { _, _ -> "top10_card" }
                                ) { index, item ->
                                    TopRankedPosterCard(
                                        rank = index + 1,
                                        item = item,
                                        onClick = { onOpenDetail(item.slug, item.contentType) }
                                    )
                                }
                            }
                        }
                    }

                    if (uniqueRecentEpisodes.isNotEmpty()) {
                        item(key = "recent_episodes", contentType = "episodes_row") {
                            SectionTitle(text = stringResource(R.string.section_recent_episodes))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = uniqueRecentEpisodes,
                                    key = { "ep_${it.slug}" },
                                    contentType = { "episode_card" }
                                ) { ep ->
                                    val doramaSlug = ep.slug.replace(STRIP_EP_SUFFIX_REGEX, "")
                                    EpisodeHighlightCard(
                                        episode = ep,
                                        onClick = {
                                            onPlayEpisode(
                                                doramaSlug,
                                                ep.title.substringBeforeLast(" "),
                                                ep.stillUrl,
                                                ep.slug,
                                                ep.title,
                                                ep.seasonNumber,
                                                ep.episodeNumber
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    item(key = "home_categories_bar", contentType = "categories_row") {
                        SectionTitle(
                            text = "Categorías del catálogo",
                            actionLabel = "Explorar",
                            onActionClick = onSearchClick
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(
                                items = HOME_THEMES,
                                key = { "home_cat_${it.first}" }
                            ) { (filterKey, label) ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onOpenCategory(filterKey) },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = PlumSurface,
                                        labelColor = SoftLavender
                                    ),
                                    border = BorderStroke(1.dp, PlumBorder),
                                    modifier = Modifier.testTag("home_category_$filterKey")
                                )
                            }
                        }
                    }

                    if (uniqueMedical.isNotEmpty()) {
                        item(key = "medical_doramas", contentType = "doramas_row") {
                            SectionTitle(
                                text = "Series de médicos",
                                actionLabel = "Ver más",
                                onActionClick = { onOpenCategory("theme:medicos") }
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = uniqueMedical,
                                    key = { "med_${it.slug}" },
                                    contentType = { "poster_card" }
                                ) { item ->
                                    PosterCard(
                                        item = item,
                                        onClick = { onOpenDetail(item.slug, item.contentType) }
                                    )
                                }
                            }
                        }
                    }

                    if (uniqueMafiaCrime.isNotEmpty()) {
                        item(key = "mafia_crime_doramas", contentType = "doramas_row") {
                            SectionTitle(
                                text = "Mafia y crimen",
                                actionLabel = "Ver más",
                                onActionClick = { onOpenCategory("theme:mafia") }
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = uniqueMafiaCrime,
                                    key = { "mafia_${it.slug}" },
                                    contentType = { "poster_card" }
                                ) { item ->
                                    PosterCard(
                                        item = item,
                                        onClick = { onOpenDetail(item.slug, item.contentType) }
                                    )
                                }
                            }
                        }
                    }

                    if (uniqueDoramas.isNotEmpty()) {
                        item(key = "popular_doramas", contentType = "doramas_row") {
                            SectionTitle(
                                text = stringResource(R.string.section_doramas),
                                actionLabel = "Explorar",
                                onActionClick = onSearchClick
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = uniqueDoramas.take(18),
                                    key = { "pop_${it.slug}" },
                                    contentType = { "poster_card" }
                                ) { item ->
                                    PosterCard(
                                        item = item,
                                        onClick = { onOpenDetail(item.slug, item.contentType) }
                                    )
                                }
                            }
                        }
                    }

                    if (uniqueMovies.isNotEmpty()) {
                        item(key = "movies_row", contentType = "movies_row") {
                            SectionTitle(text = stringResource(R.string.section_movies))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = uniqueMovies,
                                    key = { "mov_${it.slug}" },
                                    contentType = { "poster_card" }
                                ) { item ->
                                    PosterCard(
                                        item = item,
                                        onClick = { onOpenDetail(item.slug, item.contentType) }
                                    )
                                }
                            }
                        }
                    }

                    if (doramaGridRows.isNotEmpty()) {
                        item(key = "all_doramas_header", contentType = "section_header") {
                            SectionTitle(
                                text = "Todos los doramas",
                                actionLabel = "Ver más",
                                onActionClick = onSearchClick
                            )
                        }

                        itemsIndexed(
                            items = doramaGridRows,
                            key = { rowIndex, row ->
                                "grid_${rowIndex}_${row.firstOrNull()?.slug.orEmpty()}"
                            },
                            contentType = { _, _ -> "dorama_grid_row" }
                        ) { _, row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                row.forEach { item ->
                                    PosterCard(
                                        item = item,
                                        onClick = { onOpenDetail(item.slug, item.contentType) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(3 - row.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        item(key = "home_explore_footer", contentType = "footer_cta") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (isLoadingMoreDoramas) {
                                    CircularProgressIndicator(
                                        color = ElectricViolet,
                                        modifier = Modifier.size(28.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                } else if (hasMoreHomeDoramas) {
                                    Button(
                                        onClick = onLoadMoreDoramas,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ElectricViolet,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.testTag("home_load_more_doramas_button")
                                    ) {
                                        Text("Cargar más doramas")
                                    }
                                }

                                OutlinedButton(
                                    onClick = onSearchClick,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.7f)),
                                    modifier = Modifier.testTag("home_open_full_catalog_button")
                                ) {
                                    Text("Abrir catálogo completo en Explorar", color = SoftLavender)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = SoftLavender,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TOP_BAR_SCRIM_BRUSH)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = RoundedCornerShape(11.dp),
                    color = ObsidianBlack,
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.7f))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_lixdora_dorama_logo_1796709359210),
                        contentDescription = "Lixdora",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Lixdora",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = DeepVioletContainer.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = SoftLavender,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.ad_free_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftLavender
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("home_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Actualizar estrenos",
                        tint = SoftLavender
                    )
                }
                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier.testTag("home_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Buscar doramas",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroCarousel(
    items: List<DoramaSummary>,
    savedSlugs: Set<String>,
    onOpenDetail: (String, String) -> Unit,
    onToggleWatchlist: (DoramaSummary) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { items.size })
    val context = LocalContext.current

    Column {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 0,
            modifier = Modifier
                .fillMaxWidth()
                .height(410.dp)
        ) { page ->
            val item = items[page]
            val isSaved = savedSlugs.contains(item.slug)
            val heroUrl = item.backdropUrl.ifBlank { item.posterUrl }
            val imageRequest = remember(heroUrl) {
                ImageRequest.Builder(context)
                    .data(heroUrl)
                    .size(720, 420)
                    .build()
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onOpenDetail(item.slug, item.contentType) }
            ) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(HERO_SCRIM_BRUSH)
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ElectricViolet.copy(alpha = 0.28f),
                        border = BorderStroke(1.dp, NeonVioletGlow.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = item.badge,
                            style = MaterialTheme.typography.labelMedium,
                            color = SoftLavender,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { onOpenDetail(item.slug, item.contentType) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricViolet,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(46.dp)
                                .testTag("hero_watch_${item.slug}")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.watch_now),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        OutlinedButton(
                            onClick = { onToggleWatchlist(item) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, PlumBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = PlumSurface.copy(alpha = 0.78f),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.height(46.dp)
                        ) {
                            Icon(
                                imageVector = if (isSaved) Icons.Rounded.Check else Icons.Rounded.Add,
                                contentDescription = null,
                                tint = if (isSaved) NeonVioletGlow else Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isSaved) stringResource(R.string.in_my_list)
                                else stringResource(R.string.add_to_list),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            repeat(items.size) { idx ->
                val selected = pagerState.currentPage == idx
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .height(5.dp)
                        .width(if (selected) 18.dp else 6.dp)
                        .clip(CircleShape)
                        .background(if (selected) ElectricViolet else PlumBorder)
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(
    text: String,
    badgeText: String? = null,
    showHotIcon: Boolean = false,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 22.dp, bottom = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .clip(CircleShape)
                    .background(ACCENT_BAR_BRUSH)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!badgeText.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = DeepVioletContainer,
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.7f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showHotIcon) {
                            Icon(
                                imageVector = Icons.Rounded.Whatshot,
                                contentDescription = null,
                                tint = OrchidPink,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                        }
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = SoftLavender
                        )
                    }
                }
            }
        }

        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = NeonVioletGlow
                )
                Spacer(modifier = Modifier.width(3.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = NeonVioletGlow,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun TopRankedPosterCard(
    rank: Int,
    item: DoramaSummary,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val imageRequest = remember(item.posterUrl) {
        ImageRequest.Builder(context)
            .data(item.posterUrl)
            .size(260, 390)
            .build()
    }

    Column(
        modifier = Modifier
            .width(146.dp)
            .clickable(onClick = onClick)
            .testTag("top10_${rank}_${item.slug}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(194.dp)
        ) {
            // Rank number behind/overlapping bottom-left corner of poster
            Text(
                text = "$rank",
                style = TextStyle(
                    fontSize = if (rank >= 10) 44.sp else 54.sp,
                    fontWeight = FontWeight.Black,
                    brush = TOP_RANK_BRUSH
                ),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = (-2).dp, y = 4.dp)
            )

            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .width(120.dp)
                    .aspectRatio(2f / 3f),
                shape = CARD_SHAPE_14,
                color = PlumSurface,
                border = if (rank <= 3) TOP3_RANK_BORDER else TOP_RANK_BORDER
            ) {
                Box {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = "#$rank ${item.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                        shape = BADGE_SHAPE_7,
                        color = if (rank <= 3) ElectricViolet else ObsidianBlack.copy(alpha = 0.82f)
                    ) {
                        Text(
                            text = "#$rank",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ContinueWatchingCard(
    entry: LocalProgressEntry,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val imageRequest = remember(entry.posterUrl) {
        ImageRequest.Builder(context)
            .data(entry.posterUrl)
            .size(380, 214)
            .build()
    }
    val progress = if (entry.durationMs > 0L) {
        (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0.05f, 1f)
    } else {
        0.2f
    }

    Surface(
        modifier = Modifier
            .width(196.dp)
            .clickable(onClick = onClick)
            .testTag("continue_${entry.doramaSlug}"),
        shape = CARD_SHAPE_14,
        color = PlumSurface,
        border = PLUM_CARD_BORDER
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = entry.doramaTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(PLAY_CIRCLE_BG),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = NeonVioletGlow
                    )
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    shape = BADGE_SHAPE_6,
                    color = ElectricViolet
                ) {
                    Text(
                        text = "${entry.seasonNumber}x${entry.episodeNumber}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = ElectricViolet,
                trackColor = DeepVioletContainer
            )
            Text(
                text = entry.doramaTitle,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun EpisodeHighlightCard(
    episode: EpisodeItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val imageRequest = remember(episode.stillUrl) {
        ImageRequest.Builder(context)
            .data(episode.stillUrl)
            .size(360, 202)
            .build()
    }

    Surface(
        modifier = Modifier
            .width(184.dp)
            .clickable(onClick = onClick)
            .testTag("ep_card_${episode.slug}"),
        shape = CARD_SHAPE_14,
        color = PlumSurface,
        border = PLUM_CARD_BORDER
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
            ) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = episode.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(EPISODE_SCRIM_BRUSH)
                )
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    shape = BADGE_SHAPE_6,
                    color = EP_BADGE_BG
                ) {
                    Text(
                        text = "Ep ${episode.seasonNumber}x${episode.episodeNumber}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = OrchidPink,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
fun PosterCard(
    item: DoramaSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val imageRequest = remember(item.posterUrl) {
        ImageRequest.Builder(context)
            .data(item.posterUrl)
            .size(240, 360)
            .build()
    }

    Column(
        modifier = modifier
            .width(126.dp)
            .clickable(onClick = onClick)
            .testTag("poster_${item.slug}")
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
            shape = CARD_SHAPE_14,
            color = PlumSurface,
            border = POSTER_CARD_BORDER
        ) {
            Box {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (item.year.isNotBlank()) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                        shape = BADGE_SHAPE_6,
                        color = YEAR_BADGE_BG
                    ) {
                        Text(
                            text = item.year,
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftLavender,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
