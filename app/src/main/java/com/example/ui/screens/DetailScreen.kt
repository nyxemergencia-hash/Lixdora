package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.model.DoramaDetail
import com.example.model.DoramaSummary
import com.example.model.EpisodeItem
import com.example.model.UiState
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonVioletGlow
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OrchidPink
import com.example.ui.theme.PlumBorder
import com.example.ui.theme.PlumElevated
import com.example.ui.theme.PlumSurface
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.TextSecondary

private val DETAIL_HERO_SCRIM = Brush.verticalGradient(
    0.0f to ObsidianBlack.copy(alpha = 0.45f),
    0.5f to ObsidianBlack.copy(alpha = 0.65f),
    1.0f to ObsidianBlack
)
private val DETAIL_ACCENT_BRUSH = Brush.verticalGradient(listOf(OrchidPink, ElectricViolet))
private val DETAIL_SHAPE_14 = RoundedCornerShape(14.dp)
private val DETAIL_SHAPE_10 = RoundedCornerShape(10.dp)
private val DETAIL_RATING_SHAPE = RoundedCornerShape(6.dp)
private val DETAIL_BORDER_SOFT = BorderStroke(1.dp, PlumBorder.copy(alpha = 0.7f))
private val DETAIL_PLAY_BG = ObsidianBlack.copy(alpha = 0.72f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    slug: String,
    contentType: String,
    detailState: UiState<DoramaDetail>,
    selectedSeason: Int,
    seasonEpisodes: List<EpisodeItem>,
    isLoadingSeason: Boolean,
    isSaved: Boolean,
    onLoad: () -> Unit,
    onSelectSeason: (Int) -> Unit,
    onBack: () -> Unit,
    onToggleWatchlist: (DoramaSummary) -> Unit,
    onPlayEpisode: (
        doramaSlug: String,
        doramaTitle: String,
        posterUrl: String,
        episodeSlug: String,
        episodeTitle: String,
        season: Int,
        episode: Int
    ) -> Unit
) {
    LaunchedEffect(slug, contentType) {
        onLoad()
    }

    val context = LocalContext.current
    var expandedSynopsis by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .navigationBarsPadding()
    ) {
        when (detailState) {
            is UiState.Loading -> {
                CircularProgressIndicator(
                    color = ElectricViolet,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            is UiState.Error -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = detailState.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = onLoad,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.retry))
                    }
                }
            }

            is UiState.Success -> {
                val detail = detailState.data
                val displayedEpisodes = if (detail.seasons.size <= 1 && seasonEpisodes.isEmpty()) {
                    detail.episodes
                } else {
                    seasonEpisodes
                }
                val firstEpisode = displayedEpisodes.firstOrNull()

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    item(key = "detail_header") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp)
                        ) {
                            val heroBackdropUrl = detail.backdropUrl.ifBlank { detail.posterUrl }
                            val backdropReq = remember(heroBackdropUrl) {
                                ImageRequest.Builder(context)
                                    .data(heroBackdropUrl)
                                    .size(640, 360)
                                    .build()
                            }
                            AsyncImage(
                                model = backdropReq,
                                contentDescription = detail.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(DETAIL_HERO_SCRIM)
                            )

                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .width(108.dp)
                                        .aspectRatio(2f / 3f),
                                    shape = DETAIL_SHAPE_14,
                                    border = BorderStroke(1.dp, PlumBorder)
                                ) {
                                    val posterReq = remember(detail.posterUrl) {
                                        ImageRequest.Builder(context)
                                            .data(detail.posterUrl)
                                            .size(220, 330)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = posterReq,
                                        contentDescription = detail.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                Spacer(modifier = Modifier.width(14.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = detail.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (detail.originalTitle.isNotBlank() &&
                                        !detail.originalTitle.equals(detail.title, true)
                                    ) {
                                        Text(
                                            text = detail.originalTitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            shape = DETAIL_RATING_SHAPE,
                                            color = DeepVioletContainer
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Star,
                                                    contentDescription = null,
                                                    tint = NeonVioletGlow,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    text = detail.rating,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SoftLavender
                                                )
                                            }
                                        }
                                        if (detail.year.isNotBlank()) {
                                            Text(
                                                text = detail.year,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TextSecondary
                                            )
                                        }
                                        Text(
                                            text = detail.status,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = NeonVioletGlow
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "detail_actions") {
                        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (firstEpisode != null) {
                                            onPlayEpisode(
                                                detail.slug,
                                                detail.title,
                                                detail.posterUrl,
                                                firstEpisode.slug,
                                                firstEpisode.title,
                                                firstEpisode.seasonNumber,
                                                firstEpisode.episodeNumber
                                            )
                                        }
                                    },
                                    enabled = firstEpisode != null,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricViolet,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("detail_play_button")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (firstEpisode != null) "Ver ahora" else "Próximamente",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        onToggleWatchlist(
                                            DoramaSummary(
                                                slug = detail.slug,
                                                title = detail.title,
                                                posterUrl = detail.posterUrl,
                                                backdropUrl = detail.backdropUrl,
                                                contentType = detail.contentType,
                                                year = detail.year
                                            )
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, PlumBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = PlumSurface,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .height(50.dp)
                                        .testTag("detail_watchlist_button")
                                ) {
                                    Icon(
                                        imageVector = if (isSaved) Icons.Rounded.Check else Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = if (isSaved) NeonVioletGlow else Color.White
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isSaved) stringResource(R.string.in_my_list)
                                        else stringResource(R.string.add_to_list)
                                    )
                                }
                            }

                            if (detail.genres.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(14.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    detail.genres.forEach { genre ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = PlumSurface,
                                            border = BorderStroke(1.dp, PlumBorder)
                                        ) {
                                            Text(
                                                text = genre,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = SoftLavender,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = detail.synopsis,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = if (expandedSynopsis) Int.MAX_VALUE else 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable { expandedSynopsis = !expandedSynopsis }
                            )

                            Spacer(modifier = Modifier.height(22.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(20.dp)
                                        .clip(CircleShape)
                                        .background(DETAIL_ACCENT_BRUSH)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "${stringResource(R.string.episodes_title)} (${displayedEpisodes.size})",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                            }

                            if (detail.seasons.size > 1) {
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(detail.seasons, key = { it.seasonNumber }) { season ->
                                        val selected = season.seasonNumber == selectedSeason
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onSelectSeason(season.seasonNumber) },
                                            label = { Text("Temp. ${season.seasonNumber}") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = DeepVioletContainer,
                                                selectedLabelColor = SoftLavender,
                                                containerColor = PlumSurface,
                                                labelColor = TextSecondary
                                            ),
                                            border = BorderStroke(1.dp, if (selected) ElectricViolet else PlumBorder),
                                            modifier = Modifier.testTag("season_chip_${season.seasonNumber}")
                                        )
                                    }
                                }
                            }

                            if (isLoadingSeason) {
                                Spacer(modifier = Modifier.height(10.dp))
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = ElectricViolet,
                                    trackColor = DeepVioletContainer
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }

                    if (displayedEpisodes.isEmpty() && !isLoadingSeason) {
                        item(key = "no_episodes") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = PlumSurface,
                                border = BorderStroke(1.dp, PlumBorder)
                            ) {
                                Text(
                                    text = "Aún no hay episodios publicados para esta temporada.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(
                            items = displayedEpisodes,
                            key = { it.slug },
                            contentType = { "episode" }
                        ) { ep ->
                            EpisodeRowCard(
                                episode = ep,
                                onClick = {
                                    onPlayEpisode(
                                        detail.slug,
                                        detail.title,
                                        detail.posterUrl,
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
        }

        Surface(
            modifier = Modifier
                .statusBarsPadding()
                .padding(14.dp)
                .size(44.dp),
            shape = CircleShape,
            color = ObsidianBlack.copy(alpha = 0.68f),
            border = BorderStroke(1.dp, PlumBorder)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("detail_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Volver",
                    tint = Color.White
                )
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(14.dp)
                .size(44.dp),
            shape = CircleShape,
            color = ObsidianBlack.copy(alpha = 0.68f),
            border = BorderStroke(1.dp, PlumBorder)
        ) {
            IconButton(
                onClick = onLoad,
                modifier = Modifier.testTag("detail_refresh_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Actualizar capítulos",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun EpisodeRowCard(
    episode: EpisodeItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val stillRequest = remember(episode.stillUrl) {
        ImageRequest.Builder(context)
            .data(episode.stillUrl)
            .size(232, 132)
            .build()
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable(onClick = onClick)
            .testTag("episode_row_${episode.slug}"),
        shape = DETAIL_SHAPE_14,
        color = PlumSurface,
        border = DETAIL_BORDER_SOFT
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .height(66.dp)
                    .clip(DETAIL_SHAPE_10)
                    .background(PlumElevated)
            ) {
                AsyncImage(
                    model = stillRequest,
                    contentDescription = episode.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(DETAIL_PLAY_BG),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = NeonVioletGlow,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Episodio ${episode.episodeNumber}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = ElectricViolet
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (episode.dateString.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = episode.dateString,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}
