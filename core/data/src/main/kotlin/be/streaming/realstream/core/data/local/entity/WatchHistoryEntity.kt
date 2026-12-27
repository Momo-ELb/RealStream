package be.streaming.realstream.core.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val fileLink: String,
    val torrentId: String,
    val filename: String,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val subtitleDelayMs: Long = 0L
) {
    val progressPercent: Int
        get() = if (durationMs > 0) ((positionMs.toFloat() / durationMs) * 100).toInt() else 0
}
