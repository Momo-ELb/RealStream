package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.model.DeviceCode
import be.streaming.realstream.core.domain.repository.AuthRepository

class GetDeviceCodeUseCase(private val repository: AuthRepository) {
    suspend operator fun invoke(): Result<DeviceCode> = repository.getDeviceCode()
}
