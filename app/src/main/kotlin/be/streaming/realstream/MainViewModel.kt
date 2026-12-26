package be.streaming.realstream

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.repository.UpdateRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Vidéo demandée depuis l'accueil du téléviseur, et le lecteur choisi dans les réglages. */
data class PlayRequest(val video: WatchHistory, val player: PreferredPlayer)

@HiltViewModel
class MainViewModel @Inject constructor(
    authRepository: AuthRepository,
    private val playerPreferenceRepository: PlayerPreferenceRepository,
    private val getStreamUrl: GetStreamUrlUseCase,
    private val watchHistoryRepository: WatchHistoryRepository,
    private val updates: UpdateRepository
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

    /** Version de RealStream à installer ; null s'il n'y en a pas. */
    val update = updates.available

    /** Pas avant l'accord de l'utilisateur : ce sont les conditions qui annoncent que GitHub est consulté. */
    fun checkForUpdate() {
        if (termsAccepted.value) viewModelScope.launch { updates.check() }
    }

    private val _playRequest = MutableStateFlow<PlayRequest?>(null)

    /** Demande en attente, jusqu'à ce que [onPlayRequestHandled] signale que la vidéo est ouverte. */
    val playRequest = _playRequest.asStateFlow()

    /** L'activité est ouverte aux autres apps : seule une vidéo déjà commencée ici est acceptée. */
    fun requestPlayback(link: String) {
        viewModelScope.launch {
            _playRequest.value = watchHistoryRepository.get(link)?.let { video ->
                // Au lancement, [preferredPlayer] n'est pas encore lu : la vidéo s'ouvrirait dans le mauvais lecteur.
                PlayRequest(video, playerPreferenceRepository.getPreferredPlayer().first())
            }
        }
    }

    fun onPlayRequestHandled() {
        _playRequest.value = null
    }

    suspend fun resolveStreamUrl(link: String): String? =
        getStreamUrl(link).getOrNull()?.download
}
