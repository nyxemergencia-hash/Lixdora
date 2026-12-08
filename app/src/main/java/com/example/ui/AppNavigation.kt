package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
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
import com.example.auth.GoogleAuthHelper
import com.example.data.firebase.UserSyncRepository
import com.example.data.local.GuestPreferencesStore
import com.example.data.remote.DoramasflixClient
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DetailScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MyListScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PlumBorder
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object ExploreRoute
@Serializable data object MyListRoute
@Serializable data object ProfileRoute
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

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun LixdoraApp(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val guestStore = remember(context) { GuestPreferencesStore(context.applicationContext) }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val isGuestMode by guestStore.isGuestMode
        .collectAsStateWithLifecycle(initialValue = false)

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            GoogleAuthHelper.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    scope.launch { guestStore.setGuestMode(false) }
                },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null && !isGuestMode) {
        AuthScreen(
            onAuthSuccess = {
                scope.launch { guestStore.setGuestMode(false) }
            },
            onContinueAsGuest = {
                scope.launch { guestStore.setGuestMode(true) }
            }
        )
    } else {
        val sessionKey = if (user != null) "user_${user.uid}" else "guest"
        key(sessionKey) {
            LixdoraMainShell(
                sessionKey = sessionKey,
                currentUser = user,
                guestStore = guestStore,
                onExitSession = {
                    scope.launch { guestStore.setGuestMode(false) }
                }
            )
        }
    }
}

@Composable
private fun LixdoraMainShell(
    sessionKey: String,
    currentUser: FirebaseUser?,
    guestStore: GuestPreferencesStore,
    onExitSession: () -> Unit
) {
    val uid = currentUser?.uid
    val viewModel: MainViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val syncRepo = if (!uid.isNullOrBlank()) {
                    val dbId = app.getString(R.string.firestore_database_id)
                    UserSyncRepository(FirebaseFirestore.getInstance(dbId))
                } else {
                    null
                }
                MainViewModel(
                    client = DoramasflixClient(),
                    guestStore = guestStore,
                    syncRepository = syncRepo,
                    currentUserId = uid
                )
            }
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val isRefreshingHome by viewModel.isRefreshingHome.collectAsStateWithLifecycle()
    val exploreItems by viewModel.exploreItems.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val exploreFilter by viewModel.exploreFilter.collectAsStateWithLifecycle()
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val selectedSeason by viewModel.selectedSeason.collectAsStateWithLifecycle()
    val seasonEpisodes by viewModel.seasonEpisodes.collectAsStateWithLifecycle()
    val isLoadingSeason by viewModel.isLoadingSeason.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val historyState by viewModel.historyState.collectAsStateWithLifecycle()
    val savedSlugs by viewModel.savedSlugs.collectAsStateWithLifecycle()
    val preferredAudio by viewModel.preferredAudio.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val localAvatarPath by viewModel.localAvatarPath.collectAsStateWithLifecycle()
    val isSavingProfile by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val showChrome = currentDestination?.let { dest ->
        !dest.hasRoute<DetailRoute>() && !dest.hasRoute<PlayerRoute>()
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
                                historyState = historyState,
                                savedSlugs = savedSlugs,
                                onRetry = { viewModel.loadHome(forceSpinner = true) },
                                onRefresh = { viewModel.loadHome(forceSpinner = false) },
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
                                onQueryChange = viewModel::updateSearchQuery,
                                onFilterChange = viewModel::setExploreFilter,
                                onRetry = { viewModel.loadExploreCatalog() },
                                onOpenDetail = { slug, type ->
                                    navController.navigate(DetailRoute(slug, type))
                                }
                            )
                        }

                        composable<MyListRoute> {
                            MyListScreen(
                                watchlistState = watchlistState,
                                isGuestMode = currentUser == null,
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
                            ProfileScreen(
                                currentUser = currentUser,
                                userProfile = userProfile,
                                localAvatarPath = localAvatarPath,
                                isSavingProfile = isSavingProfile,
                                preferredAudio = preferredAudio,
                                onPreferredAudioChange = viewModel::setPreferredAudio,
                                onSaveProfile = viewModel::updateProfile,
                                onAuthSuccess = { onExitSession() },
                                onExitSession = onExitSession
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
}
