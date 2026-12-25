package be.streaming.realstream.feature.torrents

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.cachedIn
import androidx.paging.filter
import be.streaming.realstream.core.domain.model.Favorite
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.TorrentSort
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.model.toUserMessage
import be.streaming.realstream.core.domain.repository.FavoriteRepository
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import be.streaming.realstream.core.domain.usecase.GetTorrentInfoUseCase
import be.streaming.realstream.core.domain.usecase.GetTorrentsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

private const val TAG = "TorrentsViewModel"
private const val SEARCH_DEBOUNCE_MS = 300L

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class TorrentsViewModel @Inject constructor(
    getTorrents: GetTorrentsUseCase,
    private val getTorrentInfo: GetTorrentInfoUseCase,
    private val torrentRepository: TorrentRepository,
    private val metadataRepository: MetadataRepository,
    private val watchHistoryRepository: WatchHistoryRepository,
    private val favoriteRepository: FavoriteRepository,
    private val preferences: PlayerPreferenceRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOrder = MutableStateFlow(TorrentSort.DATE_DESC)
    val sortOrder: StateFlow<TorrentSort> = _sortOrder.asStateFlow()
    fun setSortOrder(sort: TorrentSort) { _sortOrder.value = sort }

    /** Liste de Real-Debrid : redemandée quand le tri change, pas à chaque lettre tapée dans la recherche. */
    private val allTorrents = _sortOrder.flatMapLatest { getTorrents(it) }.cachedIn(viewModelScope)

    val torrentsPager = combine(
        allTorrents,
        _searchQuery.debounce { if (it.isBlank()) 0L else SEARCH_DEBOUNCE_MS }
    ) { torrents, query ->
        if (query.isBlank()) torrents else torrents.filter { it.filename.contains(query.trim(), ignoreCase = true) }
    }.cachedIn(viewModelScope)

    fun setSearchQuery(query: String) { _searchQuery.value = query }

    private val _username = MutableStateFlow<String?>(null)
    val username: StateFlow<String?> = _username.asStateFlow()

    /**
     * Cache TMDB par filename (clé) → MediaMetadata résolue (ou null si pas de match).
     * Survit à la rotation, ne survit pas à la mort du process (acceptable, OkHttp cache prend le relais).
     */
    private val _metadataByFilename = MutableStateFlow<Map<String, MediaMetadata?>>(emptyMap())
    val metadataByFilename: StateFlow<Map<String, MediaMetadata?>> = _metadataByFilename.asStateFlow()

    private val metadataMutex = Mutex()
    private val inFlightFetches = mutableSetOf<String>()

    /**
     * Cache progression de visionnage par torrent.id. Pour un torrent multi-fichiers
     * (série), on stocke la progression MAX trouvée sur tous les fichierlinks.
     * Permet d'afficher la WatchProgressBar sous le poster sans relire la DB à chaque scroll.
     */
    private val _watchProgress = MutableStateFlow<Map<String, Int>>(emptyMap())
    val watchProgress: StateFlow<Map<String, Int>> = _watchProgress.asStateFlow()

    /** Suit la base : la liste est à jour au retour du lecteur. Nulle tant que la base n'est pas lue. */
    val continueWatching: StateFlow<List<WatchHistory>?> = watchHistoryRepository.observeRecentInProgress()
        .onEach { items -> items.forEach { requestMetadata(it.filename) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Nulle tant que la base n'est pas lue. */
    val favorites: StateFlow<List<Favorite>?> = favoriteRepository.observeFavorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val favoriteIds: StateFlow<Set<String>> = favoriteRepository.observeFavoriteIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun toggleFavorite(torrentId: String, filename: String) {
        viewModelScope.launch { favoriteRepository.toggle(torrentId, filename) }
    }

    init {
        viewModelScope.launch {
            torrentRepository.getUserInfo().fold(
                onSuccess = { (username, _, type) ->
                    Log.d(TAG, "Compte connecté — type=$type")
                    _username.value = username
                },
                onFailure = { Log.e(TAG, "getUser erreur: ${it.message}") }
            )
        }
        viewModelScope.launch {
            torrentRepository.checkDownloads().fold(
                onSuccess = { count -> Log.d(TAG, "Downloads disponibles : $count éléments") },
                onFailure = { Log.e(TAG, "checkDownloads erreur: ${it.message}") }
            )
        }
        // Changer de langue recrée l'activité, pas ce ViewModel : titres et résumés sont redemandés dans la nouvelle.
        viewModelScope.launch {
            preferences.getLanguage().distinctUntilChanged().drop(1).collect { reloadMetadata() }
        }
    }

    private suspend fun reloadMetadata() {
        val known = metadataMutex.withLock {
            _metadataByFilename.value.keys.also { _metadataByFilename.value = emptyMap() }
        }
        known.forEach(::requestMetadata)
    }

    /**
     * Déclenche le fetch TMDB pour [filename]. Idempotent : ne refetch pas si déjà
     * en cache ou en cours. Appelé par chaque TorrentCard via LaunchedEffect.
     */
    fun requestMetadata(filename: String) {
        viewModelScope.launch {
            val shouldFetch = metadataMutex.withLock {
                when {
                    _metadataByFilename.value.containsKey(filename) -> false
                    filename in inFlightFetches -> false
                    else -> {
                        inFlightFetches += filename
                        true
                    }
                }
            }
            if (!shouldFetch) return@launch
            Log.d(TAG, "Fetching TMDB metadata for: $filename")
            val result = metadataRepository.resolveMetadata(filename)
            Log.d(TAG, "TMDB result for '$filename': posterUrl=${result.getOrNull()?.posterUrl ?: "NULL"}")
            metadataMutex.withLock {
                // TMDB injoignable : rien n'est retenu, la fiche sera redemandée au prochain affichage de la carte.
                result.onSuccess { metadata -> _metadataByFilename.update { it + (filename to metadata) } }
                inFlightFetches -= filename
            }
        }
    }

    fun deleteFromContinueWatching(fileLink: String) {
        viewModelScope.launch { watchHistoryRepository.delete(fileLink) }
    }

    /**
     * Charge la progression de visionnage pour un torrent : itère sur TOUS les links
     * (séries multi-épisodes) et stocke la progression MAX par torrent.id. Les vidéos terminées ne comptent pas :
     * un épisode vu à 100 % cacherait celui qui est en cours.
     */
    fun requestWatchProgress(torrentId: String, links: List<String>) {
        if (links.isEmpty()) return
        viewModelScope.launch {
            val progress = links
                .mapNotNull { watchHistoryRepository.get(it) }
                .filterNot { it.isFinished }
                .maxOfOrNull { it.progressPercent } ?: 0
            _watchProgress.update { if (progress > 0) it + (torrentId to progress) else it - torrentId }
        }
    }

    private val _detailState = MutableStateFlow<TorrentDetailUiState>(TorrentDetailUiState.Loading)
    val detailState: StateFlow<TorrentDetailUiState> = _detailState.asStateFlow()

    val detailMetadata: StateFlow<MediaMetadata?> = combine(
        _detailState,
        _metadataByFilename
    ) { state, map ->
        (state as? TorrentDetailUiState.Success)?.let { map[it.torrent.filename] }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _detailWatchHistory = MutableStateFlow<Map<String, WatchHistory?>>(emptyMap())
    val detailWatchHistory: StateFlow<Map<String, WatchHistory?>> = _detailWatchHistory.asStateFlow()

    fun loadTorrentDetail(id: String) {
        viewModelScope.launch {
            _detailState.value = TorrentDetailUiState.Loading
            _detailWatchHistory.value = emptyMap()
            getTorrentInfo(id).fold(
                onSuccess = { torrent ->
                    // L'historique d'abord : sinon le bouton affiche « Lire » avant de devenir « Reprendre ».
                    _detailWatchHistory.value = torrent.videos.associate { it.link to watchHistoryRepository.get(it.link) }
                    _detailState.value = TorrentDetailUiState.Success(torrent)
                    requestMetadata(torrent.filename)
                },
                onFailure = { _detailState.value = TorrentDetailUiState.Error(it.toUserMessage()) }
            )
        }
    }

    /** « Recommencer » : oublie la position de [fileLink], puis lance la lecture avec [play]. */
    fun restart(fileLink: String, play: () -> Unit) {
        viewModelScope.launch {
            watchHistoryRepository.delete(fileLink)
            play()
        }
    }
}
