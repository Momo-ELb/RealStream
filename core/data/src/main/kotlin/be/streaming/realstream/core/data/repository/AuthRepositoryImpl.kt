package be.streaming.realstream.core.data.repository

import android.content.SharedPreferences
import be.streaming.realstream.core.domain.model.AuthToken
import be.streaming.realstream.core.domain.model.DeviceCode
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.network.api.RealDebridApiService
import be.streaming.realstream.core.network.di.AuthTokenProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

private const val KEY_ACCESS_TOKEN = "access_token"
private const val KEY_REFRESH_TOKEN = "refresh_token"
private const val KEY_TOKEN_EXPIRY = "token_expiry"
private const val CLIENT_ID = "X245A4XAIBGVM"

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val api: RealDebridApiService,
    private val prefs: SharedPreferences
) : AuthRepository, AuthTokenProvider {

    override fun getToken(): String? = prefs.getString(KEY_ACCESS_TOKEN, null)

    override suspend fun getDeviceCode(): Result<DeviceCode> = runCatching {
        val response = api.getDeviceCode(clientId = CLIENT_ID)
        val body = response.body() ?: error("Empty response: ${response.code()}")
        DeviceCode(
            deviceCode = body.deviceCode,
            userCode = body.userCode,
            verificationUrl = body.verificationUrl,
            expiresIn = body.expiresIn,
            interval = body.interval
        )
    }

    override suspend fun pollToken(deviceCode: String): Result<AuthToken> = runCatching {
        // Étape 2 : attendre que l'utilisateur valide → récupérer client_id + client_secret
        val credsResponse = api.getDeviceCredentials(clientId = CLIENT_ID, deviceCode = deviceCode)
        if (!credsResponse.isSuccessful) {
            // 403 = authorization_pending ou slow_down — on lève pour que la boucle continue
            error(credsResponse.errorBody()?.string() ?: "authorization_pending: ${credsResponse.code()}")
        }
        val creds = credsResponse.body() ?: error("Empty credentials response")

        // Étape 3 : échanger les credentials contre un access_token
        val tokenResponse = api.getToken(
            clientId = creds.clientId,
            clientSecret = creds.clientSecret,
            code = deviceCode
        )
        val body = tokenResponse.body() ?: error("Token exchange failed: ${tokenResponse.code()}")
        val token = AuthToken(
            accessToken = body.accessToken,
            refreshToken = body.refreshToken.orEmpty(),
            expiresIn = body.expiresIn,
            tokenType = body.tokenType
        )
        saveToken(token)
        token
    }

    override suspend fun refreshToken(refreshToken: String): Result<AuthToken> = runCatching {
        val response = api.refreshToken(clientId = CLIENT_ID, clientSecret = "", refreshToken = refreshToken)
        val body = response.body() ?: error("Refresh failed: ${response.code()}")
        val token = AuthToken(
            accessToken = body.accessToken,
            refreshToken = body.refreshToken ?: refreshToken,
            expiresIn = body.expiresIn,
            tokenType = body.tokenType
        )
        saveToken(token)
        token
    }

    override fun isAuthenticated(): Flow<Boolean> = flow {
        emit(prefs.getString(KEY_ACCESS_TOKEN, null) != null)
    }

    override suspend fun logout() {
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_TOKEN_EXPIRY)
            .apply()
    }

    private fun saveToken(token: AuthToken) {
        val expiryMs = System.currentTimeMillis() + (token.expiresIn * 1000)
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, token.accessToken)
            .putString(KEY_REFRESH_TOKEN, token.refreshToken)
            .putLong(KEY_TOKEN_EXPIRY, expiryMs)
            .apply()
    }
}
