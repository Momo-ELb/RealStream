package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository

class SaveWatchProgressUseCase(private val repository: WatchHistoryRepository) {

    /**
     * Sauvegarde la progression. Si la vidéo est considérée comme terminée
     * (≥ FINISHED_THRESHOLD_PERCENT), supprime l'entrée pour ne pas proposer
     * une reprise inutile la prochaine fois.
     *
     * Ne sauvegarde rien si positionMs == 0 (lecture pas vraiment commencée).
     */
    suspend operator fun invoke(entry: WatchHistory) {
        if (entry.positionMs <= 0L) return
        if (entry.isFinished) {
            repository.delete(entry.fileLink)
        } else {
            repository.save(entry)
        }
    }
}
