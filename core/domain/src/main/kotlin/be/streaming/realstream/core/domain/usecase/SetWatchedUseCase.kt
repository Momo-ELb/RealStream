package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.library.Video
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository

/** « Marquer comme vu » : pour ce qu'on a regardé ailleurs, ou qu'on ne veut plus se voir proposer. */
class SetWatchedUseCase(private val history: WatchHistoryRepository) {

    /**
     * @param videos dans l'ordre où on les regarde
     * @param watched faux pour les remettre comme si on ne les avait jamais ouvertes
     */
    suspend operator fun invoke(videos: List<Video>, watched: Boolean, now: Long = System.currentTimeMillis()) {
        if (!watched) return history.deleteAll(videos.map { it.link })
        val entries = videos.mapIndexedNotNull { index, video ->
            val known = history.get(video.link)
            if (known?.isFinished == true) return@mapIndexedNotNull null // on garde le jour où elle a été vue
            val duration = known?.durationMs?.takeIf { it > 0L } ?: WatchHistory.UNKNOWN_DURATION_MS
            WatchHistory(
                fileLink = video.link,
                torrentId = video.torrentId,
                filename = video.filename,
                positionMs = duration,
                durationMs = duration,
                watchedAt = now - (videos.lastIndex - index), // la dernière de la liste est la dernière vue
                subtitleDelayMs = known?.subtitleDelayMs ?: 0L
            )
        }
        history.saveAll(entries)
    }
}
