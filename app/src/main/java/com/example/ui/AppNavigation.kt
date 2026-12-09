package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.data.local.LocalProfileRepository
import com.example.data.local.backup.ImportMode
import com.example.data.local.backup.LixdoraBackupManager
import com.example.data.remote.DoramasflixClient
import com.example.data.update.AppUpdateManager
import com.example.model.UiState
import com.example.ui.screens.BackupScreen
import com.example.ui.screens.DetailScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MyListScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.NeonVioletGlow
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PlumBorder
import com.example.ui.theme.PlumSurface
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.TextSecondary
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object ExploreRoute
@Serializable data object MyListRoute
@Serializable data object ProfileRoute
@Serializable data object BackupRoute
@Serializable data class DetailRoute(val slug: String, val contentType: String)
@Serializable data class PlayerRoute(
    val doramaSlug: String,
    val doramaTitle: String,
    val posterUrl: String,
    val episodeSlug: String,
    val episodeTitle: String,
    val seasonNumber: Int,
    val episodeNumber: Int
)

private data class TopTab<T : Any>(
    val route: T,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TOP_TABS = listOf(
    TopTab(HomeRoute, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
    TopTab(ExploreRoute, R.string.nav_search, Icons.Rounded.Explore, Icons.Outlined.Explore),
    TopTab(MyListRoute, R.string.nav_mylist, Icons.Rounded.Bookmark, Icons.Outlined.BookmarkBorder),
    TopTab(ProfileRoute, R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.PersonOutline)
)

@Composable
fun LixdoraApp() {
    val context = LocalContext.current
    val profileRepo = remember(context) { LocalProfileRepository.getInstance(context.applicationContext) }

    LaunchedEffect(profileRepo) {
        profileRepo.initialize()
    }

    val isInitialized by profileRepo.isInitialized.collectAsStateWithLifecycle()
    val onboardingCompleted by profileRepo.onboardingCompleted.collectAsStateWithLifecycle(initialValue = false)
    val activeProfile by profileRepo.activeProfile.collectAsStateWithLifecycle(initialValue = null)

    LaunchedEffect(isInitialized, onboardingCompleted, activeProfile) {
        if (isInitialized && (!onboardingCompleted || activeProfile == null)) {
            profileRepo.createInitialProfile(markFreshLaunchNotice = true)
        }
    }

    if (!isInitialized || !onboardingCompleted || activeProfile == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = ElectricViolet)
        }
        return
    }

    LixdoraMainShell(profileRepo = profileRepo)
}

