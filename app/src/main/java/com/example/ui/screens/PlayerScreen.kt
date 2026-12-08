package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
import com.example.model.EpisodeItem
import com.example.model.EpisodePlaybackData
import com.example.model.UiState
import com.example.model.VideoServer
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonVioletGlow
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PlumBorder
import com.example.ui.theme.PlumElevated
import com.example.ui.theme.PlumSurface
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.TextSecondary
import java.io.ByteArrayInputStream

private val AD_BLOCK_HOST_FRAGMENTS = listOf(
    "llvpn.com",
    "fulahunslack.com",
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "googletagmanager.com",
    "popads.net",
    "popcash.net",
    "adsterra",
    "propellerads",
    "exoclick",
    "juicyads",
    "trafficjunky",
    "mc.yandex",
    "acscdn.com",
    "onclickalgo",
    "realsrv.com",
    "highcpmgate",
    "tsyndicate.com",
    "hilltopads",
    "monetag",
    "richads",
    "clickadu",
    "ad-maven",
    "admaven",
    "adtng",
    "pushame",
    "pemsrv"
)

private val KNOWN_PLAYER_HOST_FRAGMENTS = listOf(
    "primeload",
    "do7go",
    "playmogo",
    "dood",
    "ds2play",
    "d000d",
    "bysefujedu",
    "filemoon",
    "moonplayer",
    "voe",
    "streamwish",
    "vidhide",
    "doramasflix"
)

