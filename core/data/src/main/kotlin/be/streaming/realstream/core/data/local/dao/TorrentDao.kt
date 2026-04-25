package be.streaming.realstream.core.data.local.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import be.streaming.realstream.core.data.local.entity.TorrentEntity

@Dao
interface TorrentDao {

    @Query("SELECT * FROM torrents ORDER BY added DESC")
    fun pagingSource(): PagingSource<Int, TorrentEntity>

    @Query("SELECT * FROM torrents WHERE id = :id")
    suspend fun getById(id: String): TorrentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(torrents: List<TorrentEntity>)

    @Query("DELETE FROM torrents")
    suspend fun clearAll()
}
