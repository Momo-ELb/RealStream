package be.streaming.realstream.core.data.repository

import be.streaming.realstream.core.data.local.dao.WatchHistoryDao
import be.streaming.realstream.core.data.local.entity.WatchHistoryEntity
import be.streaming.realstream.core.data.tv.WatchNextManager
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WatchHistoryRepositoryImpl @Inject constructor(
    private val dao: WatchHistoryDao,
    private val watchNext: WatchNextManager
) : WatchHistoryRepository {

    override suspend fun get(fileLink: String): WatchHistory? =
        dao.getByLink(fileLink)?.toDomain()

    override suspend fun save(entry: WatchHistory) {
        dao.upsert(entry.toEntity())
        watchNext.upsert(entry)
    }

    override suspend fun delete(fileLink: String) {
        dao.deleteByLink(fileLink)
        watchNext.remove(fileLink)
    }

    override suspend fun getRecentInProgress(): List<WatchHistory> =
        dao.getRecentInProgress().map { it.toDomain() }
}

private fun WatchHistoryEntity.toDomain() = WatchHistory(
    fileLink = fileLink,
    torrentId = torrentId,
    filename = filename,
    positionMs = positionMs,
    durationMs = durationMs,
    watchedAt = watchedAt
)

private fun WatchHistory.toEntity() = WatchHistoryEntity(
    fileLink = fileLink,
    torrentId = torrentId,
    filename = filename,
    positionMs = positionMs,
    durationMs = durationMs,
    watchedAt = watchedAt
)
