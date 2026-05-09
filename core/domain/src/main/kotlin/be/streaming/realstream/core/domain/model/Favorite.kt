package be.streaming.realstream.core.domain.model

data class Favorite(
    val torrentId: String,
    val filename: String,
    val addedAt: Long
)
