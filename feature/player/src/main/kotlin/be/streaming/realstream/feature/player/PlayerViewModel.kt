package be.streaming.realstream.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.model.toPlaybackUserMessage
import be.streaming.realstream.core.domain.model.toUserMessage
import be.streaming.realstream.core.domain.usecase.DeleteWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
import be.streaming.realstream.core.domain.usecase.GetWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.SaveWatchProgressUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val getStreamUrl: GetStreamUrlUseCase,
    private val getWatchProgress: GetWatchProgressUseCase,
    private val saveWatchProgress: SaveWatchProgressUseCase,
    private val deleteWatchProgress: DeleteWatchProgressUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow<PlayerUiState>(PlayerUiState.Idle)
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _streamUrl = MutableStateFlow<String?>(null)
    val streamUrl: StateFlow<String?> = _streamUrl.asStateFlow()

    private var currentTorrentLink: String? = null

    fun loadStream(torrentLink: String, title: String) {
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
     * Vidéo terminée (event STATE_ENDED de ExoPlayer) → purge l'entrée pour
     * ne pas proposer de reprise au prochain lancement.
     */
    fun onPlaybackEnded() {
        currentTorrentLink?.let { link ->
            viewModelScope.launch { deleteWatchProgress(link) }
        }
        _uiState.value = PlayerUiState.Ended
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
}
