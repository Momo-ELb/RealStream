package be.streaming.realstream.feature.torrents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.library.NextVideo
import be.streaming.realstream.core.domain.library.Video
import be.streaming.realstream.core.domain.library.nextToWatch
import be.streaming.realstream.core.domain.library.showKeyOf
import be.streaming.realstream.core.domain.model.EpisodeMetadata
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.UserMessage
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.model.toUserMessage
import be.streaming.realstream.core.domain.repository.FavoriteRepository
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import be.streaming.realstream.core.domain.usecase.DeleteTitleUseCase
import be.streaming.realstream.core.domain.usecase.GetLibraryUseCase
import be.streaming.realstream.core.domain.usecase.GetVideosUseCase
import be.streaming.realstream.core.domain.usecase.SetWatchedUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface DetailUiState {
    data object Loading : DetailUiState
    data class Failed(val message: UserMessage) : DetailUiState

    /**
     * @property videos dans l'ordre où on les regarde
     * @property history par lien, ce qui a déjà été ouvert
     * @property favoriteRows torrents par lesquels le titre est favori ; vide s'il ne l'est pas
     */
    data class Ready(
        val title: LibraryTitle,
        val videos: List<Video>,
        val history: Map<String, WatchHistory>,
        val favoriteRows: List<String>
    ) : DetailUiState {
        /** Null si le titre ne contient aucune vidéo. */
        val next: NextVideo? = videos.nextToWatch(history::get)

        /** Où l'on en est en sortant du lecteur : la dernière vidéo ouverte, ou la suivante si on l'a vue jusqu'au bout. */
        val afterPlaying: Video? = videos.filter { it.link in history }.maxByOrNull { history.getValue(it.link).watchedAt }?.let { last ->
            if (history.getValue(last.link).isFinished) videos.getOrNull(videos.indexOf(last) + 1) ?: last else last
        }
        val isFavorite: Boolean get() = favoriteRows.isNotEmpty()
    }
}

/** La fiche d'un titre. Elle suit la base : au retour du lecteur, elle est déjà à jour. */
@HiltViewModel
class DetailViewModel @Inject constructor(
    private val getLibrary: GetLibraryUseCase,
    private val getVideos: GetVideosUseCase,
    private val metadataRepository: MetadataRepository,
    private val history: WatchHistoryRepository,
    private val setWatchedUseCase: SetWatchedUseCase,
    private val favorites: FavoriteRepository,
    deleteTitle: DeleteTitleUseCase
) : ViewModel() {

    internal val deleter = TitleDeleter(viewModelScope, deleteTitle)

    private sealed interface Content {
        data object Loading : Content
        data class Failed(val message: UserMessage) : Content
        data class Loaded(val title: LibraryTitle, val videos: List<Video>) : Content
    }

    private val content = MutableStateFlow<Content>(Content.Loading)

    val state: StateFlow<DetailUiState> = combine(content, history.observeAll(), favorites.observeFavorites()) { content, history, favorites ->
        when (content) {
            is Content.Loading -> DetailUiState.Loading
            is Content.Failed -> DetailUiState.Failed(content.message)
            is Content.Loaded -> {
                val ids = content.title.torrents.map { it.id }.toSet()
                DetailUiState.Ready(
                    title = content.title,
                    videos = content.videos,
                    history = history.associateBy { it.fileLink },
                    favoriteRows = favorites.filter { it.torrentId in ids || showKeyOf(it.filename) == content.title.key }.map { it.torrentId }
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState.Loading)

    private val _metadata = MutableStateFlow<MediaMetadata?>(null)
    val metadata: StateFlow<MediaMetadata?> = _metadata.asStateFlow()

    private val _episodes = MutableStateFlow<Map<Int, List<EpisodeMetadata>>>(emptyMap())

    /** Ce que TMDB dit des épisodes, par saison demandée. */
    val episodes: StateFlow<Map<Int, List<EpisodeMetadata>>> = _episodes.asStateFlow()

    private var shown: String? = null

    /** Ouvre le titre qui contient [torrentId] ; sans effet s'il est déjà affiché. */
    fun open(torrentId: String) {
        if (shown == torrentId) return
        shown = torrentId
        load(torrentId)
    }

    fun retry() {
        shown?.let(::load)
    }

    private fun load(torrentId: String) {
        content.value = Content.Loading
        viewModelScope.launch {
            val title = getLibrary.titleOf(torrentId).getOrElse {
                content.value = Content.Failed(it.toUserMessage())
                return@launch
            }
            launch { metadataRepository.resolveMetadata(title.filename).onSuccess { _metadata.value = it } }
            content.value = getVideos(title).fold({ Content.Loaded(title, it) }, { Content.Failed(it.toUserMessage()) })
        }
    }

    /** Demande les noms, résumés et images des épisodes de [season]. */
    fun requestSeason(season: Int) {
        val title = (state.value as? DetailUiState.Ready)?.title ?: return
        if (season in _episodes.value) return
        _episodes.update { it + (season to emptyList()) }
        viewModelScope.launch {
            metadataRepository.resolveSeason(title.filename, season).fold(
                onSuccess = { found -> _episodes.update { it + (season to found) } },
                onFailure = { _episodes.update { it - season } } // redemandée au prochain passage sur la saison
            )
        }
    }

    fun toggleFavorite() {
        val ready = state.value as? DetailUiState.Ready ?: return
        viewModelScope.launch {
            if (ready.isFavorite) favorites.remove(ready.favoriteRows) else favorites.add(ready.title.torrents.first().id, ready.title.filename)
        }
    }

    /** « Recommencer » : la lecture ne reprendra pas où on s'était arrêté. */
    suspend fun forgetPosition(video: Video) = history.delete(video.link)

    /** Comme [forgetPosition], depuis un menu qui se referme entre-temps. */
    fun forget(video: Video, then: () -> Unit) {
        viewModelScope.launch {
            forgetPosition(video)
            then()
        }
    }

    fun setWatched(videos: List<Video>, watched: Boolean) {
        viewModelScope.launch { setWatchedUseCase(videos, watched) }
    }
}
