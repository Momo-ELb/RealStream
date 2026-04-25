package be.streaming.realstream.core.domain.model

data class TorrentFile(
    val id: Int,
    val path: String,
    val bytes: Long,
    val selected: Boolean
) {
    val name: String get() = path.substringAfterLast("/")
    val extension: String get() = name.substringAfterLast(".", "")
    val isVideo: Boolean get() = extension.lowercase() in setOf("mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "m4v")
}
