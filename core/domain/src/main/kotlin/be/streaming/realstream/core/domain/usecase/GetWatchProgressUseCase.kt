package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository

class GetWatchProgressUseCase(private val repository: WatchHistoryRepository) {

    /**
     * Retourne l'entrée de reprise pour [fileLink], ou null si elle n'existe pas ou si la vidéo est terminée :
     * une vidéo déjà vue repart du début.
     */
    suspend operator fun invoke(fileLink: String): WatchHistory? =
        repository.get(fileLink)?.takeUnless { it.isFinished }
}
