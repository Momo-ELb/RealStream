package be.streaming.realstream.feature.torrents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.library.NextVideo
import be.streaming.realstream.core.domain.library.nextToWatch
import be.streaming.realstream.core.domain.library.normalized
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.UserMessage
import be.streaming.realstream.core.domain.model.toUserMessage
import be.streaming.realstream.core.domain.repository.FavoriteRepository
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import be.streaming.realstream.core.domain.usecase.DeleteTitleUseCase
import be.streaming.realstream.core.domain.usecase.GetLibraryUseCase
import be.streaming.realstream.core.domain.usecase.GetVideosUseCase
import be.streaming.realstream.core.domain.usecase.SetWatchedUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** En dessous, revenir sur la bibliothèque ne la redemande pas. */
private const val STILL_FRESH_MS = 60_000L
private const val UPDATE_EVERY_MS = 10 * 60_000L

/** Pendant qu'un fichier arrive, son avancement est affiché. */
private const val UPDATE_EVERY_WHILE_ARRIVING_MS = 30_000L

sealed interface LibraryUiState {
    data object Loading : LibraryUiState

    /** Le compte ne contient aucune vidéo. */
    data object Empty : LibraryUiState

    /** Rien à montrer, et la liste n'a pas pu être reçue. */
    data class Failed(val message: UserMessage) : LibraryUiState

    /** @property outdated pourquoi la dernière mise à jour a échoué : ce qui est affiché date d'une visite précédente */
    data class Ready(val library: Library, val outdated: UserMessage?) : LibraryUiState
}

/** Tout ce que l'utilisateur possède : accueil, films, séries, favoris et recherche. */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    getLibrary: GetLibraryUseCase,
    private val getVideos: GetVideosUseCase,
    private val torrents: TorrentRepository,
    private val history: WatchHistoryRepository,
    private val setWatchedUseCase: SetWatchedUseCase,
    private val favorites: FavoriteRepository,
    deleteTitle: DeleteTitleUseCase,
    metadataRepository: MetadataRepository,
    preferences: PlayerPreferenceRepository
) : ViewModel() {

    private sealed interface Update {
        data object Running : Update
        data object Done : Update
        data class Failed(val message: UserMessage) : Update
    }

    private val update = MutableStateFlow<Update>(Update.Running)
    private var updating: Job? = null
    private var updatedAt = 0L

    private val sort = MutableStateFlow(LibrarySort.RECENT)
    private val titles = getLibrary()

    val state: StateFlow<LibraryUiState> =
        combine(titles, history.observeAll(), favorites.observeFavorites(), sort, update) { titles, history, favorites, sort, update ->
            when {
                titles.isNotEmpty() -> LibraryUiState.Ready(libraryOf(titles, history, favorites, sort), (update as? Update.Failed)?.message)
                update is Update.Failed -> LibraryUiState.Failed(update.message)
                update is Update.Done -> LibraryUiState.Empty
                else -> LibraryUiState.Loading
            }
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState.Loading)

    private val loader = MetadataLoader(viewModelScope, metadataRepository, preferences)

    /** Fiches TMDB, par nom de fichier. */
    val metadata: StateFlow<Map<String, MediaMetadata>> = loader.found

    fun requestMetadata(title: LibraryTitle) = loader.request(title.filename)

    /** Rend la main quand TMDB a répondu pour tous : c'est lui qui donne les genres. */
    suspend fun requestAllMetadata(titles: List<LibraryTitle>) = loader.requestAll(titles.map { it.filename })

    internal val deleter = TitleDeleter(viewModelScope, deleteTitle)

    fun setSort(choice: LibrarySort) {
        sort.value = choice
    }

    /** Redemande la liste à Real-Debrid ; sans effet si c'est déjà en cours. */
    fun update() {
        if (updating?.isActive == true) return
        updating = viewModelScope.launch {
            update.value = Update.Running
            update.value = torrents.refresh().fold({ Update.Done }, { Update.Failed(it.toUserMessage()) })
            updatedAt = System.currentTimeMillis()
        }
    }

    /** Comme [update], mais ne rend la main qu'une fois la réponse reçue. */
    suspend fun updateAndWait() {
        update()
        updating?.join()
    }

    /** À appeler tant que la bibliothèque est visible : un film ajouté depuis le téléphone apparaît tout seul. */
    suspend fun keepUpToDate() {
        if (System.currentTimeMillis() - updatedAt !in 0 until STILL_FRESH_MS) update()
        while (true) {
            val arriving = (state.value as? LibraryUiState.Ready)?.library?.isSomethingArriving == true
            delay(if (arriving) UPDATE_EVERY_WHILE_ARRIVING_MS else UPDATE_EVERY_MS)
            update()
        }
    }

    fun toggleFavorite(title: LibraryTitle) {
        val library = (state.value as? LibraryUiState.Ready)?.library ?: return
        viewModelScope.launch {
            val rows = library.favoriteRows[title.key]
            if (rows != null) favorites.remove(rows) else favorites.add(title.torrents.first().id, title.filename)
        }
    }

    /** Oublie où en est la vidéo : elle quitte « Reprendre » et repart du début. */
    suspend fun forgetPosition(started: StartedTitle) = history.delete(started.history.fileLink)

    /** Marque toutes les vidéos de [title] comme vues, ou comme jamais ouvertes. */
    suspend fun setWatched(title: LibraryTitle, watched: Boolean): Result<Unit> = getVideos(title).map { setWatchedUseCase(it, watched) }

    /** Ce que « Lire » lance pour un titre qui n'est pas en cours ; null si le titre ne contient aucune vidéo. */
    suspend fun nextVideo(title: LibraryTitle): Result<NextVideo?> =
        getVideos(title).map { videos ->
            val positions = videos.mapNotNull { history.get(it.link) }.associateBy { it.fileLink }
            videos.nextToWatch(positions::get)
        }

    // ── Recherche ─────────────────────────────────────────────────────────────────────────────────

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    fun search(query: String) {
        _query.value = query
    }

    /** Titres qui contiennent les mots cherchés, ou tous si rien n'est cherché. Nul tant que la bibliothèque n'est pas lue. */
    val results: StateFlow<List<LibraryTitle>?> = combine(titles, _query, loader.found) { titles, query, metadata ->
        titles.matching(query.normalized()) { metadata[it.filename]?.title }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
