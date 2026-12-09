package com.example.ui

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.LocalProfileRepository
import com.example.data.local.backup.BackupFormat
import com.example.data.local.backup.ImportMode
import com.example.data.local.backup.ParsedLixdoraBackup
import com.example.data.local.db.LocalProfileEntity
import com.example.data.remote.DoramasflixClient
import com.example.data.update.AppUpdateInfo
import com.example.data.update.AppUpdateManager
import com.example.data.update.UpdateCheckResult
import com.example.model.DoramaDetail
import com.example.model.DoramaSummary
import com.example.model.EpisodeItem
import com.example.model.EpisodePlaybackData
import com.example.model.HomeFeed
import com.example.model.LocalProgressEntry
import com.example.model.LocalWatchlistEntry
import com.example.model.UiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    private val client: DoramasflixClient,
    private val profileRepo: LocalProfileRepository
) : ViewModel() {

    private val _homeState = MutableStateFlow<UiState<HomeFeed>>(UiState.Loading)
    val homeState: StateFlow<UiState<HomeFeed>> = _homeState.asStateFlow()

    private val _isRefreshingHome = MutableStateFlow(false)
    val isRefreshingHome: StateFlow<Boolean> = _isRefreshingHome.asStateFlow()

    private val _isLoadingMoreHome = MutableStateFlow(false)
    val isLoadingMoreHome: StateFlow<Boolean> = _isLoadingMoreHome.asStateFlow()

    private val _hasMoreHomeDoramas = MutableStateFlow(true)
    val hasMoreHomeDoramas: StateFlow<Boolean> = _hasMoreHomeDoramas.asStateFlow()

    private val _exploreItems = MutableStateFlow<UiState<List<DoramaSummary>>>(UiState.Loading)
    val exploreItems: StateFlow<UiState<List<DoramaSummary>>> = _exploreItems.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _exploreFilter = MutableStateFlow("all")
    val exploreFilter: StateFlow<String> = _exploreFilter.asStateFlow()

    private val _hasMoreExplorePages = MutableStateFlow(false)
    val hasMoreExplorePages: StateFlow<Boolean> = _hasMoreExplorePages.asStateFlow()

    private val _isLoadingMoreExplore = MutableStateFlow(false)
    val isLoadingMoreExplore: StateFlow<Boolean> = _isLoadingMoreExplore.asStateFlow()

    private val _detailState = MutableStateFlow<UiState<DoramaDetail>>(UiState.Loading)
    val detailState: StateFlow<UiState<DoramaDetail>> = _detailState.asStateFlow()

    private val _selectedSeason = MutableStateFlow(1)
    val selectedSeason: StateFlow<Int> = _selectedSeason.asStateFlow()

    private val _seasonEpisodes = MutableStateFlow<List<EpisodeItem>>(emptyList())
    val seasonEpisodes: StateFlow<List<EpisodeItem>> = _seasonEpisodes.asStateFlow()

    private val _isLoadingSeason = MutableStateFlow(false)
    val isLoadingSeason: StateFlow<Boolean> = _isLoadingSeason.asStateFlow()

    private val _playbackState = MutableStateFlow<UiState<EpisodePlaybackData>>(UiState.Loading)
    val playbackState: StateFlow<UiState<EpisodePlaybackData>> = _playbackState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isSavingProfile = MutableStateFlow(false)
    val isSavingProfile: StateFlow<Boolean> = _isSavingProfile.asStateFlow()

    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    private val _pendingImportPreview = MutableStateFlow<ParsedLixdoraBackup?>(null)
    val pendingImportPreview: StateFlow<ParsedLixdoraBackup?> = _pendingImportPreview.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _updateCheckNotice = MutableStateFlow<String?>(null)
    val updateCheckNotice: StateFlow<String?> = _updateCheckNotice.asStateFlow()

    val activeProfile: StateFlow<LocalProfileEntity?> = profileRepo.activeProfile.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = null
    )

    val preferredAudio: StateFlow<String> = activeProfile
        .map { it?.preferredAudio ?: "sub" }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = "sub"
        )

    val watchlistState: StateFlow<UiState<List<LocalWatchlistEntry>>> =
        profileRepo.watchlist
            .map<List<LocalWatchlistEntry>, UiState<List<LocalWatchlistEntry>>> { UiState.Success(it) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val historyState: StateFlow<UiState<List<LocalProgressEntry>>> =
        profileRepo.history
            .map<List<LocalProgressEntry>, UiState<List<LocalProgressEntry>>> { UiState.Success(it) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val activityLogCount: StateFlow<Int> =
        profileRepo.activityLogs
            .map { it.size }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = 0
            )

    val savedSlugs: StateFlow<Set<String>> = combine(watchlistState) { array ->
        val state = array[0]
        if (state is UiState.Success) state.data.map { it.slug }.toSet() else emptySet()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptySet()
    )

    private var homeJob: Job? = null
    private var loadMoreHomeJob: Job? = null
    private var searchJob: Job? = null
    private var loadMoreExploreJob: Job? = null
    private var detailJob: Job? = null
    private var playbackJob: Job? = null
    private var lastHomeRefreshMs: Long = 0L
    private var homeDoramasPage: Int = 2
    private var explorePage: Int = 1

    init {
        loadHome(forceSpinner = true)
        if (BuildConfig.UPDATE_CHECK_URL.isNotBlank()) {
            viewModelScope.launch {
                delay(3000L)
                checkForUpdates(manual = false)
            }
        }
    }

    fun loadHome(forceSpinner: Boolean = false) {
        homeJob?.cancel()
        loadMoreHomeJob?.cancel()
        _isLoadingMoreHome.value = false
        homeJob = viewModelScope.launch {
            if (forceSpinner || _homeState.value !is UiState.Success) {
                _homeState.value = UiState.Loading
            } else {
                _isRefreshingHome.value = true
            }
            runCatching { client.fetchHomeFeed() }
                .onSuccess { feed ->
                    lastHomeRefreshMs = System.currentTimeMillis()
                    homeDoramasPage = 2
                    _hasMoreHomeDoramas.value = feed.popularDoramas.size >= 40
                    _homeState.value = UiState.Success(feed)
                    seedExploreFromHomeIfReady(feed)
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "Failed to load home feed", err)
                    if (_homeState.value !is UiState.Success) {
                        val msg = err.localizedMessage ?: "No se pudo conectar con Doramasflix"
                        _homeState.value = UiState.Error(msg)
                        if (_exploreItems.value is UiState.Loading) {
                            _exploreItems.value = UiState.Error(msg)
                        }
                    } else {
                        _statusBanner.value = "Error al actualizar catálogo en vivo"
                    }
                }
            _isRefreshingHome.value = false
        }
    }

    private fun seedExploreFromHomeIfReady(feed: HomeFeed) {
        if (_exploreFilter.value != "all" || _searchQuery.value.isNotBlank()) return
        if (_exploreItems.value is UiState.Success) return
        val combined = interleaveExploreItems(feed.popularDoramas, feed.movies)
            .distinctBy { "${it.contentType}_${it.slug}" }
        if (combined.isNotEmpty()) {
            explorePage = 2
            _hasMoreExplorePages.value = true
            _exploreItems.value = UiState.Success(combined)
        }
    }

    private fun interleaveExploreItems(
        doramas: List<DoramaSummary>,
        movies: List<DoramaSummary>
    ): List<DoramaSummary> {
        val result = ArrayList<DoramaSummary>(doramas.size + movies.size)
        val max = maxOf(doramas.size, movies.size)
        for (i in 0 until max) {
            if (i < doramas.size) result.add(doramas[i])
            if (i < movies.size && i % 2 == 0) result.add(movies[i])
        }
        for (i in movies.indices) {
            if (i % 2 != 0) result.add(movies[i])
        }
        return result
    }

    fun loadMoreHomeDoramas() {
        val currentFeed = (_homeState.value as? UiState.Success)?.data ?: return
        if (_isLoadingMoreHome.value || !_hasMoreHomeDoramas.value) return

        val nextPage = homeDoramasPage + 1
        loadMoreHomeJob = viewModelScope.launch {
            _isLoadingMoreHome.value = true
            runCatching { client.fetchMoreHomeDoramas(nextPage) }
                .onSuccess { pageResult ->
                    homeDoramasPage = nextPage
                    val mergedDoramas = (currentFeed.popularDoramas + pageResult.items)
                        .distinctBy { it.slug }
                    val addedNew = mergedDoramas.size > currentFeed.popularDoramas.size
                    _hasMoreHomeDoramas.value = pageResult.hasNextPage && addedNew
                    _homeState.value = UiState.Success(
                        currentFeed.copy(popularDoramas = mergedDoramas)
                    )
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _hasMoreHomeDoramas.value = false
                }
            _isLoadingMoreHome.value = false
        }
    }

    fun refreshHomeIfStale() {
        val elapsed = System.currentTimeMillis() - lastHomeRefreshMs
        if (elapsed > 60_000L && _homeState.value is UiState.Success) {
            loadHome(forceSpinner = false)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        loadMoreExploreJob?.cancel()
        _isLoadingMoreExplore.value = false
        if (query.isBlank()) {
            loadExploreCatalog(_exploreFilter.value)
            return
        }
        searchJob = viewModelScope.launch {
            delay(300L)
            _exploreItems.value = UiState.Loading
            explorePage = 1
            runCatching { client.searchCatalogPage(query, page = 1) }
                .onSuccess { result ->
                    val filtered = applyFilter(result.items, _exploreFilter.value)
                    _hasMoreExplorePages.value = result.hasNextPage
                    _exploreItems.value = UiState.Success(filtered)
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _hasMoreExplorePages.value = false
                    _exploreItems.value = UiState.Error(
                        err.localizedMessage ?: "Error al buscar en el catálogo"
                    )
                }
        }
    }

    fun setExploreFilter(filter: String) {
        _exploreFilter.value = filter
        val q = _searchQuery.value
        val serverFilter = isServerCategoryFilter(filter)
        if (q.isNotBlank() && !serverFilter) {
            updateSearchQuery(q)
        } else {
            if (serverFilter && q.isNotBlank()) {
                _searchQuery.value = ""
            }
            loadExploreCatalog(filter)
        }
    }

    fun loadExploreCatalog(filter: String = _exploreFilter.value, forceRefresh: Boolean = false) {
        searchJob?.cancel()
        loadMoreExploreJob?.cancel()
        _isLoadingMoreExplore.value = false
        searchJob = viewModelScope.launch {
            _exploreItems.value = UiState.Loading
            explorePage = 1
            runCatching {
                client.fetchCatalogPage(filterKey = filter, page = 1, forceRefresh = forceRefresh)
            }.onSuccess { result ->
                explorePage = result.page
                _hasMoreExplorePages.value = result.hasNextPage
                _exploreItems.value = UiState.Success(result.items)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _hasMoreExplorePages.value = false
                _exploreItems.value = UiState.Error(
                    err.localizedMessage ?: "No se pudo cargar el catálogo"
                )
            }
        }
    }

    fun loadNextExplorePage() {
        val currentState = _exploreItems.value as? UiState.Success ?: return
        if (_isLoadingMoreExplore.value || !_hasMoreExplorePages.value) return

        val nextPage = explorePage + 1
        val query = _searchQuery.value
        val filter = _exploreFilter.value

        loadMoreExploreJob = viewModelScope.launch {
            _isLoadingMoreExplore.value = true
            runCatching {
                if (query.isNotBlank() && !isServerCategoryFilter(filter)) {
                    val res = client.searchCatalogPage(query, page = nextPage)
                    res.copy(items = applyFilter(res.items, filter))
                } else {
                    client.fetchCatalogPage(filterKey = filter, page = nextPage, forceRefresh = false)
                }
            }.onSuccess { result ->
                explorePage = nextPage
                val merged = (currentState.data + result.items)
                    .distinctBy { "${it.contentType}_${it.slug}" }
                val addedNew = merged.size > currentState.data.size
                _hasMoreExplorePages.value = result.hasNextPage && addedNew
                _exploreItems.value = UiState.Success(merged)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _hasMoreExplorePages.value = false
            }
            _isLoadingMoreExplore.value = false
        }
    }

    private fun isServerCategoryFilter(filter: String): Boolean {
        return filter.startsWith("genre:") ||
            filter.startsWith("label:") ||
            filter.startsWith("theme:")
    }

    private fun applyFilter(list: List<DoramaSummary>, filter: String): List<DoramaSummary> {
        return when (filter) {
            "doramas" -> list.filter { it.contentType == "dorama" }
            "peliculas" -> list.filter { it.contentType == "pelicula" }
            else -> list
        }
    }

    fun loadDetail(slug: String, contentType: String) {
        val currentSuccess = (_detailState.value as? UiState.Success)?.data
        val isSameTitle = currentSuccess?.slug == slug && currentSuccess.contentType == contentType
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            if (!isSameTitle) {
                _detailState.value = UiState.Loading
                _selectedSeason.value = 1
                _seasonEpisodes.value = emptyList()
            }
            runCatching { client.fetchDoramaDetail(slug, contentType) }
                .onSuccess { detail ->
                    _detailState.value = UiState.Success(detail)
                    val initialSeasonNum = detail.episodes.firstOrNull()?.seasonNumber ?: 1
                    _selectedSeason.value = initialSeasonNum
                    _seasonEpisodes.value = detail.episodes
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    if (!isSameTitle) {
                        _detailState.value = UiState.Error(
                            err.localizedMessage ?: "Error al cargar los detalles del dorama"
                        )
                    }
                }
        }
    }

    fun selectSeason(seasonNumber: Int) {
        val detail = (_detailState.value as? UiState.Success)?.data ?: return
        _selectedSeason.value = seasonNumber
        val matchingInitial = detail.episodes.filter { it.seasonNumber == seasonNumber }
        if (matchingInitial.isNotEmpty()) {
            _seasonEpisodes.value = matchingInitial
            return
        }
        viewModelScope.launch {
            _isLoadingSeason.value = true
            runCatching {
                client.fetchSeasonEpisodes(
                    doramaSlug = detail.slug,
                    doramaTitle = detail.title,
                    fallbackStill = detail.posterUrl,
                    seasonNumber = seasonNumber
                )
            }.onSuccess { list ->
                _seasonEpisodes.value = list
            }.onFailure {
                _seasonEpisodes.value = emptyList()
            }
            _isLoadingSeason.value = false
        }
    }

    fun loadEpisodePlayback(
        episodeSlug: String,
        doramaSlug: String,
        doramaTitle: String,
        posterUrl: String
    ) {
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            _playbackState.value = UiState.Loading
            runCatching {
                client.fetchEpisodePlayback(
                    episodeSlug = episodeSlug,
                    doramaSlug = doramaSlug,
                    doramaTitle = doramaTitle,
                    fallbackStill = posterUrl
                )
            }.onSuccess { data ->
                val detail = (_detailState.value as? UiState.Success)?.data
                val merged = if (detail != null && detail.slug == doramaSlug && detail.episodes.isNotEmpty()) {
                    val combined = (detail.episodes + data.siblingEpisodes)
                        .distinctBy { it.slug }
                        .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
                    val idx = combined.indexOfFirst { it.slug == episodeSlug }
                    data.copy(
                        siblingEpisodes = combined,
                        prevEpisode = if (idx > 0) combined[idx - 1] else data.prevEpisode,
                        nextEpisode = if (idx >= 0 && idx + 1 < combined.size) combined[idx + 1] else data.nextEpisode
                    )
                } else {
                    data
                }
                _playbackState.value = UiState.Success(merged)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _playbackState.value = UiState.Error(
                    err.localizedMessage ?: "No se pudieron obtener los servidores del episodio"
                )
            }
        }
    }

    fun toggleWatchlist(item: DoramaSummary) {
        viewModelScope.launch {
            val added = profileRepo.toggleWatchlist(item)
            _statusBanner.value = if (added) "Guardado en Mi Lista" else "Quitado de Mi Lista"
        }
    }

    fun saveWatchProgress(
        doramaSlug: String,
        doramaTitle: String,
        posterUrl: String,
        episodeSlug: String,
        episodeTitle: String,
        seasonNumber: Int,
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long
    ) {
        viewModelScope.launch {
            profileRepo.saveWatchProgress(
                LocalProgressEntry(
                    doramaSlug = doramaSlug,
                    doramaTitle = doramaTitle,
                    posterUrl = posterUrl,
                    episodeSlug = episodeSlug,
                    episodeTitle = episodeTitle,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun updateProfile(
        displayName: String,
        selectedPhotoToken: String?,
        pickedImageUri: Uri?
    ) {
        viewModelScope.launch {
            _isSavingProfile.value = true
            profileRepo.updateProfile(
                displayName = displayName,
                selectedAvatarToken = selectedPhotoToken,
                pickedImageUri = pickedImageUri
            ).onSuccess {
                _statusBanner.value = "Perfil local actualizado"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Error al guardar el perfil"
            }
            _isSavingProfile.value = false
        }
    }

    fun setPreferredAudio(audio: String) {
        viewModelScope.launch {
            profileRepo.setPreferredAudio(audio)
        }
    }

    fun exportBackupToUri(uri: Uri, format: BackupFormat) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            profileRepo.exportBackupToUri(uri, format)
                .onSuccess { summary ->
                    _statusBanner.value =
                        "Respaldo ${format.name} guardado (${summary.watchlistCount} guardados, ${summary.historyCount} en historial)"
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "No se pudo exportar el respaldo"
                }
            _isBackupBusy.value = false
        }
    }

    fun exportBackupToDownloads(format: BackupFormat) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            profileRepo.exportBackupToPublicDownloads(format)
                .onSuccess { summary ->
                    _statusBanner.value =
                        "Respaldo guardado en ${summary.destinationLabel}"
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "No se pudo guardar en Descargas"
                }
            _isBackupBusy.value = false
        }
    }

    fun inspectBackupForImport(uri: Uri) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            profileRepo.inspectBackupUri(uri)
                .onSuccess { parsed ->
                    _pendingImportPreview.value = parsed
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "El respaldo no es válido o está dañado"
                }
            _isBackupBusy.value = false
        }
    }

    fun confirmImportBackup(mode: ImportMode) {
        val parsed = _pendingImportPreview.value ?: return
        viewModelScope.launch {
            _isBackupBusy.value = true
            profileRepo.importBackup(parsed, mode)
                .onSuccess { profile ->
                    _pendingImportPreview.value = null
                    _statusBanner.value = if (mode == ImportMode.REPLACE) {
                        "Perfil restaurado: ${profile.displayName} (${profile.id.take(8)}…)"
                    } else {
                        "Datos del respaldo fusionados sin duplicados"
                    }
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Error al importar respaldo"
                }
            _isBackupBusy.value = false
        }
    }

    fun dismissImportPreview() {
        _pendingImportPreview.value = null
    }

    val releasesPageUrl: String?
        get() = AppUpdateManager.deriveWebReleasesUrl()

    fun checkForUpdates(manual: Boolean = true) {
        if (_isCheckingUpdate.value) return
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            when (val res = AppUpdateManager.checkForUpdate()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _availableUpdate.value = res.info
                    _updateCheckNotice.value = "¡Nueva versión disponible: Lixdora v${res.info.versionName}!"
                }
                UpdateCheckResult.UpToDate -> {
                    if (manual) {
                        _updateCheckNotice.value = "Ya tienes la versión más reciente (v${BuildConfig.VERSION_NAME})."
                    }
                }
                UpdateCheckResult.NotConfigured -> {
                    if (manual) {
                        _updateCheckNotice.value = "Compilación v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}). Las actualizaciones automáticas se activan en Releases de GitHub."
                    }
                }
                is UpdateCheckResult.Failed -> {
                    if (manual) {
                        _updateCheckNotice.value = res.message
                    }
                }
            }
            _isCheckingUpdate.value = false
        }
    }

    fun dismissUpdateDialog() {
        _availableUpdate.value = null
    }

    fun showMessage(message: String) {
        _statusBanner.value = message
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
