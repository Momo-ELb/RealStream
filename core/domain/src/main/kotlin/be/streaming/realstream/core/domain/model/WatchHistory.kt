package be.streaming.realstream.core.domain.model

/** @property subtitleDelayMs de combien les sous-titres de cette vidéo sont retardés ; négatif s'ils sont avancés */
data class WatchHistory(
    val fileLink: String,
    val torrentId: String,
    val filename: String,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAt: Long,
    val subtitleDelayMs: Long = 0L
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

    /** Null pour une vidéo marquée comme vue sans avoir été ouverte. */
    val knownDurationMs: Long?
        get() = durationMs.takeIf { it > UNKNOWN_DURATION_MS }

    companion object {
        const val FINISHED_THRESHOLD_PERCENT = 95

        /** Durée enregistrée quand on ne connaît pas la vraie. */
        const val UNKNOWN_DURATION_MS = 1L
        private const val STARTED_PERCENT = 3
        private const val STARTED_MS = 120_000L
    }
}
