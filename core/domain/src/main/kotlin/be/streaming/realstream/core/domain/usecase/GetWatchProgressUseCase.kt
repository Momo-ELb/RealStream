package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository

class GetWatchProgressUseCase(private val repository: WatchHistoryRepository) {

    /**
     * Retourne l'entrée de reprise pour [fileLink], ou null si :
     * - aucune entrée n'existe
     * - l'entrée existe mais a déjà dépassé le seuil "terminé" (auto-purge)
     */
    suspend operator fun invoke(fileLink: String): WatchHistory? {
        val entry = repository.get(fileLink) ?: return null
        if (entry.isFinished) {
            repository.delete(fileLink)
            return null
        }
        return entry
    }
}
