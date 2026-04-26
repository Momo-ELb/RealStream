package be.streaming.realstream.feature.torrents

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.cachedIn
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.domain.usecase.GetTorrentInfoUseCase
import be.streaming.realstream.core.domain.usecase.GetTorrentsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "TorrentsViewModel"

@HiltViewModel
class TorrentsViewModel @Inject constructor(
    getTorrents: GetTorrentsUseCase,
    private val getTorrentInfo: GetTorrentInfoUseCase,
    private val torrentRepository: TorrentRepository
) : ViewModel() {

    val torrentsPager = getTorrents().cachedIn(viewModelScope)

    private val _username = MutableStateFlow<String?>(null)
    val username: StateFlow<String?> = _username.asStateFlow()

    init {
        viewModelScope.launch {
            torrentRepository.getUserInfo().fold(
                onSuccess = { (username, email, type) ->
                    Log.d(TAG, "Compte connecté : $username ($email) — type=$type")
                    _username.value = username
                },
                onFailure = { Log.e(TAG, "getUser erreur: ${it.message}") }
            )
        }
        viewModelScope.launch {
            torrentRepository.checkDownloads().fold(
                onSuccess = { count -> Log.d(TAG, "Downloads disponibles : $count éléments") },
                onFailure = { Log.e(TAG, "checkDownloads erreur: ${it.message}") }
            )
        }
    }

    private val _detailState = MutableStateFlow<TorrentDetailUiState>(TorrentDetailUiState.Loading)
    val detailState: StateFlow<TorrentDetailUiState> = _detailState.asStateFlow()

    fun loadTorrentDetail(id: String) {
        viewModelScope.launch {
            _detailState.value = TorrentDetailUiState.Loading
            getTorrentInfo(id).fold(
                onSuccess = { _detailState.value = TorrentDetailUiState.Success(it) },
                onFailure = { _detailState.value = TorrentDetailUiState.Error(it.message ?: "Erreur") }
            )
        }
    }
}
