package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.Torrent
import kotlinx.coroutines.flow.Flow

interface TorrentRepository {

    /** Vidéos du compte gardées sur l'appareil ; émet à chaque changement. Vide tant que [refresh] n'a rien reçu. */
    fun observeTorrents(): Flow<List<Torrent>>

    /** Redemande toute la liste à Real-Debrid, et oublie ce qui n'y est plus. */
    suspend fun refresh(): Result<Unit>

    /** Oublie la liste gardée sur l'appareil : elle est propre au compte. */
    suspend fun forget()

    /** Un torrent avec ses fichiers, que la liste ne donne pas. */
    suspend fun getTorrentInfo(id: String): Result<Torrent>

    /** Supprime un torrent du compte. Réussit aussi s'il n'y est déjà plus. */
    suspend fun delete(id: String): Result<Unit>
}
