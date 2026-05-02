package be.streaming.realstream.core.domain.model

data class WatchHistory(
    val fileLink: String,
    val torrentId: String,
    val filename: String,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAt: Long
) {
    val progressPercent: Int
        get() = if (durationMs > 0) ((positionMs.toFloat() / durationMs) * 100).toInt() else 0

    val isFinished: Boolean
        get() = progressPercent >= FINISHED_THRESHOLD_PERCENT

    companion object {
        const val FINISHED_THRESHOLD_PERCENT = 95
    }
}
