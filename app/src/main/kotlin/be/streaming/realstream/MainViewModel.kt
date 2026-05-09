package be.streaming.realstream

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    authRepository: AuthRepository,
    private val playerPreferenceRepository: PlayerPreferenceRepository,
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

    private val _termsAccepted = MutableStateFlow(playerPreferenceRepository.hasAcceptedTerms())
    val termsAccepted = _termsAccepted.asStateFlow()

    fun acceptTerms() {
        viewModelScope.launch {
            playerPreferenceRepository.setTermsAccepted()
            _termsAccepted.value = true
        }
    }

    suspend fun resolveStreamUrl(link: String): String? =
        getStreamUrl(link).getOrNull()?.download
}
