package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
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
import androidx.compose.material.icons.rounded.FastForward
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
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import kotlinx.coroutines.delay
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
    "popunder",
    "adsterra",
    "propellerads",
    "exoclick",
    "juicyads",
    "trafficjunky",
    "trafficstars",
    "ero-advertising",
    "mc.yandex",
    "acscdn.com",
    "onclickalgo",
    "onclickperformance",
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
    "pushance",
    "pemsrv",
    "alwingulio",
    "betterbanner",
    "bidgear",
    "1xbet",
    "bet365"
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
    preferredAudio: String = "sub",
    playbackState: UiState<EpisodePlaybackData>,
    onLoadPlayback: () -> Unit,
    onNavigateEpisode: (EpisodeItem) -> Unit,
    onSaveProgress: (positionMs: Long, durationMs: Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    var selectedServerIdx by remember(episodeSlug) { mutableIntStateOf(0) }
    var serverInitialized by remember(episodeSlug) { mutableStateOf(false) }
    var reloadNonce by remember(episodeSlug) { mutableIntStateOf(0) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showFullscreenOverlay by remember { mutableStateOf(true) }
    var isPaused by remember(episodeSlug) { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }

    var pageProgress by remember(episodeSlug, selectedServerIdx, reloadNonce) { mutableIntStateOf(0) }
    var hasWebError by remember(episodeSlug, selectedServerIdx, reloadNonce) { mutableStateOf(false) }
    var currentPosSec by remember(episodeSlug) { mutableFloatStateOf(0f) }
    var durationSec by remember(episodeSlug) { mutableFloatStateOf(0f) }

    var webViewRef by remember(episodeSlug) { mutableStateOf<WebView?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }

    LaunchedEffect(episodeSlug) {
        onLoadPlayback()
        onSaveProgress(5_000L, 2_400_000L)
    }

    LaunchedEffect(playbackState, episodeSlug) {
        val success = playbackState as? UiState.Success ?: return@LaunchedEffect
        val servers = success.data.servers
        if (!serverInitialized && servers.isNotEmpty()) {
            val preferredIdx = if (preferredAudio == "lat") {
                servers.indexOfFirst { it.isSpanish }
            } else {
                servers.indexOfFirst { !it.isSpanish }
            }
            selectedServerIdx = if (preferredIdx >= 0) preferredIdx else 0
            serverInitialized = true
        } else if (selectedServerIdx >= servers.size) {
            selectedServerIdx = 0
        }
    }

    fun runVideoJs(jsBody: String, onResult: ((String) -> Unit)? = null) {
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
              return '';
            })();
        """.trimIndent()
        runCatching {
            wv.evaluateJavascript(wrapped) { raw ->
                onResult?.invoke(raw.orEmpty())
            }
        }
    }

    // Lightweight periodic progress sync (every 10s) without driving any UI slider
    LaunchedEffect(episodeSlug, webViewRef, selectedServerIdx, reloadNonce) {
        while (true) {
            delay(10_000L)
            val wv = webViewRef ?: continue
            runCatching {
                wv.evaluateJavascript(
                    """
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
                      if (!video) return '';
                      return (video.currentTime || 0).toFixed(1) + '|' + (video.duration || 0).toFixed(1) + '|' + (video.paused ? '1' : '0');
                    })();
                    """.trimIndent()
                ) { raw ->
                    val cleaned = raw?.trim('"')?.trim().orEmpty()
                    val parts = cleaned.split("|")
                    if (parts.size == 3) {
                        val pos = parts[0].toFloatOrNull()
                        val dur = parts[1].toFloatOrNull()
                        val pausedFlag = parts[2] == "1"
                        if (pos != null && pos >= 0f) currentPosSec = pos
                        if (dur != null && dur > 0f && !dur.isNaN()) durationSec = dur
                        isPaused = pausedFlag
                        if (pos != null && dur != null && dur > 0f) {
                            onSaveProgress((pos * 1000f).toLong(), (dur * 1000f).toLong())
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(episodeSlug) {
        onDispose {
            webViewRef = null
            if (currentPosSec > 0f && durationSec > 0f) {
                onSaveProgress((currentPosSec * 1000f).toLong(), (durationSec * 1000f).toLong())
            }
        }
    }

    // Toggle system bars and orientation safely when entering/leaving fullscreen
    DisposableEffect(isFullscreen) {
        if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
            runCatching {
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
        }
        onDispose {
            if (activity != null && isFullscreen && !activity.isDestroyed) {
                runCatching {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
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
                            playbackSpeed = playbackSpeed,
                            onProgressChanged = { pct -> pageProgress = pct },
                            onLoadError = { hasWebError = true },
                            onWebViewReady = { webViewRef = it },
                            onCustomViewChanged = { view ->
                                customFullscreenView = view
                                isFullscreen = view != null
                            }
                        )

                        val fsView = customFullscreenView
                        if (fsView != null) {
                            AndroidView(
                                factory = {
                                    (fsView.parent as? ViewGroup)?.removeView(fsView)
                                    fsView
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // Loading indicator bar while server initializes
                        if (pageProgress in 1..95) {
                            LinearProgressIndicator(
                                progress = { pageProgress / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .height(3.dp),
                                color = ElectricViolet,
                                trackColor = Color.Transparent
                            )
                        }

                        if (hasWebError) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(16.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = ObsidianBlack.copy(alpha = 0.88f),
                                border = BorderStroke(1.dp, ElectricViolet)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Este servidor tardó o falló al cargar.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (servers.size > 1) {
                                            Button(
                                                onClick = {
                                                    selectedServerIdx = (selectedServerIdx + 1) % servers.size
                                                    hasWebError = false
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                                            ) {
                                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Siguiente servidor")
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                hasWebError = false
                                                reloadNonce++
                                            },
                                            border = BorderStroke(1.dp, PlumBorder)
                                        ) {
                                            Text("Reintentar", color = SoftLavender)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isFullscreen) {
                        // Toggle visibility button in fullscreen
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp)
                                .size(38.dp),
                            shape = CircleShape,
                            color = ObsidianBlack.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, PlumBorder.copy(alpha = 0.6f))
                        ) {
                            IconButton(onClick = { showFullscreenOverlay = !showFullscreenOverlay }) {
                                Icon(
                                    imageVector = if (showFullscreenOverlay) Icons.Rounded.VisibilityOff
                                    else Icons.Rounded.Visibility,
                                    contentDescription = "Mostrar u ocultar controles",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Fullscreen toggle overlay button
                    if (!isFullscreen || showFullscreenOverlay) {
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
                    }

                    // Fullscreen bottom quick-controls overlay
                    if (isFullscreen && showFullscreenOverlay) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = ObsidianBlack.copy(alpha = 0.75f),
                                border = BorderStroke(1.dp, PlumBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = {
                                        runVideoJs("video.currentTime = Math.max(0, video.currentTime - 10);")
                                    }) {
                                        Icon(Icons.Rounded.Replay10, contentDescription = "-10s", tint = Color.White)
                                    }
                                    IconButton(onClick = {
                                        isPaused = !isPaused
                                        runVideoJs("if (video.paused) { video.play(); } else { video.pause(); }")
                                    }) {
                                        Icon(
                                            if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                            contentDescription = "Play/Pausa",
                                            tint = NeonVioletGlow
                                        )
                                    }
                                    IconButton(onClick = {
                                        runVideoJs("video.currentTime = video.currentTime + 10;")
                                    }) {
                                        Icon(Icons.Rounded.Forward10, contentDescription = "+10s", tint = Color.White)
                                    }
                                    IconButton(onClick = {
                                        runVideoJs("video.currentTime = Math.min((video.duration || 99999), video.currentTime + 85);")
                                    }) {
                                        Icon(Icons.Rounded.FastForward, contentDescription = "Omitir intro", tint = SoftLavender)
                                    }
                                }
                            }

                            if (data.nextEpisode != null) {
                                Surface(
                                    modifier = Modifier
                                        .clickable {
                                            isFullscreen = false
                                            onNavigateEpisode(data.nextEpisode)
                                        }
                                        .testTag("player_fullscreen_next_button"),
                                    shape = CircleShape,
                                    color = ElectricViolet.copy(alpha = 0.92f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
                // Playback Control Bar (without seek bar, with Omitir Intro)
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
                            icon = Icons.Rounded.FastForward,
                            label = "Omitir intro",
                            tag = "player_skip_intro_button",
                            onClick = {
                                runVideoJs("video.currentTime = Math.min((video.duration || 99999), video.currentTime + 85);")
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
                            onClick = {
                                hasWebError = false
                                reloadNonce++
                            }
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

                // Separated Spanish & Original Language Servers
                val indexedServers = remember(servers) { servers.mapIndexed { idx, srv -> idx to srv } }
                val spanishServers = remember(indexedServers) { indexedServers.filter { it.second.isSpanish } }
                val originalServers = remember(indexedServers) { indexedServers.filter { !it.second.isSpanish } }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                    if (servers.size > 1) {
                        Text(
                            text = "Cambiar mirror",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonVioletGlow,
                            modifier = Modifier
                                .clickable {
                                    selectedServerIdx = (selectedServerIdx + 1) % servers.size
                                    hasWebError = false
                                    isPaused = false
                                }
                                .testTag("player_switch_next_server")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Spanish Servers Group
                ServerLanguageGroup(
                    title = "Español (Latino / Castellano)",
                    emptyText = "No hay audio en español para este capítulo.",
                    items = spanishServers,
                    selectedServerIdx = selectedServerIdx,
                    tagPrefix = "server_es",
                    onSelect = { idx ->
                        selectedServerIdx = idx
                        hasWebError = false
                        reloadNonce++
                        isPaused = false
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Original Language Servers Group
                ServerLanguageGroup(
                    title = "Idioma Original (Sub Español)",
                    emptyText = "No hay servidores en idioma original para este capítulo.",
                    items = originalServers,
                    selectedServerIdx = selectedServerIdx,
                    tagPrefix = "server_orig",
                    onSelect = { idx ->
                        selectedServerIdx = idx
                        hasWebError = false
                        reloadNonce++
                        isPaused = false
                    }
                )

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
                            text = "Usa Omitir intro (+85s), -10s / +10s o cambia entre servidores en Español e Idioma Original sin salir de la app.",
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
private fun ServerLanguageGroup(
    title: String,
    emptyText: String,
    items: List<Pair<Int, VideoServer>>,
    selectedServerIdx: Int,
    tagPrefix: String,
    onSelect: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Translate,
                contentDescription = null,
                tint = SoftLavender,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "$title (${items.size})",
                style = MaterialTheme.typography.labelLarge,
                color = SoftLavender
            )
        }
        if (items.isEmpty()) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary.copy(alpha = 0.7f),
                modifier = Modifier.padding(vertical = 2.dp)
            )
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 8.dp)
            ) {
                itemsIndexed(items) { pos, (globalIdx, srv) ->
                    val selected = globalIdx == selectedServerIdx
                    FilterChip(
                        selected = selected,
                        onClick = { onSelect(globalIdx) },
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
                        modifier = Modifier.testTag("${tagPrefix}_$pos")
                    )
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
            .padding(horizontal = 4.dp, vertical = 4.dp)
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
            color = if (highlighted) SoftLavender else TextSecondary,
            maxLines = 1
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AdFreeWebPlayerBox(
    episodeSlug: String,
    server: VideoServer,
    reloadNonce: Int,
    playbackSpeed: Float,
    onProgressChanged: (Int) -> Unit,
    onLoadError: () -> Unit,
    onWebViewReady: (WebView) -> Unit,
    onCustomViewChanged: (View?) -> Unit
) {
    val loadKey = "${episodeSlug}_${server.serverId}_${server.directPlayerUrl}_$reloadNonce"
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.apply {
                    stopLoading()
                    loadUrl("about:blank")
                    destroy()
                }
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

                runCatching {
                    CookieManager.getInstance().apply {
                        setAcceptCookie(true)
                        setAcceptThirdPartyCookies(currentWebView, true)
                    }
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
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        onProgressChanged(newProgress)
                    }

                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?
                    ): Boolean {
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

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        super.onReceivedError(view, request, error)
                        if (request?.isForMainFrame == true) {
                            onLoadError()
                        }
                    }

                    override fun onReceivedHttpError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        errorResponse: WebResourceResponse?
                    ) {
                        super.onReceivedHttpError(view, request, errorResponse)
                        if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 0) >= 400) {
                            onLoadError()
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?
                    ): Boolean {
                        onLoadError()
                        return true
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        runCatching {
                            view?.evaluateJavascript(
                                """
                                (function() {
                                  function hardenDoc(doc) {
                                    if (!doc) return;
                                    try {
                                      if (doc.defaultView) {
                                        doc.defaultView.open = function() { return null; };
                                        doc.defaultView.alert = function() {};
                                        doc.defaultView.confirm = function() { return false; };
                                      }
                                      var bad = doc.querySelectorAll('#sf-overlay, .sf-overlay, ins, [class*="ad-banner"], [id*="ad-overlay"], a[target="_blank"][style*="fixed"], a[target="_blank"][style*="absolute"]');
                                      bad.forEach(function(el) {
                                        if (!el.querySelector('video')) el.remove();
                                      });
                                      var v = doc.querySelector('video');
                                      if (v) {
                                        v.playsInline = true;
                                        v.playbackRate = $playbackSpeed;
                                      }
                                    } catch (e) {}
                                  }
                                  hardenDoc(document);
                                  var frames = document.querySelectorAll('iframe');
                                  for (var i = 0; i < frames.length; i++) {
                                    try {
                                      hardenDoc(frames[i].contentDocument || frames[i].contentWindow.document);
                                    } catch (e) {}
                                  }
                                })();
                                """.trimIndent(),
                                null
                            )
                        }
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
