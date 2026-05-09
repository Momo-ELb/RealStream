package be.streaming.realstream.core.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import be.streaming.realstream.core.data.local.dao.FavoriteDao
import be.streaming.realstream.core.data.local.dao.MetadataCacheDao
import be.streaming.realstream.core.data.local.dao.TorrentDao
import be.streaming.realstream.core.data.local.dao.WatchHistoryDao
import be.streaming.realstream.core.data.local.entity.FavoriteEntity
import be.streaming.realstream.core.data.local.entity.MetadataCacheEntity
import be.streaming.realstream.core.data.local.entity.TorrentEntity
import be.streaming.realstream.core.data.local.entity.WatchHistoryEntity

@Database(
    entities = [
        TorrentEntity::class,
        WatchHistoryEntity::class,
        MetadataCacheEntity::class,
        FavoriteEntity::class,
    ],
    version = 3,
    exportSchema = false
)
abstract class RealStreamDatabase : RoomDatabase() {
    abstract fun torrentDao(): TorrentDao
    abstract fun watchHistoryDao(): WatchHistoryDao
    abstract fun metadataCacheDao(): MetadataCacheDao
    abstract fun favoriteDao(): FavoriteDao
}
