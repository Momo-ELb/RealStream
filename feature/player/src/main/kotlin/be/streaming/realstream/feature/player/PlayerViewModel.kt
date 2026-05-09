package be.streaming.realstream.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.model.TorrentFile
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.model.toPlaybackUserMessage
import be.streaming.realstream.core.domain.model.toUserMessage
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.usecase.DeleteWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
import be.streaming.realstream.core.domain.usecase.GetTorrentInfoUseCase
import be.streaming.realstream.core.domain.usecase.GetWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.SaveWatchProgressUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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

    private var currentTorrentLink: String? = null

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
        _currentTitle.value = title
        _streamUrl.value = null  // Reset so LaunchedEffect(streamUrl) re-fires on episode change
        viewModelScope.launch {
            _uiState.value = PlayerUiState.Loading(title)
            currentTorrentLink = torrentLink
            getStreamUrl(torrentLink).fold(
                onSuccess = { streamLink ->
                    _streamUrl.value = streamLink.download
                    val resumeMs = getWatchProgress(torrentLink)?.positionMs ?: 0L
                    _uiState.value = PlayerUiState.Ready(
                        title = streamLink.filename,
                        durationMs = 0L,
                        positionMs = resumeMs,
                        isPlaying = true,
                        showControls = false,
                        resumePositionMs = resumeMs
                    )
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

    /**
     * Appelé périodiquement par PlayerScreen avec la position courante.
     * Délègue au UseCase qui décide save vs delete (selon seuil 95%).
     */
    fun onProgressTick(positionMs: Long, durationMs: Long, filename: String, torrentId: String) {
        val link = currentTorrentLink ?: return
        if (positionMs <= 0L || durationMs <= 0L) return
        viewModelScope.launch {
            saveWatchProgress(
                WatchHistory(
                    fileLink = link,
                    torrentId = torrentId,
                    filename = filename,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    watchedAt = System.currentTimeMillis()
                )
            )
        }
    }

    /**
     * Vidéo terminée (event STATE_ENDED de ExoPlayer).
     * Si un épisode suivant existe dans la liste, on avance automatiquement.
     * Sinon, on émet PlayerUiState.Ended pour revenir à l'écran précédent.
     */
    fun onPlaybackEnded() {
        currentTorrentLink?.let { link ->
            viewModelScope.launch { deleteWatchProgress(link) }
        }
        val nextIdx = _currentEpisodeIndex.value + 1
        if (nextIdx in _episodeLinks.value.indices) {
            navigateToEpisode(nextIdx)
        } else {
            _uiState.value = PlayerUiState.Ended
        }
    }

    fun onPlaybackError(message: String) {
        _uiState.value = PlayerUiState.Error(message.toPlaybackUserMessage(), canRetry = true)
    }

    fun retry(torrentLink: String, title: String) {
        loadStream(torrentLink, title)
    }

    /**
     * "Recommencer du début" : delete l'entrée et reset la position.
     * PlayerScreen observera resumePositionMs == 0L et seekTo(0).
     */
    fun restartFromBeginning() {
        currentTorrentLink?.let { link ->
            viewModelScope.launch { deleteWatchProgress(link) }
        }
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
        if (torrentId.isBlank()) return
        viewModelScope.launch {
            getTorrentInfo(torrentId).onSuccess { torrent ->
                val videoFiles = torrent.files
                    .filter { it.isVideo && it.selected }
                    .sortedBy { it.name }
                val links = videoFiles.map { torrent.links.getOrNull(it.id - 1) ?: "" }
                val titles = videoFiles.map { it.name }
                _episodeLinks.value = links
                _episodeTitles.value = titles
                _currentEpisodeIndex.value = links.indexOf(currentLink).takeIf { it >= 0 } ?: 0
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
