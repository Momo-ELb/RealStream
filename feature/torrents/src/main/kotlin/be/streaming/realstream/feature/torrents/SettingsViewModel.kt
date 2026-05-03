package be.streaming.realstream.feature.torrents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.model.User
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.StreamRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val streamRepository: StreamRepository
) : ViewModel() {

    sealed class UiState {
        object Loading : UiState()
        data class Loaded(val user: User?) : UiState()
        object LoggingOut : UiState()
        object LoggedOut : UiState()
    }

    private val _uiState = MutableStateFlow<UiState>(UiState.Loading)
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            streamRepository.getUser().fold(
                onSuccess = { _uiState.value = UiState.Loaded(it) },
                onFailure = { _uiState.value = UiState.Loaded(null) }
            )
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
