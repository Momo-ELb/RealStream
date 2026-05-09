package be.streaming.realstream.feature.torrents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.core.domain.model.User
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.repository.StreamRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val streamRepository: StreamRepository,
    private val playerPreferenceRepository: PlayerPreferenceRepository
) : ViewModel() {

    sealed class UiState {
        object Loading : UiState()
        data class Loaded(val user: User?) : UiState()
        object LoggingOut : UiState()
        object LoggedOut : UiState()
    }

    sealed class Event {
        object RestartRequired : Event()
    }

    private val _uiState = MutableStateFlow<UiState>(UiState.Loading)
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _events = Channel<Event>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val preferredPlayer: StateFlow<PreferredPlayer> = playerPreferenceRepository
        .getPreferredPlayer()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PreferredPlayer.EXOPLAYER)

    val language: StateFlow<String> = playerPreferenceRepository
        .getLanguage()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "system")

    init {
        viewModelScope.launch {
            streamRepository.getUser().fold(
                onSuccess = { _uiState.value = UiState.Loaded(it) },
                onFailure = { _uiState.value = UiState.Loaded(null) }
            )
        }
    }

    fun setPreferredPlayer(player: PreferredPlayer) {
        viewModelScope.launch { playerPreferenceRepository.setPreferredPlayer(player) }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch {
            playerPreferenceRepository.setLanguage(code)
            _events.send(Event.RestartRequired)
        }
    }

    fun logout() {
        viewModelScope.launch {
            _uiState.value = UiState.LoggingOut
            authRepository.logout()
            _uiState.value = UiState.LoggedOut
        }
    }
}
