package be.streaming.realstream

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    authRepository: AuthRepository,
    playerPreferenceRepository: PlayerPreferenceRepository,
    private val getStreamUrl: GetStreamUrlUseCase
) : ViewModel() {

    val isAuthenticated = authRepository.isAuthenticated()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = authRepository.hasToken()
        )

    val preferredPlayer = playerPreferenceRepository.getPreferredPlayer()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = PreferredPlayer.EXOPLAYER
        )

    suspend fun resolveStreamUrl(link: String): String? =
        getStreamUrl(link).getOrNull()?.download
}
