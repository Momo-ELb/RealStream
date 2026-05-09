package be.streaming.realstream.core.domain.repository

import androidx.paging.PagingData
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentSort
import kotlinx.coroutines.flow.Flow

interface TorrentRepository {
    fun getTorrents(sort: TorrentSort = TorrentSort.DATE_DESC): Flow<PagingData<Torrent>>
    suspend fun getTorrentInfo(id: String): Result<Torrent>
    suspend fun deleteTorrent(id: String): Result<Unit>
    suspend fun getUserInfo(): Result<Triple<String, String, String>>
    suspend fun checkDownloads(): Result<Int>
}
