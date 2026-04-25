package be.streaming.realstream.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val getStreamUrl: GetStreamUrlUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow<PlayerUiState>(PlayerUiState.Idle)
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _streamUrl = MutableStateFlow<String?>(null)
    val streamUrl: StateFlow<String?> = _streamUrl.asStateFlow()

    fun loadStream(torrentLink: String, title: String) {
        viewModelScope.launch {
            _uiState.value = PlayerUiState.Loading(title)
            getStreamUrl(torrentLink).fold(
                onSuccess = { streamLink ->
                    _streamUrl.value = streamLink.download
                    _uiState.value = PlayerUiState.Ready(
                        title = streamLink.filename,
                        durationMs = 0L,
                        positionMs = 0L,
                        isPlaying = true,
                        showControls = false
                    )
                },
                onFailure = {
                    _uiState.value = PlayerUiState.Error(
                        message = it.message ?: "Impossible de charger le stream",
                        canRetry = true
                    )
                }
            )
        }
    }

    fun onPlaybackEnded() {
        _uiState.value = PlayerUiState.Ended
    }

    fun onPlaybackError(message: String) {
        _uiState.value = PlayerUiState.Error(message, canRetry = true)
    }

    fun retry(torrentLink: String, title: String) {
        loadStream(torrentLink, title)
    }
}
