package be.streaming.realstream.core.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val torrentId: String,
    val filename: String,
    val addedAt: Long = System.currentTimeMillis()
)
