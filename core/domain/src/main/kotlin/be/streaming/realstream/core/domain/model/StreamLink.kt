package be.streaming.realstream.core.domain.model

data class StreamLink(
    val id: String,
    val filename: String,
    val mimeType: String,
    val fileSize: Long,
    val link: String,
    val host: String,
    val download: String
)
