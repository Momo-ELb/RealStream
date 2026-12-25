package be.streaming.realstream.feature.torrents

import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.UserMessage

sealed class TorrentsUiState {
    object Loading : TorrentsUiState()
    data class Success(val torrents: List<Torrent>) : TorrentsUiState()
    data class Error(val message: UserMessage) : TorrentsUiState()
    object Empty : TorrentsUiState()
}

sealed class TorrentDetailUiState {
    object Loading : TorrentDetailUiState()
    data class Success(val torrent: Torrent) : TorrentDetailUiState()
    data class Error(val message: UserMessage) : TorrentDetailUiState()
}
