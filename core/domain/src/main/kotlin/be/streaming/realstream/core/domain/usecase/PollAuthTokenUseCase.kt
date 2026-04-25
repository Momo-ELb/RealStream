package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.model.AuthToken
import be.streaming.realstream.core.domain.repository.AuthRepository

class PollAuthTokenUseCase(private val repository: AuthRepository) {
    suspend operator fun invoke(deviceCode: String): Result<AuthToken> =
        repository.pollToken(deviceCode)
}
