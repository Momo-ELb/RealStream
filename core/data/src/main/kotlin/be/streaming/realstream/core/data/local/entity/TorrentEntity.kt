package be.streaming.realstream.core.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentStatus

@Entity(tableName = "torrents")
data class TorrentEntity(
    @PrimaryKey val id: String,
    val hash: String,
    val filename: String,
    val bytes: Long,
    val status: String,
    val progress: Int,
    val seeders: Int,
    val speed: Long,
    val added: String,
    val links: String,
    val cachedAt: Long = System.currentTimeMillis()
)

fun TorrentEntity.toDomain() = Torrent(
    id = id,
    hash = hash,
    filename = filename,
    bytes = bytes,
    status = runCatching { TorrentStatus.valueOf(status.uppercase()) }.getOrDefault(TorrentStatus.ERROR),
    progress = progress,
    seeders = seeders,
    speed = speed,
    added = added,
    links = links.split(",").filter { it.isNotBlank() }
)

fun Torrent.toEntity(cachedAt: Long) = TorrentEntity(
    id = id,
    hash = hash,
    filename = filename,
    bytes = bytes,
    status = status.name,
    progress = progress,
    seeders = seeders,
    speed = speed,
    added = added,
    links = links.joinToString(","),
    cachedAt = cachedAt
)
