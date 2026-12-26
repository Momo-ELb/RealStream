package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.Favorite
import kotlinx.coroutines.flow.Flow

interface FavoriteRepository {
    /** Le dernier ajouté d'abord ; émet à chaque changement. */
    fun observeFavorites(): Flow<List<Favorite>>
    suspend fun add(torrentId: String, filename: String)
    suspend fun remove(torrentIds: List<String>)
}
