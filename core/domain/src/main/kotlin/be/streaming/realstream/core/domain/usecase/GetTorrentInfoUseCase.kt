package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.repository.TorrentRepository

class GetTorrentInfoUseCase(private val repository: TorrentRepository) {
    suspend operator fun invoke(id: String): Result<Torrent> = repository.getTorrentInfo(id)
}
