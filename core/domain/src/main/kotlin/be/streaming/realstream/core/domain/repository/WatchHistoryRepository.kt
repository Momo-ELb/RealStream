package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.WatchHistory
import kotlinx.coroutines.flow.Flow

interface WatchHistoryRepository {
    suspend fun get(fileLink: String): WatchHistory?
    suspend fun save(entry: WatchHistory)
    suspend fun delete(fileLink: String)

    /** Tout ce qui a été ouvert, le plus récent d'abord ; émet à chaque changement. */
    fun observeAll(): Flow<List<WatchHistory>>

    /** Retire les cartes de l'app de l'accueil du téléviseur ; l'historique reste. */
    suspend fun leaveTvHome()
}
