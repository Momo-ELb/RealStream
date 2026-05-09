package be.streaming.realstream.core.data.repository

import be.streaming.realstream.core.data.local.dao.FavoriteDao
import be.streaming.realstream.core.data.local.entity.FavoriteEntity
import be.streaming.realstream.core.domain.model.Favorite
import be.streaming.realstream.core.domain.repository.FavoriteRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FavoriteRepositoryImpl @Inject constructor(
    private val dao: FavoriteDao
) : FavoriteRepository {

    override fun observeFavorites(): Flow<List<Favorite>> =
        dao.observeAll().map { list ->
            list.map { Favorite(it.torrentId, it.filename, it.addedAt) }
        }

    override fun observeFavoriteIds(): Flow<Set<String>> =
        dao.observeIds().map { it.toSet() }

    override suspend fun toggle(torrentId: String, filename: String) {
        if (dao.exists(torrentId) > 0) dao.delete(torrentId)
        else dao.insert(FavoriteEntity(torrentId, filename))
    }
}
