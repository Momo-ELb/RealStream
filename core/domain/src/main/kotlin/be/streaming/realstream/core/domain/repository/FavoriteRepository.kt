package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.Favorite
import kotlinx.coroutines.flow.Flow

interface FavoriteRepository {
    fun observeFavorites(): Flow<List<Favorite>>
    fun observeFavoriteIds(): Flow<Set<String>>
    suspend fun toggle(torrentId: String, filename: String)
}
