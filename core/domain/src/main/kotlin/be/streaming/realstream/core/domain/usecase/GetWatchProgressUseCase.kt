package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository

class GetWatchProgressUseCase(private val repository: WatchHistoryRepository) {

    /**
     * Retourne l'entrée de reprise pour [fileLink], ou null s'il faut partir du début : vidéo jamais ouverte, à peine
     * ouverte, ou déjà vue.
     */
    suspend operator fun invoke(fileLink: String): WatchHistory? =
        repository.get(fileLink)?.takeIf { it.isInProgress }

    /** Décalage choisi la dernière fois pour les sous-titres de [fileLink], même si on la regarde depuis le début. */
    suspend fun subtitleDelayOf(fileLink: String): Long = repository.get(fileLink)?.subtitleDelayMs ?: 0L
}
