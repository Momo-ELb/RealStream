package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.WatchHistory
import kotlinx.coroutines.flow.Flow

interface WatchHistoryRepository {
    suspend fun get(fileLink: String): WatchHistory?
    suspend fun save(entry: WatchHistory)
    suspend fun delete(fileLink: String)

    /** Vidéos commencées et pas terminées, la plus récente d'abord ; émet à chaque changement. */
    fun observeRecentInProgress(): Flow<List<WatchHistory>>
}
