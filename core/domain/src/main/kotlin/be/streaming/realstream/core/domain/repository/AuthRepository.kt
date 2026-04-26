package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.AuthToken
import be.streaming.realstream.core.domain.model.DeviceCode
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    suspend fun getDeviceCode(): Result<DeviceCode>
    suspend fun pollToken(deviceCode: String): Result<AuthToken>
    suspend fun refreshToken(refreshToken: String): Result<AuthToken>
    fun isAuthenticated(): Flow<Boolean>
    fun hasToken(): Boolean
    suspend fun logout()
}
