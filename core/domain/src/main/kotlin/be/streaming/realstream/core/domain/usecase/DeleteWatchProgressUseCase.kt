package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.repository.WatchHistoryRepository

class DeleteWatchProgressUseCase(private val repository: WatchHistoryRepository) {
    suspend operator fun invoke(fileLink: String) = repository.delete(fileLink)
}
