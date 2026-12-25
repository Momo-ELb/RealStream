package be.streaming.realstream.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import be.streaming.realstream.core.data.local.entity.WatchHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchHistoryDao {

    @Query("SELECT * FROM watch_history WHERE fileLink = :link")
    suspend fun getByLink(link: String): WatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE fileLink = :link")
    suspend fun deleteByLink(link: String)

    @Query("""
        SELECT * FROM watch_history
        WHERE positionMs > 0
        AND durationMs > 0
        AND CAST(positionMs AS REAL) / durationMs < 0.95
        ORDER BY watchedAt DESC
        LIMIT 10
    """)
    fun observeRecentInProgress(): Flow<List<WatchHistoryEntity>>
}
