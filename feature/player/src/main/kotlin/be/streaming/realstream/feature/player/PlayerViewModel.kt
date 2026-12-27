package be.streaming.realstream.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.library.Video
import be.streaming.realstream.core.domain.model.EpisodeMetadata
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.SubtitleStyle
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.model.toUserMessage
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.usecase.DeleteWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.GetLibraryUseCase
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
import be.streaming.realstream.core.domain.usecase.GetVideosUseCase
import be.streaming.realstream.core.domain.usecase.GetWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.SaveWatchProgressUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val getStreamUrl: GetStreamUrlUseCase,
    private val getWatchProgress: GetWatchProgressUseCase,
    private val saveWatchProgress: SaveWatchProgressUseCase,
    private val deleteWatchProgress: DeleteWatchProgressUseCase,
    private val getLibrary: GetLibraryUseCase,
    private val getVideos: GetVideosUseCase,
    private val metadataRepository: MetadataRepository,
    private val preferences: PlayerPreferenceRepository
) : ViewModel() {

    /** Une vidéo demandée ; [torrentId] permettra de la retrouver dans « Reprendre ». */
    private data class Request(val link: String, val torrentId: String, val name: String)

    /** Vidéo dont le flux est prêt : tant qu'une autre se charge, aucune position n'est enregistrée. */
    private data class Playing(val request: Request, val filename: String)

    /** Le film ou la série dont fait partie la vidéo. */
    private data class Surroundings(
        val title: LibraryTitle? = null,
        val videos: List<Video> = emptyList(),
        val metadata: MediaMetadata? = null,
        val episodes: Map<Int, List<EpisodeMetadata>> = emptyMap()
    ) {
        fun describe(video: Video?): EpisodeOrVideo? = if (video == null) null else {
            val season = video.season?.let(episodes::get).orEmpty()
            EpisodeOrVideo(video, season.find { episode -> episode.number == video.episode })
        }
    }

    private val request = MutableStateFlow<Request?>(null)
    private val surroundings = MutableStateFlow(Surroundings())
    private var playing: Playing? = null
    private var loading: Job? = null

    private val _uiState = MutableStateFlow<PlayerUiState>(PlayerUiState.Loading)
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    val nowPlaying: StateFlow<NowPlaying> = combine(request, surroundings) { request, around ->
        val index = around.videos.indexOfFirst { it.link == request?.link }
        NowPlaying(
            name = around.metadata?.title ?: around.title?.name ?: request?.name.orEmpty(),
            metadata = around.metadata,
            video = around.describe(around.videos.getOrNull(index)),
            previous = around.describe(around.videos.getOrNull(index - 1)),
            next = around.describe(if (index < 0) null else around.videos.getOrNull(index + 1))
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, NowPlaying(""))

    val preferredSubtitleLanguage: StateFlow<String?> = preferences.getSubtitleLanguage()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun saveSubtitleLanguage(language: String?) {
        viewModelScope.launch { preferences.setSubtitleLanguage(language) }
    }

    val subtitleStyle: StateFlow<SubtitleStyle> = preferences.getSubtitleStyle()
        .stateIn(viewModelScope, SharingStarted.Eagerly, SubtitleStyle())

    fun saveSubtitleStyle(style: SubtitleStyle) {
        viewModelScope.launch { preferences.setSubtitleStyle(style) }
    }

    private val _subtitleDelayMs = MutableStateFlow(0L)

    /** Décalage des sous-titres de cette vidéo ; il est retenu avec sa position. */
    val subtitleDelayMs: StateFlow<Long> = _subtitleDelayMs.asStateFlow()

    fun delaySubtitles(ms: Long) {
        _subtitleDelayMs.value = ms
    }

    /** Vrai si le téléviseur doit suivre la cadence du film. */
    val matchesFrameRate: Flow<Boolean> = preferences.matchesFrameRate()

    /** Ouvre la vidéo demandée ; sans effet si c'est déjà fait. */
    fun open(link: String, name: String, torrentId: String) {
        if (request.value != null) return
        load(Request(link, torrentId, name))
        if (torrentId.isNotBlank()) viewModelScope.launch { findSurroundings(torrentId) }
    }

    private suspend fun findSurroundings(torrentId: String) {
        val title = getLibrary.titleOf(torrentId).getOrNull() ?: return
        surroundings.update { it.copy(title = title) }
        viewModelScope.launch { metadataRepository.resolveMetadata(title.filename).onSuccess { found -> surroundings.update { it.copy(metadata = found) } } }
        getVideos(title).onSuccess { videos ->
            surroundings.update { it.copy(videos = videos) }
            describeEpisodes()
        }
    }

    /** Demande les noms des épisodes de la saison en cours, et de celle de l'épisode suivant. */
    private fun describeEpisodes() {
        val around = surroundings.value
        val title = around.title ?: return
        val index = around.videos.indexOfFirst { it.link == request.value?.link }
        if (index < 0) return
        val seasons = around.videos.drop(index).take(2).mapNotNull { it.season }.toSet() - around.episodes.keys
        seasons.forEach { season ->
            viewModelScope.launch {
                metadataRepository.resolveSeason(title.filename, season)
                    .onSuccess { found -> surroundings.update { it.copy(episodes = it.episodes + (season to found)) } }
            }
        }
    }

    private fun load(video: Request) {
        request.value = video
        playing = null
        loading?.cancel()
        _uiState.value = PlayerUiState.Loading
        loading = viewModelScope.launch {
            getStreamUrl(video.link).fold(
                onSuccess = { stream ->
                    val resumeAt = getWatchProgress(video.link)?.positionMs ?: 0L
                    _subtitleDelayMs.value = getWatchProgress.subtitleDelayOf(video.link)
                    playing = Playing(video, stream.filename)
                    _uiState.value = PlayerUiState.Ready(stream.download, resumeAt)
                },
                onFailure = { _uiState.value = PlayerUiState.Error(it.toUserMessage()) }
            )
        }
    }

    /** Relance la vidéo en erreur. */
    fun retry() {
        request.value?.let(::load)
    }

    fun playPrevious() = play(nowPlaying.value.previous)

    fun playNext() = play(nowPlaying.value.next)

    private fun play(target: EpisodeOrVideo?) {
        val video = target?.video ?: return
        load(Request(video.link, video.torrentId, nowPlaying.value.name))
        describeEpisodes()
    }

    /** Appelé toutes les 10 s pendant la lecture, et une dernière fois quand on quitte le lecteur ou l'app. */
    fun onProgress(positionMs: Long, durationMs: Long) {
        val video = playing ?: return
        if (positionMs <= 0L || durationMs <= 0L) return
        viewModelScope.launch {
            // NonCancellable : au dernier appel, le ViewModel est détruit avant la fin de l'écriture en base.
            withContext(NonCancellable) {
                saveWatchProgress(
                    WatchHistory(
                        fileLink = video.request.link,
                        torrentId = video.request.torrentId,
                        filename = video.filename,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        watchedAt = System.currentTimeMillis(),
                        subtitleDelayMs = subtitleDelayMs.value
                    )
                )
            }
        }
    }

    /** Vidéo lue jusqu'au bout : elle est vue, et la suivante est proposée s'il y en a une. */
    fun onPlaybackEnded(durationMs: Long) {
        onProgress(positionMs = durationMs, durationMs = durationMs)
        playing = null
        _uiState.value = if (nowPlaying.value.next != null) PlayerUiState.UpNext else PlayerUiState.Ended
    }

    /** @param errorCode code de `PlaybackException`, qui dit pourquoi la lecture s'est arrêtée */
    fun onPlaybackError(errorCode: Int) {
        _uiState.value = PlayerUiState.Error(playbackErrorMessage(errorCode))
    }

    /** « Recommencer » : la position enregistrée est oubliée, l'écran ramène la vidéo au début. */
    fun restart() {
        val video = playing ?: return
        viewModelScope.launch { deleteWatchProgress(video.request.link) }
    }
}
