package be.streaming.realstream.core.domain.model

data class Torrent(
    val id: String,
    val hash: String,
    val filename: String,
    val bytes: Long,
    val status: TorrentStatus,
    val progress: Int,
    val seeders: Int,
    val speed: Long,
    val added: String,
    val links: List<String>,
    val files: List<TorrentFile> = emptyList()
)

enum class TorrentStatus {
    MAGNET_ERROR,
    MAGNET_CONVERSION,
    WAITING_FILES_SELECTION,
    QUEUED,
    DOWNLOADING,
    DOWNLOADED,
    ERROR,
    VIRUS,
    COMPRESSING,
    UPLOADING,
    DEAD;

    val isPlayable: Boolean
        get() = this == DOWNLOADED
}
