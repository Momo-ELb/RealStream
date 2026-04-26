package be.streaming.realstream.core.data.repository

import android.content.SharedPreferences
import android.util.Log
import be.streaming.realstream.core.domain.model.AuthToken
import be.streaming.realstream.core.domain.model.DeviceCode
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.network.api.RealDebridApiService
import be.streaming.realstream.core.network.di.AuthTokenProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "AuthRepository"

private const val KEY_ACCESS_TOKEN = "access_token"
private const val KEY_REFRESH_TOKEN = "refresh_token"
private const val KEY_TOKEN_EXPIRY = "token_expiry"
private const val KEY_CLIENT_ID = "oauth_client_id"
private const val KEY_CLIENT_SECRET = "oauth_client_secret"
private const val CLIENT_ID = "X245A4XAIBGVM"

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val api: RealDebridApiService,
    private val prefs: SharedPreferences
) : AuthRepository, AuthTokenProvider {

    override fun getToken(): String? = prefs.getString(KEY_ACCESS_TOKEN, null)

    override fun hasToken(): Boolean = prefs.getString(KEY_ACCESS_TOKEN, null) != null

    override fun clearToken() {
        prefs.edit().remove(KEY_ACCESS_TOKEN).apply()
    }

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
        // Étape 2 : poll device/credentials — paramètre "code" (pas "device_code") selon doc Real-Debrid
        val credsResponse = api.getDeviceCredentials(
            clientId = CLIENT_ID,
            deviceCode = deviceCode
        )
        Log.d(TAG, "getDeviceCredentials → HTTP ${credsResponse.code()}")
        if (!credsResponse.isSuccessful) {
            // Real-Debrid retourne 403 {"error":null} pendant l'attente de validation utilisateur
            if (credsResponse.code() == 403) error("authorization_pending")
            val errBody = credsResponse.errorBody()?.string() ?: "unknown_error"
            Log.d(TAG, "getDeviceCredentials erreur: $errBody")
            error(errBody)
        }
        val creds = credsResponse.body() ?: error("Empty credentials response")
        Log.d(TAG, "✅ Credentials obtenus — clientId=${creds.clientId}")
        prefs.edit()
            .putString(KEY_CLIENT_ID, creds.clientId)
            .putString(KEY_CLIENT_SECRET, creds.clientSecret)
            .apply()

        // Étape 3 : échanger deviceCode contre un access_token avec les vrais credentials
        val tokenResponse = api.getToken(
            clientId = creds.clientId,
            clientSecret = creds.clientSecret,
            code = deviceCode
        )
        Log.d(TAG, "getToken → HTTP ${tokenResponse.code()}")
        if (!tokenResponse.isSuccessful) {
            val errBody = tokenResponse.errorBody()?.string() ?: "token_error"
            Log.e(TAG, "getToken erreur: $errBody")
            error("Token exchange failed ${tokenResponse.code()}: $errBody")
        }
        val body = tokenResponse.body() ?: error("Token body null")
        val token = AuthToken(
            accessToken = body.accessToken,
            refreshToken = body.refreshToken.orEmpty(),
            expiresIn = body.expiresIn,
            tokenType = body.tokenType
        )
        saveToken(token)
        Log.d(TAG, "✅ Token sauvegardé")
        token
    }

    override suspend fun refreshToken(refreshToken: String): Result<AuthToken> = runCatching {
        val clientId = prefs.getString(KEY_CLIENT_ID, null) ?: CLIENT_ID
        val clientSecret = prefs.getString(KEY_CLIENT_SECRET, null) ?: CLIENT_ID
        val response = api.refreshToken(clientId = clientId, clientSecret = clientSecret, refreshToken = refreshToken)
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
            .remove(KEY_CLIENT_ID)
            .remove(KEY_CLIENT_SECRET)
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
