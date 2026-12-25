package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository

class SaveWatchProgressUseCase(private val repository: WatchHistoryRepository) {

    /**
     * Sauvegarde la progression, y compris celle d'une vidéo terminée : c'est elle qui affiche « Vu » et qui permet de
     * proposer l'épisode suivant.
     *
     * Ne sauvegarde rien si positionMs == 0 (lecture pas vraiment commencée).
     */
    suspend operator fun invoke(entry: WatchHistory) {
        if (entry.positionMs > 0L) repository.save(entry)
    }
}