@Composable
private fun LixdoraMainShell(
    profileRepo: LocalProfileRepository
) {
    val viewModel: MainViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                MainViewModel(
                    client = DoramasflixClient(),
                    profileRepo = profileRepo
                )
            }
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val isRefreshingHome by viewModel.isRefreshingHome.collectAsStateWithLifecycle()
    val isLoadingMoreHome by viewModel.isLoadingMoreHome.collectAsStateWithLifecycle()
    val hasMoreHomeDoramas by viewModel.hasMoreHomeDoramas.collectAsStateWithLifecycle()
    val exploreItems by viewModel.exploreItems.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val exploreFilter by viewModel.exploreFilter.collectAsStateWithLifecycle()
    val hasMoreExplorePages by viewModel.hasMoreExplorePages.collectAsStateWithLifecycle()
    val isLoadingMoreExplore by viewModel.isLoadingMoreExplore.collectAsStateWithLifecycle()
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val selectedSeason by viewModel.selectedSeason.collectAsStateWithLifecycle()
    val seasonEpisodes by viewModel.seasonEpisodes.collectAsStateWithLifecycle()
    val isLoadingSeason by viewModel.isLoadingSeason.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val historyState by viewModel.historyState.collectAsStateWithLifecycle()
    val savedSlugs by viewModel.savedSlugs.collectAsStateWithLifecycle()
    val preferredAudio by viewModel.preferredAudio.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val activityLogCount by viewModel.activityLogCount.collectAsStateWithLifecycle()
    val isSavingProfile by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    val isBackupBusy by viewModel.isBackupBusy.collectAsStateWithLifecycle()
    val pendingImportPreview by viewModel.pendingImportPreview.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val needsFirstLaunchNotice by profileRepo.needsFirstLaunchNotice.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()
    val updateCheckNotice by viewModel.updateCheckNotice.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val quickRestoreContract = remember {
        object : ActivityResultContracts.OpenDocument() {
            override fun createIntent(context: Context, input: Array<String>): Intent {
                return super.createIntent(context, input).also {
                    LixdoraBackupManager.applyDownloadsInitialUri(it)
                }
            }
        }
    }
    val quickRestoreLauncher = rememberLauncherForActivityResult(
        contract = quickRestoreContract
    ) { uri ->
        if (uri != null) {
            profileRepo.markFirstLaunchNoticeSeen()
            viewModel.inspectBackupForImport(uri)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val showChrome = currentDestination?.let { dest ->
        !dest.hasRoute<DetailRoute>() &&
            !dest.hasRoute<PlayerRoute>() &&
            !dest.hasRoute<BackupRoute>()
    } ?: true

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBlack,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = DeepVioletContainer,
                        contentColor = SoftLavender
                    )
                }
            },
            bottomBar = {
                if (showChrome && !useRail) {
                    Column {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = PlumBorder.copy(alpha = 0.55f)
                        )
                        NavigationBar(
                            containerColor = MidnightSurface,
                            tonalElevation = 0.dp
                        ) {
                            TOP_TABS.forEach { tab ->
                                val selected = currentDestination?.hasRoute(tab.route::class) == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(tab.labelRes),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = SoftLavender,
                                        selectedTextColor = SoftLavender,
                                        indicatorColor = DeepVioletContainer,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    )
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useRail) {
                    NavigationRail(
                        containerColor = MidnightSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        TOP_TABS.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = SoftLavender,
                                    selectedTextColor = SoftLavender,
                                    indicatorColor = DeepVioletContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = HomeRoute
                    ) {
                        composable<HomeRoute> {
                            HomeScreen(
                                homeState = homeState,
                                isRefreshing = isRefreshingHome,
                                isLoadingMoreDoramas = isLoadingMoreHome,
                                hasMoreHomeDoramas = hasMoreHomeDoramas,
                                historyState = historyState,
                                savedSlugs = savedSlugs,
                                onRetry = { viewModel.loadHome(forceSpinner = true) },
                                onRefresh = { viewModel.loadHome(forceSpinner = false) },
                                onLoadMoreDoramas = viewModel::loadMoreHomeDoramas,
                                onResumeCheck = { viewModel.refreshHomeIfStale() },
                                onSearchClick = {
                                    navController.navigate(ExploreRoute) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onOpenCategory = { filterKey ->
                                    viewModel.setExploreFilter(filterKey)
                                    navController.navigate(ExploreRoute) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onOpenDetail = { slug, type ->
                                    navController.navigate(DetailRoute(slug, type))
                                },
                                onPlayEpisode = { dSlug, dTitle, poster, epSlug, epTitle, season, ep ->
                                    navController.navigate(
                                        PlayerRoute(dSlug, dTitle, poster, epSlug, epTitle, season, ep)
                                    )
                                },
                                onToggleWatchlist = viewModel::toggleWatchlist
                            )
                        }

                        composable<ExploreRoute> {
                            ExploreScreen(
                                query = searchQuery,
                                activeFilter = exploreFilter,
                                itemsState = exploreItems,
                                hasMorePages = hasMoreExplorePages,
                                isLoadingMore = isLoadingMoreExplore,
                                onQueryChange = viewModel::updateSearchQuery,
                                onFilterChange = viewModel::setExploreFilter,
                                onLoadMore = viewModel::loadNextExplorePage,
                                onRetry = { viewModel.loadExploreCatalog(forceRefresh = true) },
                                onOpenDetail = { slug, type ->
                                    navController.navigate(DetailRoute(slug, type))
                                }
                            )
                        }

                        composable<MyListRoute> {
                            MyListScreen(
                                watchlistState = watchlistState,
                                onExploreClick = {
                                    navController.navigate(ExploreRoute) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onOpenDetail = { slug, type ->
                                    navController.navigate(DetailRoute(slug, type))
                                }
                            )
                        }

                        composable<ProfileRoute> {
                            val localAvatarFile = remember(activeProfile?.id, activeProfile?.updatedAtEpochMs) {
                                profileRepo.getAvatarFile(activeProfile?.id)
                            }
                            val watchlistCount = (watchlistState as? UiState.Success)?.data?.size ?: 0
                            val historyCount = (historyState as? UiState.Success)?.data?.size ?: 0

                            ProfileScreen(
                                activeProfile = activeProfile,
                                localAvatarFile = localAvatarFile,
                                watchlistCount = watchlistCount,
                                historyCount = historyCount,
                                isSavingProfile = isSavingProfile,
                                preferredAudio = preferredAudio,
                                isCheckingUpdate = isCheckingUpdate,
                                updateCheckNotice = updateCheckNotice,
                                onPreferredAudioChange = viewModel::setPreferredAudio,
                                onSaveProfile = viewModel::updateProfile,
                                onOpenBackup = {
                                    navController.navigate(BackupRoute) {
                                        launchSingleTop = true
                                    }
                                },
                                onCheckUpdates = { viewModel.checkForUpdates(manual = true) }
                            )
                        }

                        composable<BackupRoute> {
                            val watchlistCount = (watchlistState as? UiState.Success)?.data?.size ?: 0
                            val historyCount = (historyState as? UiState.Success)?.data?.size ?: 0

                            BackupScreen(
                                activeProfile = activeProfile,
                                watchlistCount = watchlistCount,
                                historyCount = historyCount,
                                activityLogCount = activityLogCount,
                                isBackupBusy = isBackupBusy,
                                pendingImportPreview = pendingImportPreview,
                                onBack = { navController.popBackStack() },
                                onExportToUri = viewModel::exportBackupToUri,
                                onExportToDownloads = viewModel::exportBackupToDownloads,
                                onSelectBackupForImport = viewModel::inspectBackupForImport,
                                onConfirmImportBackup = viewModel::confirmImportBackup,
                                onDismissImportPreview = viewModel::dismissImportPreview,
                                onShowMessage = viewModel::showMessage
                            )
                        }

                        composable<DetailRoute> { entry ->
                            val route: DetailRoute = entry.toRoute()
                            DetailScreen(
                                slug = route.slug,
                                contentType = route.contentType,
                                detailState = detailState,
                                selectedSeason = selectedSeason,
                                seasonEpisodes = seasonEpisodes,
                                isLoadingSeason = isLoadingSeason,
                                isSaved = savedSlugs.contains(route.slug),
                                onLoad = { viewModel.loadDetail(route.slug, route.contentType) },
                                onSelectSeason = viewModel::selectSeason,
                                onBack = { navController.popBackStack() },
                                onToggleWatchlist = viewModel::toggleWatchlist,
                                onPlayEpisode = { dSlug, dTitle, poster, epSlug, epTitle, season, ep ->
                                    navController.navigate(
                                        PlayerRoute(dSlug, dTitle, poster, epSlug, epTitle, season, ep)
                                    )
                                }
                            )
                        }

                        composable<PlayerRoute> { entry ->
                            val route: PlayerRoute = entry.toRoute()
                            PlayerScreen(
                                doramaSlug = route.doramaSlug,
                                doramaTitle = route.doramaTitle,
                                posterUrl = route.posterUrl,
                                episodeSlug = route.episodeSlug,
                                episodeTitle = route.episodeTitle,
                                seasonNumber = route.seasonNumber,
                                episodeNumber = route.episodeNumber,
                                preferredAudio = preferredAudio,
                                playbackState = playbackState,
                                onLoadPlayback = {
                                    viewModel.loadEpisodePlayback(
                                        episodeSlug = route.episodeSlug,
                                        doramaSlug = route.doramaSlug,
                                        doramaTitle = route.doramaTitle,
                                        posterUrl = route.posterUrl
                                    )
                                },
                                onNavigateEpisode = { nextEp ->
                                    navController.navigate(
                                        PlayerRoute(
                                            doramaSlug = route.doramaSlug,
                                            doramaTitle = route.doramaTitle,
                                            posterUrl = route.posterUrl,
                                            episodeSlug = nextEp.slug,
                                            episodeTitle = nextEp.title,
                                            seasonNumber = nextEp.seasonNumber,
                                            episodeNumber = nextEp.episodeNumber
                                        )
                                    ) {
                                        popUpTo<PlayerRoute> { inclusive = true }
                                    }
                                },
                                onSaveProgress = { pos, dur ->
                                    viewModel.saveWatchProgress(
                                        doramaSlug = route.doramaSlug,
                                        doramaTitle = route.doramaTitle,
                                        posterUrl = route.posterUrl,
                                        episodeSlug = route.episodeSlug,
                                        episodeTitle = route.episodeTitle,
                                        seasonNumber = route.seasonNumber,
                                        episodeNumber = route.episodeNumber,
                                        positionMs = pos,
                                        durationMs = dur
                                    )
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }

    if (needsFirstLaunchNotice && availableUpdate == null) {
        AlertDialog(
            onDismissRequest = { profileRepo.markFirstLaunchNoticeSeen() },
            containerColor = PlumSurface,
            titleContentColor = Color.White,
            textContentColor = SoftLavender,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = NeonVioletGlow
                )
            },
            title = { Text("¡Gracias por usar Lixdora!") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Muchas gracias por descargar y probar la app. Seguimos mejorándola día a día, por lo que aún puede tener algunos crasheos ocasionales.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Tus doramas y tu perfil se guardan automáticamente en tu dispositivo y en Descargas/Lixdora/${LixdoraBackupManager.AUTO_BACKUP_FILE_NAME}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftLavender
                    )
                    OutlinedButton(
                        onClick = {
                            quickRestoreLauncher.launch(
                                arrayOf("application/json", "application/zip", "application/octet-stream", "*/*")
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, PlumBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("first_launch_restore_backup_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("¿Tenías datos guardados? Recuperar", color = SoftLavender)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { profileRepo.markFirstLaunchNoticeSeen() },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    modifier = Modifier.testTag("first_launch_dismiss_button")
                ) {
                    Text("Entendido", color = Color.White)
                }
            }
        )
    }

    if (pendingImportPreview != null && currentDestination?.hasRoute<BackupRoute>() != true) {
        val preview = pendingImportPreview!!
        AlertDialog(
            onDismissRequest = viewModel::dismissImportPreview,
            containerColor = PlumSurface,
            titleContentColor = Color.White,
            textContentColor = SoftLavender,
            title = { Text("Restaurar respaldo guardado") },
            text = {
                Text(
                    text = "Perfil: ${preview.profile.displayName}\n• ${preview.watchlist.size} en Mi Lista\n• ${preview.watchHistory.size} en historial",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmImportBackup(ImportMode.REPLACE) },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                ) {
                    Text("Restaurar datos", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissImportPreview) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }

    if (availableUpdate != null) {
        val info = availableUpdate!!
        AlertDialog(
            onDismissRequest = viewModel::dismissUpdateDialog,
            containerColor = PlumSurface,
            titleContentColor = Color.White,
            textContentColor = SoftLavender,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = NeonVioletGlow
                )
            },
            title = { Text("Nueva versión disponible: v${info.versionName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Tienes v${com.example.BuildConfig.VERSION_NAME} (Compilación ${com.example.BuildConfig.VERSION_CODE}). Actualiza a v${info.versionName} encima de tu instalación actual sin desinstalar ni perder tus datos.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                    if (info.releaseNotes.isNotBlank()) {
                        Text(
                            text = info.releaseNotes.take(260),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val started = AppUpdateManager.startApkDownload(context, info)
                        if (started) {
                            viewModel.showMessage("Descargando Lixdora v${info.versionName}… Toca la notificación al terminar para instalar.")
                        } else {
                            val apkUrl = info.apkDownloadUrl.orEmpty()
                            if (apkUrl.isNotBlank()) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl)))
                                }
                            }
                        }
                        viewModel.dismissUpdateDialog()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    modifier = Modifier.testTag("update_now_button")
                ) {
                    Text("Actualizar ahora", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissUpdateDialog) {
                    Text("Más tarde", color = TextSecondary)
                }
            }
        )
    }
}
