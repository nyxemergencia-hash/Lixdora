package com.example.ui

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.UserSyncRepository
import com.example.data.local.GuestPreferencesStore
import com.example.data.remote.DoramasflixClient
import com.example.model.DoramaDetail
import com.example.model.DoramaSummary
import com.example.model.EpisodeItem
import com.example.model.EpisodePlaybackData
import com.example.model.HomeFeed
import com.example.model.LocalProgressEntry
import com.example.model.LocalWatchlistEntry
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    private val client: DoramasflixClient,
    private val guestStore: GuestPreferencesStore,
    private val syncRepository: UserSyncRepository?,
    private val currentUserId: String?
) : ViewModel() {

    private val _homeState = MutableStateFlow<UiState<HomeFeed>>(UiState.Loading)
    val homeState: StateFlow<UiState<HomeFeed>> = _homeState.asStateFlow()

    private val _isRefreshingHome = MutableStateFlow(false)
    val isRefreshingHome: StateFlow<Boolean> = _isRefreshingHome.asStateFlow()

    private val _exploreItems = MutableStateFlow<UiState<List<DoramaSummary>>>(UiState.Loading)
    val exploreItems: StateFlow<UiState<List<DoramaSummary>>> = _exploreItems.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _exploreFilter = MutableStateFlow("all")
    val exploreFilter: StateFlow<String> = _exploreFilter.asStateFlow()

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

    val preferredAudio: StateFlow<String> = guestStore.preferredAudio.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = "sub"
    )

    val localAvatarPath: StateFlow<String?> = guestStore.observeLocalAvatar(currentUserId).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = null
    )

    val userProfile: StateFlow<UserProfile?> =
        if (syncRepository != null && !currentUserId.isNullOrBlank()) {
            syncRepository.observeUserProfile(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Error observing user profile", error)
                    emit(null)
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = null
                )
        } else {
            flowOf(null).stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = null
            )
        }

    val watchlistState: StateFlow<UiState<List<LocalWatchlistEntry>>> =
        if (syncRepository != null && !currentUserId.isNullOrBlank()) {
            syncRepository.observeWatchlist(currentUserId)
                .map<_, UiState<List<LocalWatchlistEntry>>> { items ->
                    UiState.Success(
                        items.map {
                            LocalWatchlistEntry(
                                slug = it.slug,
                                title = it.title,
                                posterUrl = it.posterUrl,
                                contentType = it.contentType,
                                year = it.year,
                                savedAtEpochMs = it.updatedAt?.toDate()?.time ?: 0L
                            )
                        }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing watchlist", rootError)
                    emit(UiState.Error(rootError.message ?: "Error al cargar Mi Lista"))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = UiState.Loading
                )
        } else {
            guestStore.guestWatchlist
                .map<List<LocalWatchlistEntry>, UiState<List<LocalWatchlistEntry>>> { UiState.Success(it) }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = UiState.Loading
                )
        }

    val historyState: StateFlow<UiState<List<LocalProgressEntry>>> =
        if (syncRepository != null && !currentUserId.isNullOrBlank()) {
            syncRepository.observeHistory(currentUserId)
                .map<_, UiState<List<LocalProgressEntry>>> { items ->
                    UiState.Success(
                        items.map {
                            LocalProgressEntry(
                                doramaSlug = it.doramaSlug,
                                doramaTitle = it.doramaTitle,
                                posterUrl = it.posterUrl,
                                episodeSlug = it.episodeSlug,
                                episodeTitle = it.episodeTitle,
                                seasonNumber = it.seasonNumber.toInt(),
                                episodeNumber = it.episodeNumber.toInt(),
                                positionMs = it.positionMs,
                                durationMs = it.durationMs,
                                updatedAtEpochMs = it.updatedAt?.toDate()?.time ?: 0L
                            )
                        }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing history", rootError)
                    emit(UiState.Error(rootError.message ?: "Error al cargar historial"))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = UiState.Loading
                )
        } else {
            guestStore.guestHistory
                .map<List<LocalProgressEntry>, UiState<List<LocalProgressEntry>>> { UiState.Success(it) }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = UiState.Loading
                )
        }

    val savedSlugs: StateFlow<Set<String>> = combine(watchlistState) { array ->
        val state = array[0]
        if (state is UiState.Success) state.data.map { it.slug }.toSet() else emptySet()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptySet()
    )

    private var searchJob: Job? = null
    private var detailJob: Job? = null
    private var playbackJob: Job? = null
    private var lastHomeRefreshMs: Long = 0L

    init {
        loadHome(forceSpinner = true)
        loadExploreCatalog("all")
        if (syncRepository != null && !currentUserId.isNullOrBlank()) {
            Firebase.auth.currentUser?.let { user ->
                viewModelScope.launch {
                    syncRepository.ensureUserProfile(user)
                    val (guestWatchlist, guestHistory) = guestStore.snapshotGuestData()
                    if (guestWatchlist.isNotEmpty() || guestHistory.isNotEmpty()) {
                        syncRepository.migrateGuestData(guestWatchlist, guestHistory)
                            .onSuccess {
                                guestStore.clearGuestWatchlistAndHistory()
                                _statusBanner.value = "Tu lista de invitado se vinculó a tu cuenta Google"
                            }
                    }
                }
            }
        }
    }

    fun loadHome(forceSpinner: Boolean = false) {
        viewModelScope.launch {
            if (forceSpinner || _homeState.value !is UiState.Success) {
                _homeState.value = UiState.Loading
            } else {
                _isRefreshingHome.value = true
            }
            runCatching { client.fetchHomeFeed() }
                .onSuccess { feed ->
                    lastHomeRefreshMs = System.currentTimeMillis()
                    _homeState.value = UiState.Success(feed)
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "Failed to load home feed", err)
                    if (_homeState.value !is UiState.Success) {
                        _homeState.value = UiState.Error(
                            err.localizedMessage ?: "No se pudo conectar con Doramasflix"
                        )
                    } else {
                        _statusBanner.value = "Error al actualizar catálogo en vivo"
                    }
                }
            _isRefreshingHome.value = false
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
        if (query.isBlank()) {
            loadExploreCatalog(_exploreFilter.value)
            return
        }
        searchJob = viewModelScope.launch {
            _exploreItems.value = UiState.Loading
            runCatching { client.searchCatalog(query) }
                .onSuccess { list ->
                    val filtered = applyFilter(list, _exploreFilter.value)
                    _exploreItems.value = UiState.Success(filtered)
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _exploreItems.value = UiState.Error(
                        err.localizedMessage ?: "Error al buscar en el catálogo"
                    )
                }
        }
    }

    fun setExploreFilter(filter: String) {
        _exploreFilter.value = filter
        val q = _searchQuery.value
        if (q.isNotBlank()) {
            updateSearchQuery(q)
        } else {
            loadExploreCatalog(filter)
        }
    }

    fun loadExploreCatalog(filter: String = _exploreFilter.value) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _exploreItems.value = UiState.Loading
            runCatching {
                when (filter) {
                    "peliculas" -> client.fetchCatalog("peliculas")
                    "doramas" -> client.fetchCatalog("doramas")
                    else -> {
                        val doramas = client.fetchCatalog("doramas")
                        val movies = client.fetchCatalog("peliculas")
                        (doramas + movies.take(12)).distinctBy { "${it.contentType}_${it.slug}" }
                    }
                }
            }.onSuccess { list ->
                _exploreItems.value = UiState.Success(list)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _exploreItems.value = UiState.Error(
                    err.localizedMessage ?: "No se pudo cargar el catálogo"
                )
            }
        }
    }

    private fun applyFilter(list: List<DoramaSummary>, filter: String): List<DoramaSummary> {
        return when (filter) {
            "doramas" -> list.filter { it.contentType == "dorama" }
            "peliculas" -> list.filter { it.contentType == "pelicula" }
            else -> list
        }
    }

    fun loadDetail(slug: String, contentType: String) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            _detailState.value = UiState.Loading
            _selectedSeason.value = 1
            _seasonEpisodes.value = emptyList()
            runCatching { client.fetchDoramaDetail(slug, contentType) }
                .onSuccess { detail ->
                    _detailState.value = UiState.Success(detail)
                    val initialSeasonNum = detail.episodes.firstOrNull()?.seasonNumber ?: 1
                    _selectedSeason.value = initialSeasonNum
                    _seasonEpisodes.value = detail.episodes
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _detailState.value = UiState.Error(
                        err.localizedMessage ?: "Error al cargar los detalles del dorama"
                    )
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
                // Merge with detail episodes if detail is already loaded for the same dorama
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
            if (syncRepository != null && !currentUserId.isNullOrBlank()) {
                syncRepository.toggleWatchlist(item)
                    .onSuccess { added ->
                        _statusBanner.value = if (added) "Guardado en Mi Lista" else "Quitado de Mi Lista"
                    }
                    .onFailure {
                        _statusBanner.value = "No se pudo actualizar Mi Lista"
                    }
            } else {
                val added = guestStore.toggleWatchlist(item)
                _statusBanner.value = if (added) "Guardado en Mi Lista (local)" else "Quitado de Mi Lista"
            }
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
            if (syncRepository != null && !currentUserId.isNullOrBlank()) {
                syncRepository.saveWatchProgress(
                    doramaSlug = doramaSlug,
                    doramaTitle = doramaTitle,
                    posterUrl = posterUrl,
                    episodeSlug = episodeSlug,
                    episodeTitle = episodeTitle,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    positionMs = positionMs,
                    durationMs = durationMs
                )
            } else {
                guestStore.saveHistory(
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
    }

    fun updateProfile(
        displayName: String,
        selectedPhotoToken: String?,
        pickedImageUri: Uri?
    ) {
        val uid = currentUserId ?: return
        val repo = syncRepository ?: return
        viewModelScope.launch {
            _isSavingProfile.value = true
            var targetPhoto = selectedPhotoToken
            if (pickedImageUri != null) {
                val saved = guestStore.saveLocalAvatar(uid, pickedImageUri)
                if (saved.isSuccess) {
                    targetPhoto = "local:avatar"
                } else {
                    _statusBanner.value = "No se pudo guardar la imagen seleccionada"
                    _isSavingProfile.value = false
                    return@launch
                }
            } else if (selectedPhotoToken != null && selectedPhotoToken != "local:avatar") {
                guestStore.clearLocalAvatar(uid)
            }

            repo.updateUserProfile(
                displayName = displayName,
                photoUrl = targetPhoto,
                preferredAudio = preferredAudio.value
            ).onSuccess {
                _statusBanner.value = "Perfil actualizado"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Error al guardar el perfil"
            }
            _isSavingProfile.value = false
        }
    }

    fun setPreferredAudio(audio: String) {
        viewModelScope.launch {
            guestStore.setPreferredAudio(audio)
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
