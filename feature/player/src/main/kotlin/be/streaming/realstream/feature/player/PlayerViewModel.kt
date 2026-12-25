package be.streaming.realstream.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.model.toUserMessage
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.usecase.DeleteWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
import be.streaming.realstream.core.domain.usecase.GetTorrentInfoUseCase
import be.streaming.realstream.core.domain.usecase.GetWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.SaveWatchProgressUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val getStreamUrl: GetStreamUrlUseCase,
    private val getWatchProgress: GetWatchProgressUseCase,
    private val saveWatchProgress: SaveWatchProgressUseCase,
    private val deleteWatchProgress: DeleteWatchProgressUseCase,
    private val getTorrentInfo: GetTorrentInfoUseCase,
    private val playerPrefs: PlayerPreferenceRepository
) : ViewModel() {

    val preferredSubtitleLanguage: StateFlow<String?> = playerPrefs.getSubtitleLanguage()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun saveSubtitleLanguage(lang: String?) {
        viewModelScope.launch { playerPrefs.setSubtitleLanguage(lang) }
    }

    private val _uiState = MutableStateFlow<PlayerUiState>(PlayerUiState.Idle)
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _streamUrl = MutableStateFlow<String?>(null)
    val streamUrl: StateFlow<String?> = _streamUrl.asStateFlow()

    /** Vidéo dont le flux est prêt : tant qu'une autre se charge, aucune position n'est enregistrée. */
    private var playing: Playing? = null
    private var requestedLink = ""
    private var torrentId = ""

    private data class Playing(val link: String, val filename: String)

    // Episode navigation state
    private val _episodeLinks = MutableStateFlow<List<String>>(emptyList())
    private val _episodeTitles = MutableStateFlow<List<String>>(emptyList())
    private val _currentEpisodeIndex = MutableStateFlow(-1)

    val hasPreviousEpisode: StateFlow<Boolean> = _currentEpisodeIndex
        .map { it > 0 }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val hasNextEpisode: StateFlow<Boolean> = combine(_currentEpisodeIndex, _episodeLinks) { idx, links ->
        idx in 0 until links.size - 1
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // Title StateFlow — updated on each episode change
    private val _currentTitle = MutableStateFlow("")
    val currentTitle: StateFlow<String> = _currentTitle.asStateFlow()

    fun loadStream(torrentLink: String, title: String) {
        requestedLink = torrentLink
        _currentTitle.value = title
        _streamUrl.value = null  // Reset so LaunchedEffect(streamUrl) re-fires on episode change
        playing = null
        viewModelScope.launch {
            _uiState.value = PlayerUiState.Loading(title)
            getStreamUrl(torrentLink).fold(
                onSuccess = { streamLink ->
                    val resumeMs = getWatchProgress(torrentLink)?.positionMs ?: 0L
                    playing = Playing(torrentLink, streamLink.filename)
                    _uiState.value = PlayerUiState.Ready(
                        title = streamLink.filename,
                        durationMs = 0L,
                        positionMs = resumeMs,
                        isPlaying = true,
                        showControls = false,
                        resumePositionMs = resumeMs
                    )
                    // En dernier : l'écran démarre dès qu'il reçoit l'adresse, et lit alors la position de reprise.
                    _streamUrl.value = streamLink.download
                },
                onFailure = {
                    _uiState.value = PlayerUiState.Error(
                        message = it.toUserMessage(),
                        canRetry = true
                    )
                }
            )
        }
    }

    /** Appelé toutes les 10 s par PlayerScreen, et une dernière fois quand on quitte le lecteur ou l'app. */
    fun onProgressTick(positionMs: Long, durationMs: Long) {
        val video = playing ?: return
        if (positionMs <= 0L || durationMs <= 0L) return
        viewModelScope.launch {
            // NonCancellable : au dernier appel, le ViewModel est détruit avant la fin de l'écriture en base.
            withContext(NonCancellable) {
                saveWatchProgress(
                    WatchHistory(
                        fileLink = video.link,
                        torrentId = torrentId,
                        filename = video.filename,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        watchedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    /**
     * Vidéo terminée (event STATE_ENDED de ExoPlayer) : elle est enregistrée comme vue.
     * Si un épisode suivant existe dans la liste, on avance automatiquement.
     * Sinon, on émet PlayerUiState.Ended pour revenir à l'écran précédent.
     */
    fun onPlaybackEnded(durationMs: Long) {
        onProgressTick(positionMs = durationMs, durationMs = durationMs)
        val current = _currentEpisodeIndex.value
        if (current >= 0 && current < _episodeLinks.value.lastIndex) {
            navigateToEpisode(current + 1)
        } else {
            _uiState.value = PlayerUiState.Ended
        }
    }

    /** @param errorCode code de `PlaybackException`, qui dit pourquoi ExoPlayer s'est arrêté */
    fun onPlaybackError(errorCode: Int) {
        _uiState.value = PlayerUiState.Error(playbackErrorMessage(errorCode), canRetry = true)
    }

    /** Relance la vidéo en erreur : l'épisode en cours, pas celui par lequel on est entré dans le lecteur. */
    fun retry() = loadStream(requestedLink, _currentTitle.value)

    /**
     * "Recommencer du début" : delete l'entrée et reset la position.
     * PlayerScreen observera resumePositionMs == 0L et seekTo(0).
     */
    fun restartFromBeginning() {
        playing?.let { viewModelScope.launch { deleteWatchProgress(it.link) } }
        val current = _uiState.value
        if (current is PlayerUiState.Ready) {
            _uiState.value = current.copy(positionMs = 0L, resumePositionMs = 0L)
        }
    }

    /**
     * Charge la liste d'épisodes du torrent et positionne l'index courant
     * sur le lien en cours de lecture.
     * Appelé depuis PlayerScreen au démarrage ou lors d'un changement de torrentId.
     */
    fun loadEpisodeContext(torrentId: String, currentLink: String) {
        this.torrentId = torrentId
        if (torrentId.isBlank()) return
        viewModelScope.launch {
            getTorrentInfo(torrentId).onSuccess { torrent ->
                val videos = torrent.videos
                _episodeLinks.value = videos.map { it.link }
                _episodeTitles.value = videos.map { it.file.name }
                _currentEpisodeIndex.value = videos.indexOfFirst { it.link == currentLink }
            }
        }
    }

    /**
     * Navigue vers l'épisode à l'index donné dans la liste chargée.
     */
    fun navigateToEpisode(index: Int) {
        val link = _episodeLinks.value.getOrNull(index) ?: return
        val title = _episodeTitles.value.getOrNull(index) ?: return
        _currentEpisodeIndex.value = index
        loadStream(link, title)
    }

    /** Raccourci pour naviguer à l'épisode précédent. */
    fun navigateToPreviousEpisode() {
        navigateToEpisode(_currentEpisodeIndex.value - 1)
    }

    /** Raccourci pour naviguer à l'épisode suivant. */
    fun navigateToNextEpisode() {
        navigateToEpisode(_currentEpisodeIndex.value + 1)
    }
}
