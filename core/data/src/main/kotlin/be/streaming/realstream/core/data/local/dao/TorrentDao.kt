package be.streaming.realstream.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import be.streaming.realstream.core.data.local.entity.TorrentEntity
import kotlinx.coroutines.flow.Flow

/** La bibliothèque gardée sur l'appareil : elle s'affiche dès l'ouverture, même hors ligne. */
@Dao
interface TorrentDao {

    @Query("SELECT * FROM torrents ORDER BY added DESC")
    fun observeAll(): Flow<List<TorrentEntity>>

    @Query("SELECT * FROM torrents WHERE id = :id")
    suspend fun getById(id: String): TorrentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(torrents: List<TorrentEntity>)

    /** Retire ce que la dernière mise à jour, commencée à [time], n'a pas réécrit : supprimé du compte entre-temps. */
    @Query("DELETE FROM torrents WHERE cachedAt < :time")
    suspend fun deleteCachedBefore(time: Long)

    @Query("DELETE FROM torrents WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM torrents")
    suspend fun clearAll()
}
