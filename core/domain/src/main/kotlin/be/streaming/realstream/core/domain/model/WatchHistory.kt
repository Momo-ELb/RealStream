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

    /** Assez regardée pour qu'on propose de la reprendre : seuils conseillés par Google pour « Continuer à regarder ». */
    val isInProgress: Boolean
        get() = !isFinished && (progressPercent >= STARTED_PERCENT || positionMs >= STARTED_MS)

    val remainingMs: Long
        get() = (durationMs - positionMs).coerceAtLeast(0L)

    companion object {
        const val FINISHED_THRESHOLD_PERCENT = 95
        private const val STARTED_PERCENT = 3
        private const val STARTED_MS = 120_000L
    }
}
