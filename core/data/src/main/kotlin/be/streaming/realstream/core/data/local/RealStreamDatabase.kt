package be.streaming.realstream.core.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import be.streaming.realstream.core.data.local.dao.TorrentDao
import be.streaming.realstream.core.data.local.dao.WatchHistoryDao
import be.streaming.realstream.core.data.local.entity.TorrentEntity
import be.streaming.realstream.core.data.local.entity.WatchHistoryEntity

@Database(
    entities = [TorrentEntity::class, WatchHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class RealStreamDatabase : RoomDatabase() {
    abstract fun torrentDao(): TorrentDao
    abstract fun watchHistoryDao(): WatchHistoryDao
}
