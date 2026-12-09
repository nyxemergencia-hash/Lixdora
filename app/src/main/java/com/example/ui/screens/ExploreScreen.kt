package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DoramaSummary
import com.example.model.UiState
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OrchidPink
import com.example.ui.theme.PlumBorder
import com.example.ui.theme.PlumSurface
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.TextSecondary

private val EXPLORE_FILTERS = listOf(
    "all" to "Todo",
    "doramas" to "Doramas",
    "peliculas" to "Películas",
    "genre:accion" to "Acción",
    "genre:romance" to "Romance",
    "genre:comedia" to "Comedia",
    "genre:drama" to "Drama",
    "genre:fantasia" to "Fantasía",
    "genre:suspenso" to "Suspenso",
    "genre:misterio" to "Misterio",
    "genre:historico" to "Histórico",
    "genre:escolar" to "Escolar",
    "genre:ciencia-ficcion" to "Sci-Fi"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    query: String,
    activeFilter: String,
    itemsState: UiState<List<DoramaSummary>>,
    hasMorePages: Boolean,
    isLoadingMore: Boolean,
    onQueryChange: (String) -> Unit,
    onFilterChange: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onOpenDetail: (slug: String, contentType: String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(24.dp)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(OrchidPink, ElectricViolet)))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Explorar catálogo",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
            }
            val loadedCount = (itemsState as? UiState.Success)?.data?.size ?: 0
            if (loadedCount > 0) {
                androidx.compose.material3.Surface(
                    shape = CircleShape,
                    color = DeepVioletContainer,
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "$loadedCount títulos",
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftLavender,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            placeholder = {
                Text(
                    text = stringResource(R.string.search_hint),
                    color = TextSecondary
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = ElectricViolet
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = "Limpiar búsqueda",
                            tint = TextSecondary
                        )
                    }
                }
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = PlumSurface,
                unfocusedContainerColor = PlumSurface,
                focusedBorderColor = ElectricViolet,
                unfocusedBorderColor = PlumBorder,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("explore_search_input")
        )

        Spacer(modifier = Modifier.height(12.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 8.dp)
        ) {
            items(EXPLORE_FILTERS, key = { it.first }) { (key, label) ->
                val selected = activeFilter == key
                FilterChip(
                    selected = selected,
                    onClick = { onFilterChange(key) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = DeepVioletContainer,
                        selectedLabelColor = SoftLavender,
                        containerColor = PlumSurface,
                        labelColor = TextSecondary
                    ),
                    border = BorderStroke(1.dp, if (selected) ElectricViolet else PlumBorder),
                    modifier = Modifier.testTag("filter_$key")
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        PullToRefreshBox(
            isRefreshing = itemsState is UiState.Loading,
            onRefresh = onRetry,
            modifier = Modifier.fillMaxSize()
        ) {
            when (itemsState) {
                is UiState.Loading -> {
                    CircularProgressIndicator(
                        color = ElectricViolet,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                is UiState.Error -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = itemsState.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Text(" ${stringResource(R.string.retry)}")
                        }
                    }
                }

                is UiState.Success -> {
                    val items = remember(itemsState.data) {
                        itemsState.data.distinctBy { "${it.contentType}_${it.slug}" }
                    }
                    if (items.isEmpty()) {
                        Text(
                            text = if (query.isNotBlank()) {
                                "No encontramos resultados para \"$query\"."
                            } else {
                                "No hay títulos disponibles en esta categoría por ahora."
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextSecondary,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else {
                        val gridState = rememberLazyGridState()
                        val shouldLoadMore by remember(items.size, hasMorePages, isLoadingMore) {
                            derivedStateOf {
                                if (!hasMorePages || isLoadingMore) false
                                else {
                                    val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                                    lastVisible >= (items.size - 8).coerceAtLeast(0)
                                }
                            }
                        }

                        LaunchedEffect(shouldLoadMore) {
                            if (shouldLoadMore) {
                                onLoadMore()
                            }
                        }

                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Adaptive(minSize = 108.dp),
                            contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(
                                items = items,
                                key = { "explore_${it.contentType}_${it.slug}" },
                                contentType = { "poster" }
                            ) { item ->
                                PosterCard(
                                    item = item,
                                    onClick = { onOpenDetail(item.slug, item.contentType) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            if (isLoadingMore) {
                                item(
                                    key = "explore_loading_more",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = ElectricViolet,
                                            modifier = Modifier.size(28.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                    }
                                }
                            } else if (hasMorePages) {
                                item(
                                    key = "explore_load_more_btn",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        OutlinedButton(
                                            onClick = onLoadMore,
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.7f)),
                                            modifier = Modifier.testTag("explore_load_more_button")
                                        ) {
                                            Text("Cargar más doramas", color = SoftLavender)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
