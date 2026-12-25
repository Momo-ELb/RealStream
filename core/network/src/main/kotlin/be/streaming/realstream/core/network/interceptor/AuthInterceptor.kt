package be.streaming.realstream.core.network.interceptor

import be.streaming.realstream.core.network.di.AuthTokenProvider
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

private const val HTTP_UNAUTHORIZED = 401

/** Adresses qui délivrent le jeton : l'ancien n'y a pas sa place, et un 401 n'y demande pas de renouvellement. */
private const val OAUTH_PATH = "/oauth/"

/**
 * Ajoute le jeton à chaque appel. S'il a expiré (401), en demande un nouveau et rejoue l'appel une seule fois :
 * l'utilisateur ne voit rien. Si Real-Debrid refuse aussi le nouveau jeton, la session est terminée.
 */
class AuthInterceptor(private val tokens: () -> AuthTokenProvider) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val token = if (request.url.encodedPath.startsWith(OAUTH_PATH)) null else tokens().getToken()
        if (token == null) return chain.proceed(request)

        val response = chain.proceed(request.withToken(token))
        if (response.code != HTTP_UNAUTHORIZED) return response

        val renewed = try {
            tokens().renewToken(expired = token)
        } catch (e: IOException) {
            response.close()
            throw e
        } ?: return response

        response.close()
        val retried = chain.proceed(request.withToken(renewed))
        if (retried.code == HTTP_UNAUTHORIZED) tokens().endSession()
        return retried
    }

    private fun Request.withToken(token: String): Request =
        newBuilder().header("Authorization", "Bearer $token").build()
}
