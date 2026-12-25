package be.streaming.realstream.e2e

import be.streaming.realstream.core.metadata.api.TmdbApiService
import be.streaming.realstream.core.metadata.di.MetadataModule
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Singleton

/** Faux TMDB sur l'émulateur : il ne connaît que les films de [movies]. */
class FakeTmdb {

    private val server = MockWebServer()
    val baseUrl: String get() = server.url("/3/").toString()

    /** Texte cherché (titre lu dans le nom du fichier) → langue → titre et résumé de la fiche. */
    val movies = mutableMapOf<String, Map<String, Pair<String, String>>>()

    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val url = request.requestUrl ?: return MockResponse().setResponseCode(400)
                val movie = movies[url.queryParameter("query")]?.get(url.queryParameter("language"))
                    .takeIf { url.encodedPath == "/3/search/movie" }
                return when {
                    movie != null -> json("""{"page":1,"results":[${card(movie)}],"total_results":1}""")
                    url.encodedPath.startsWith("/3/search/") -> json("""{"page":1,"results":[],"total_results":0}""")
                    else -> MockResponse().setResponseCode(404) // pas de fiche détaillée : l'app garde celle de la recherche
                }
            }
        }
        server.start()
    }

    fun shutdown() = runCatching { server.shutdown() }

    private fun card(movie: Pair<String, String>) =
        JSONObject(mapOf("id" to 1, "title" to movie.first, "overview" to movie.second, "release_date" to "2008-04-10"))

    private fun json(body: String) = MockResponse().setHeader("Content-Type", "application/json").setBody(body)
}

/** Remplace [MetadataModule] pendant les tests E2E : aucun appel ne part vers le vrai TMDB. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [MetadataModule::class])
object FakeMetadataModule {

    /** Adresse du faux serveur, posée par le test avant le premier accès réseau. */
    @Volatile var baseUrl: String = "http://127.0.0.1:1/"

    @Provides
    @Singleton
    fun provideTmdbApiService(): TmdbApiService =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TmdbApiService::class.java)
}