@Composable
fun PlayerScreen(
    doramaSlug: String,
    doramaTitle: String,
    posterUrl: String,
    episodeSlug: String,
    episodeTitle: String,
    seasonNumber: Int,
    episodeNumber: Int,
    playbackState: UiState<EpisodePlaybackData>,
    onLoadPlayback: () -> Unit,
    onNavigateEpisode: (EpisodeItem) -> Unit,
    onSaveProgress: (positionMs: Long, durationMs: Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    var selectedServerIdx by remember(episodeSlug) { mutableIntStateOf(0) }
    var reloadNonce by remember(episodeSlug) { mutableIntStateOf(0) }
    var isFullscreen by remember { mutableStateOf(false) }
    var isPaused by remember(episodeSlug) { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var webViewRef by remember(episodeSlug) { mutableStateOf<WebView?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }

    LaunchedEffect(episodeSlug) {
        onLoadPlayback()
        onSaveProgress(10_000L, 2_400_000L)
    }

    // Toggle system bars and orientation when entering/leaving fullscreen
    DisposableEffect(isFullscreen) {
        if (activity != null) {
            val window = activity.window
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (activity != null && isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler {
        if (isFullscreen) {
            isFullscreen = false
        } else {
            onBack()
        }
    }

    fun runVideoJs(jsBody: String) {
        val wv = webViewRef ?: return
        val wrapped = """
            (function() {
              function findVideo(doc) {
                if (!doc) return null;
                var v = doc.querySelector('video');
                if (v) return v;
                var frames = doc.querySelectorAll('iframe');
                for (var i = 0; i < frames.length; i++) {
                  try {
                    var inner = findVideo(frames[i].contentDocument || frames[i].contentWindow.document);
                    if (inner) return inner;
                  } catch (e) {}
                }
                return null;
              }
              var video = findVideo(document);
              if (video) {
                $jsBody
              }
            })();
        """.trimIndent()
        wv.evaluateJavascript(wrapped, null)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .then(if (isFullscreen) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
    ) {
        if (!isFullscreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("player_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Volver",
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = doramaTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Temp $seasonNumber • Episodio $episodeNumber",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeonVioletGlow,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = DeepVioletContainer,
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = SuccessMint,
                            modifier = Modifier.size(13.dp)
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
        }

        // Video viewport
        Box(
            modifier = if (isFullscreen) {
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
            }
        ) {
            when (playbackState) {
                is UiState.Loading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = ElectricViolet)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Conectando servidor sin anuncios…",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                is UiState.Error -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = playbackState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onLoadPlayback,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                            modifier = Modifier.testTag("player_error_retry_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.retry))
                        }
                    }
                }

                is UiState.Success -> {
                    val data = playbackState.data
                    val servers = data.servers
                    val activeServer = servers.getOrNull(selectedServerIdx)

                    if (activeServer == null) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Este capítulo aún no tiene servidores publicados en Doramasflix.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onLoadPlayback,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Verificar de nuevo")
                            }
                        }
                    } else {
                        AdFreeWebPlayerBox(
                            episodeSlug = episodeSlug,
                            server = activeServer,
                            reloadNonce = reloadNonce,
                            onWebViewReady = { webViewRef = it },
                            onCustomViewChanged = { view ->
                                customFullscreenView = view
                                isFullscreen = view != null
                            }
                        )

                        if (customFullscreenView != null) {
                            AndroidView(
                                factory = { customFullscreenView!! },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Fullscreen toggle overlay button
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .size(40.dp),
                        shape = CircleShape,
                        color = ObsidianBlack.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, PlumBorder.copy(alpha = 0.6f))
                    ) {
                        IconButton(
                            onClick = { isFullscreen = !isFullscreen },
                            modifier = Modifier.testTag("player_fullscreen_button")
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit
                                else Icons.Rounded.Fullscreen,
                                contentDescription = "Pantalla completa",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Compact next-episode quick button in fullscreen
                    if (isFullscreen && data.nextEpisode != null) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(14.dp)
                                .clickable {
                                    isFullscreen = false
                                    onNavigateEpisode(data.nextEpisode)
                                }
                                .testTag("player_fullscreen_next_button"),
                            shape = RoundedCornerShape(12.dp),
                            color = ElectricViolet.copy(alpha = 0.9f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Siguiente Cap.",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Siguiente capítulo",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!isFullscreen && playbackState is UiState.Success) {
            val data = playbackState.data
            val servers = data.servers

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                // Playback Control Bar
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = PlumSurface,
                    border = BorderStroke(1.dp, PlumBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerControlIcon(
                            icon = Icons.Rounded.Replay10,
                            label = "-10s",
                            tag = "player_rewind_button",
                            onClick = {
                                runVideoJs("video.currentTime = Math.max(0, video.currentTime - 10);")
                            }
                        )
                        PlayerControlIcon(
                            icon = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            label = if (isPaused) "Play" else "Pausa",
                            tag = "player_play_pause_button",
                            highlighted = true,
                            onClick = {
                                isPaused = !isPaused
                                runVideoJs("if (video.paused) { video.play(); } else { video.pause(); }")
                            }
                        )
                        PlayerControlIcon(
                            icon = Icons.Rounded.Forward10,
                            label = "+10s",
                            tag = "player_forward_button",
                            onClick = {
                                runVideoJs("video.currentTime = video.currentTime + 10;")
                            }
                        )
                        PlayerControlIcon(
                            icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff
                            else Icons.AutoMirrored.Rounded.VolumeUp,
                            label = if (isMuted) "Silencio" else "Audio",
                            tag = "player_mute_button",
                            onClick = {
                                isMuted = !isMuted
                                runVideoJs("video.muted = $isMuted;")
                            }
                        )
                        PlayerControlIcon(
                            icon = Icons.Rounded.Speed,
                            label = "${playbackSpeed}x",
                            tag = "player_speed_button",
                            onClick = {
                                playbackSpeed = when (playbackSpeed) {
                                    1.0f -> 1.25f
                                    1.25f -> 1.5f
                                    1.5f -> 2.0f
                                    else -> 1.0f
                                }
                                runVideoJs("video.playbackRate = $playbackSpeed;")
                            }
                        )
                        PlayerControlIcon(
                            icon = Icons.Rounded.Refresh,
                            label = "Recargar",
                            tag = "player_reload_button",
                            onClick = { reloadNonce++ }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Prev / Next Episode Navigation Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { data.prevEpisode?.let(onNavigateEpisode) },
                        enabled = data.prevEpisode != null,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (data.prevEpisode != null) PlumBorder else PlumBorder.copy(alpha = 0.35f)
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = PlumSurface,
                            contentColor = Color.White,
                            disabledContentColor = TextSecondary.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("player_prev_episode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Capítulo anterior",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Cap. Anterior",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = { data.nextEpisode?.let(onNavigateEpisode) },
                        enabled = data.nextEpisode != null,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricViolet,
                            contentColor = Color.White,
                            disabledContainerColor = PlumSurface,
                            disabledContentColor = TextSecondary.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("player_next_episode_button")
                    ) {
                        Text(
                            text = "Siguiente Cap.",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Siguiente capítulo",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Server Chips
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Hd,
                        contentDescription = null,
                        tint = ElectricViolet
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.select_server),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (servers.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(end = 8.dp)
                    ) {
                        itemsIndexed(servers) { index, srv ->
                            val selected = index == selectedServerIdx
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedServerIdx = index
                                    reloadNonce++
                                    isPaused = false
                                },
                                label = {
                                    Text("${srv.serverName} • ${srv.languageLabel}")
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DeepVioletContainer,
                                    selectedLabelColor = SoftLavender,
                                    containerColor = PlumSurface,
                                    labelColor = TextSecondary
                                ),
                                border = BorderStroke(1.dp, if (selected) ElectricViolet else PlumBorder),
                                modifier = Modifier.testTag("server_chip_$index")
                            )
                        }
                    }
                }

                // Quick Season Episodes Switcher
                if (data.siblingEpisodes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "Capítulos disponibles (${data.siblingEpisodes.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(end = 8.dp)
                    ) {
                        items(data.siblingEpisodes, key = { it.slug }) { ep ->
                            val isCurrent = ep.slug == episodeSlug
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isCurrent) ElectricViolet else PlumSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isCurrent) NeonVioletGlow else PlumBorder
                                ),
                                modifier = Modifier
                                    .clickable(enabled = !isCurrent) {
                                        onNavigateEpisode(ep)
                                    }
                                    .testTag("player_ep_chip_${ep.slug}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "${ep.seasonNumber}x${ep.episodeNumber}",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (isCurrent) Color.White else SoftLavender
                                    )
                                    Text(
                                        text = if (isCurrent) "Viendo" else "Cap. ${ep.episodeNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isCurrent) Color.White.copy(alpha = 0.9f) else TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = PlumSurface,
                    border = BorderStroke(1.dp, PlumBorder)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Reproductor Lixdora optimizado sin anuncios",
                            style = MaterialTheme.typography.titleSmall,
                            color = SoftLavender
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Si un servidor tarda o marca error de red, selecciona otro chip arriba (LixPlay HD, DoodStream o MoonStream) o toca Recargar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerControlIcon(
    icon: ImageVector,
    label: String,
    tag: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(tag)
    ) {
        Surface(
            modifier = Modifier.size(if (highlighted) 42.dp else 36.dp),
            shape = CircleShape,
            color = if (highlighted) ElectricViolet else PlumElevated,
            border = BorderStroke(1.dp, if (highlighted) NeonVioletGlow else PlumBorder)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(if (highlighted) 22.dp else 19.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) SoftLavender else TextSecondary
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AdFreeWebPlayerBox(
    episodeSlug: String,
    server: VideoServer,
    reloadNonce: Int,
    onWebViewReady: (WebView) -> Unit,
    onCustomViewChanged: (View?) -> Unit
) {
    val loadKey = "${episodeSlug}_${server.serverId}_${server.directPlayerUrl}_$reloadNonce"
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                val currentWebView = this
                webViewRef = currentWebView
                setBackgroundColor(AndroidColor.BLACK)
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )

                CookieManager.getInstance().apply {
                    setAcceptCookie(true)
                    setAcceptThirdPartyCookies(currentWebView, true)
                }

                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    setSupportMultipleWindows(true)
                    javaScriptCanOpenWindowsAutomatically = false
                    allowContentAccess = true
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    userAgentString =
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?
                    ): Boolean {
                        // Kill all popup/new-tab ad windows
                        return false
                    }

                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                        onCustomViewChanged(view)
                    }

                    override fun onHideCustomView() {
                        onCustomViewChanged(null)
                    }
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val url = request?.url?.toString().orEmpty()
                        val lower = url.lowercase()

                        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
                            return true
                        }
                        if (AD_BLOCK_HOST_FRAGMENTS.any { lower.contains(it) }) {
                            return true
                        }

                        // Allow automatic HTTP 302 mirror redirects (e.g., do7go -> playmogo),
                        // but block user-tap click-hijack redirects to unknown off-player domains.
                        val host = request?.url?.host?.lowercase().orEmpty()
                        val isKnownPlayerHost = KNOWN_PLAYER_HOST_FRAGMENTS.any { host.contains(it) }
                        if (request?.isForMainFrame == true && request.hasGesture() && !isKnownPlayerHost) {
                            return true
                        }
                        return false
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val lower = request?.url?.toString()?.lowercase().orEmpty()
                        if (AD_BLOCK_HOST_FRAGMENTS.any { lower.contains(it) }) {
                            return WebResourceResponse(
                                "text/plain",
                                "utf-8",
                                ByteArrayInputStream(ByteArray(0))
                            )
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        view?.evaluateJavascript(
                            """
                            (function() {
                              window.open = function() { return null; };
                              var bad = document.querySelectorAll('#sf-overlay, .sf-overlay, ins, [class*="ad-banner"], [id*="ad-overlay"]');
                              bad.forEach(function(el) { el.remove(); });
                            })();
                            """.trimIndent(),
                            null
                        )
                    }
                }

                onWebViewReady(this)
                loadServerIntoWebView(this, server)
                tag = loadKey
            }
        },
        update = { view ->
            onWebViewReady(view)
            if (view.tag != loadKey) {
                loadServerIntoWebView(view, server)
                view.tag = loadKey
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

private fun loadServerIntoWebView(webView: WebView, server: VideoServer) {
    if (server.isPrimeload) {
        val cleanIframeHtml = """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0,user-scalable=no">
              <style>
                html, body { margin:0; padding:0; width:100%; height:100%; background:#000; overflow:hidden; }
                iframe { border:none; width:100%; height:100%; display:block; }
              </style>
            </head>
            <body>
              <iframe id="lix-frame"
                src="${server.directPlayerUrl}"
                allowfullscreen="true"
                webkitallowfullscreen="true"
                mozallowfullscreen="true"
                allow="autoplay; fullscreen; encrypted-media; picture-in-picture">
              </iframe>
            </body>
            </html>
        """.trimIndent()
        webView.loadDataWithBaseURL(
            "https://primeload.co/",
            cleanIframeHtml,
            "text/html",
            "UTF-8",
            null
        )
    } else {
        webView.loadUrl(
            server.directPlayerUrl,
            mapOf("Referer" to "https://doramasflix.io/")
        )
    }
}
