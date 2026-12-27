package be.streaming.realstream.feature.torrents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.streaming.realstream.core.domain.model.AppUpdate
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.core.domain.model.User
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.repository.StreamRepository
import be.streaming.realstream.core.domain.repository.UpdateRepository
import be.streaming.realstream.core.domain.usecase.LogoutUseCase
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
    private val logoutUseCase: LogoutUseCase,
    private val streamRepository: StreamRepository,
    private val preferences: PlayerPreferenceRepository,
    updates: UpdateRepository
) : ViewModel() {

    sealed interface Account {
        /** La déconnexion est demandée, ou faite. */
        val isLeaving: Boolean get() = this is LoggingOut || this is LoggedOut

        data object Loading : Account

        /** @property user null si Real-Debrid n'a pas répondu */
        data class Loaded(val user: User?) : Account
        data object LoggingOut : Account
        data object LoggedOut : Account
    }

    private val _account = MutableStateFlow<Account>(Account.Loading)
    val account: StateFlow<Account> = _account.asStateFlow()

    private val _languageChanged = Channel<Unit>(Channel.BUFFERED)

    /** L'activité doit être recréée pour relire ses textes. */
    val languageChanged = _languageChanged.receiveAsFlow()

    val preferredPlayer: StateFlow<PreferredPlayer> = preferences.getPreferredPlayer()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PreferredPlayer.EXOPLAYER)

    /** Le téléviseur suit-il la cadence du film ? */
    val matchesFrameRate: StateFlow<Boolean> = preferences.matchesFrameRate()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val language: StateFlow<String> = preferences.getLanguage()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppLanguages.SYSTEM)

    val canUpdate: Boolean = updates.isSupported

    /** Version à installer ; null s'il n'y en a pas. */
    val update: StateFlow<AppUpdate?> = updates.available

    init {
        viewModelScope.launch { _account.value = Account.Loaded(streamRepository.getUser().getOrNull()) }
    }

    fun setPreferredPlayer(player: PreferredPlayer) {
        viewModelScope.launch { preferences.setPreferredPlayer(player) }
    }

    fun setMatchesFrameRate(matches: Boolean) {
        viewModelScope.launch { preferences.setMatchesFrameRate(matches) }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch {
            preferences.setLanguage(code)
            _languageChanged.send(Unit)
        }
    }

    fun logout() {
        viewModelScope.launch {
            _account.value = Account.LoggingOut
            logoutUseCase()
            _account.value = Account.LoggedOut
        }
    }
}
