package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.WatchHistory

interface WatchHistoryRepository {
    suspend fun get(fileLink: String): WatchHistory?
    suspend fun save(entry: WatchHistory)
    suspend fun delete(fileLink: String)
    suspend fun getRecentInProgress(): List<WatchHistory>
}
