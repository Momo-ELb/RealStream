package be.streaming.realstream.core.domain.repository

import androidx.paging.PagingData
import be.streaming.realstream.core.domain.model.Torrent
import kotlinx.coroutines.flow.Flow

interface TorrentRepository {
    fun getTorrents(): Flow<PagingData<Torrent>>
    suspend fun getTorrentInfo(id: String): Result<Torrent>
    suspend fun deleteTorrent(id: String): Result<Unit>
}
