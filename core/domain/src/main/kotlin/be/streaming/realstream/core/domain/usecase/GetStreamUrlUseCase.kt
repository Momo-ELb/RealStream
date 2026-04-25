package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.model.StreamLink
import be.streaming.realstream.core.domain.repository.StreamRepository

class GetStreamUrlUseCase(private val repository: StreamRepository) {
    suspend operator fun invoke(link: String): Result<StreamLink> = repository.unrestrictLink(link)
}
