package be.streaming.realstream.core.domain.usecase

import androidx.paging.PagingData
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.repository.TorrentRepository
import kotlinx.coroutines.flow.Flow

class GetTorrentsUseCase(private val repository: TorrentRepository) {
    operator fun invoke(): Flow<PagingData<Torrent>> = repository.getTorrents()
}
