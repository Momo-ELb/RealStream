package be.streaming.realstream.core.data.repository

import android.content.SharedPreferences
import android.util.Log
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.AuthToken
import be.streaming.realstream.core.domain.model.DeviceCode
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.network.api.RealDebridApiService
import be.streaming.realstream.core.network.di.AuthTokenProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "AuthRepository"

private const val KEY_ACCESS_TOKEN = "access_token"
private const val KEY_REFRESH_TOKEN = "refresh_token"
private const val KEY_TOKEN_EXPIRY = "token_expiry"
private const val KEY_CLIENT_ID = "oauth_client_id"
private const val KEY_CLIENT_SECRET = "oauth_client_secret"
private const val CLIENT_ID = "X245A4XAIBGVM"

/** Real-Debrid refuse de prolonger la session (accès révoqué) ; les autres codes sont des pannes passagères. */
private val REFRESH_REFUSED = setOf(400, 401, 403)

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val api: RealDebridApiService,
    private val prefs: SharedPreferences
) : AuthRepository, AuthTokenProvider {

    private val authenticated = MutableStateFlow(hasToken())

    override fun getToken(): String? = prefs.getString(KEY_ACCESS_TOKEN, null)

    override fun hasToken(): Boolean = prefs.getString(KEY_ACCESS_TOKEN, null) != null

    override suspend fun getDeviceCode(): Result<DeviceCode> = runCatching {
        val body = api.getDeviceCode(clientId = CLIENT_ID).bodyOrThrow()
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
            throw ApiException(credsResponse.code(), errBody)
        }
        val creds = credsResponse.body() ?: error("Empty credentials response")
        Log.d(TAG, "✅ Credentials obtenus")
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
            throw ApiException(tokenResponse.code(), errBody)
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

    /** Un seul renouvellement à la fois : les appels refusés en même temps reprennent ensuite le même nouveau jeton. */
    @Synchronized
    override fun renewToken(expired: String): String? {
        getToken()?.takeIf { it != expired }?.let { return it }

        val refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null).orEmpty()
        return try {
            val response = api.refreshToken(
                clientId = prefs.getString(KEY_CLIENT_ID, null).orEmpty(),
                clientSecret = prefs.getString(KEY_CLIENT_SECRET, null).orEmpty(),
                refreshToken = refreshToken
            ).execute()
            Log.d(TAG, "refreshToken → HTTP ${response.code()}")
            if (response.code() in REFRESH_REFUSED) endSession()
            response.body()
                ?.takeIf { prefs.getString(KEY_REFRESH_TOKEN, null).orEmpty() == refreshToken } // pas déconnecté entre-temps
                ?.let { AuthToken(it.accessToken, it.refreshToken ?: refreshToken, it.expiresIn, it.tokenType) }
                ?.also(::saveToken)
                ?.accessToken
        } catch (e: RuntimeException) {
            // Réponse illisible (portail Wi-Fi…) : un appel raté, alors qu'OkHttp ferait planter l'app
            throw IOException("Réponse illisible au renouvellement du jeton", e)
        }
    }

    override fun isAuthenticated(): Flow<Boolean> = authenticated.asStateFlow()

    override suspend fun logout() = endSession()

    override fun endSession() {
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_TOKEN_EXPIRY)
            .remove(KEY_CLIENT_ID)
            .remove(KEY_CLIENT_SECRET)
            .apply()
        authenticated.value = false
    }

    private fun saveToken(token: AuthToken) {
        val expiryMs = System.currentTimeMillis() + (token.expiresIn * 1000)
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, token.accessToken)
            .putString(KEY_REFRESH_TOKEN, token.refreshToken)
            .putLong(KEY_TOKEN_EXPIRY, expiryMs)
            .apply()
        authenticated.value = true
    }
}
