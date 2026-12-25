package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.AuthToken
import be.streaming.realstream.core.domain.model.DeviceCode
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    suspend fun getDeviceCode(): Result<DeviceCode>
    suspend fun pollToken(deviceCode: String): Result<AuthToken>

    /** Vrai tant que la session dure ; passe à faux à la déconnexion ou si Real-Debrid refuse de la prolonger. */
    fun isAuthenticated(): Flow<Boolean>
    fun hasToken(): Boolean
    suspend fun logout()
}
