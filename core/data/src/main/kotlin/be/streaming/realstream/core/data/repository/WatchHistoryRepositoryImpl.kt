package be.streaming.realstream.core.data.repository

import be.streaming.realstream.core.data.local.dao.WatchHistoryDao
import be.streaming.realstream.core.data.local.entity.WatchHistoryEntity
import be.streaming.realstream.core.data.tv.WatchNextManager
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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
        // Terminée, une vidéo reste en base (« Vu », épisode suivant) mais n'est plus à reprendre depuis l'accueil TV.
        if (entry.isFinished) watchNext.remove(setOf(entry.fileLink)) else watchNext.upsert(entry)
    }

    override suspend fun delete(fileLink: String) {
        dao.deleteByLink(fileLink)
        watchNext.remove(setOf(fileLink))
    }

    override suspend fun saveAll(entries: List<WatchHistory>) {
        dao.upsertAll(entries.map { it.toEntity() })
        val (finished, others) = entries.partition { it.isFinished }
        watchNext.remove(finished.map { it.fileLink }.toSet())
        others.forEach { watchNext.upsert(it) }
    }

    override suspend fun deleteAll(fileLinks: List<String>) {
        dao.deleteByLinks(fileLinks)
        watchNext.remove(fileLinks.toSet())
    }

    override fun observeAll(): Flow<List<WatchHistory>> =
        dao.observeAll().map { entries -> entries.map { it.toDomain() } }

    override suspend fun leaveTvHome() = watchNext.clear()
}

private fun WatchHistoryEntity.toDomain() = WatchHistory(
    fileLink = fileLink,
    torrentId = torrentId,
    filename = filename,
    positionMs = positionMs,
    durationMs = durationMs,
    watchedAt = watchedAt,
    subtitleDelayMs = subtitleDelayMs
)

private fun WatchHistory.toEntity() = WatchHistoryEntity(
    fileLink = fileLink,
    torrentId = torrentId,
    filename = filename,
    positionMs = positionMs,
    durationMs = durationMs,
    watchedAt = watchedAt,
    subtitleDelayMs = subtitleDelayMs
)
