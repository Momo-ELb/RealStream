package be.streaming.realstream.core.metadata.api

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Ajoute le query param `api_key=<clé>` à toutes les requêtes TMDB.
 * Évite de polluer chaque méthode du service Retrofit avec ce paramètre.
 */
class TmdbApiKeyInterceptor(private val apiKey: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val urlWithKey = original.url.newBuilder()
            .addQueryParameter("api_key", apiKey)
            .build()
        val request = original.newBuilder().url(urlWithKey).build()
        return chain.proceed(request)
    }
}
