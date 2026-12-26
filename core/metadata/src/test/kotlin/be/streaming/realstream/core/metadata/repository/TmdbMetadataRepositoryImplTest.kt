package be.streaming.realstream.core.metadata.repository

import be.streaming.realstream.core.data.local.dao.MetadataCacheDao
import be.streaming.realstream.core.domain.model.EpisodeMetadata
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.metadata.api.TmdbApiService
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.Locale

class TmdbMetadataRepositoryImplTest {

    private lateinit var mockWebServer: MockWebServer
    private lateinit var api: TmdbApiService
    private lateinit var repository: TmdbMetadataRepositoryImpl

    // relaxed = true : get() retourne null (cache miss), upsert() ne fait rien
    // → les tests continuent d'exercer le chemin réseau
    private val cacheDao: MetadataCacheDao = mockk(relaxed = true)
    private val preferences: PlayerPreferenceRepository = mockk { every { getLanguage() } returns flowOf("nl") }

    @Before
    fun setUp() {
        mockWebServer = MockWebServer()
        mockWebServer.start()
        api = Retrofit.Builder()
            .baseUrl(mockWebServer.url("/"))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TmdbApiService::class.java)
        repository = TmdbMetadataRepositoryImpl(api, cacheDao, preferences)
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun `resolves movie metadata from filename`() = runTest {
        mockWebServer.enqueue(MockResponse().setBody(SEARCH_MOVIE_INCEPTION))
        mockWebServer.enqueue(MockResponse().setBody(MOVIE_DETAILS_INCEPTION))

        val result = repository.resolveMetadata("Inception.2010.1080p.BluRay.x264-SPARKS.mkv").getOrThrow()

        assertTrue(result is MediaMetadata.Movie)
        result as MediaMetadata.Movie
        assertEquals("Inception", result.title)
        assertEquals(2010, result.releaseYear)
        assertEquals(148, result.runtimeMinutes)
        assertNotNull(result.posterUrl)
        assertTrue(result.posterUrl!!.startsWith("https://image.tmdb.org/t/p/w342/"))
    }

    @Test
    fun `resolves tv show metadata with episode info`() = runTest {
        mockWebServer.enqueue(MockResponse().setBody(SEARCH_TV_BREAKING_BAD))
        mockWebServer.enqueue(MockResponse().setBody(TV_DETAILS_BREAKING_BAD))
        mockWebServer.enqueue(MockResponse().setBody(SEASON_5_BREAKING_BAD))

        val result = repository.resolveMetadata("Breaking.Bad.S05E14.1080p.BluRay.x264-DEMAND.mkv").getOrThrow()

        assertTrue(result is MediaMetadata.TvShow)
        result as MediaMetadata.TvShow
        assertEquals("Breaking Bad", result.title)
        assertEquals(5, result.seasonNumber)
        assertEquals(14, result.episodeNumber)
        assertEquals("Ozymandias", result.episodeTitle)
    }

    @Test
    fun `returns null when no search results`() = runTest {
        mockWebServer.enqueue(MockResponse().setBody("""{"page":1,"results":[],"total_results":0}"""))
        val result = repository.resolveMetadata("Random.Unknown.Movie.2099.mkv").getOrThrow()
        assertNull(result)
    }

    @Test
    fun `an error answer is a failure, not an unknown title`() = runTest {
        listOf(401, 429, 500).forEach { code ->
            mockWebServer.enqueue(MockResponse().setResponseCode(code))
            assertTrue("HTTP $code", repository.resolveMetadata("Some.Movie.2020.mkv").isFailure)
        }
    }

    @Test
    fun `falls back to search result if details endpoint fails`() = runTest {
        mockWebServer.enqueue(MockResponse().setBody(SEARCH_MOVIE_INCEPTION))
        mockWebServer.enqueue(MockResponse().setResponseCode(500))

        val result = repository.resolveMetadata("Inception.2010.mkv").getOrThrow()

        assertNotNull(result)
        result as MediaMetadata.Movie
        assertEquals("Inception", result.title) // Fallback sur search result
    }

    @Test
    fun `everything is asked in the language of the app`() = runTest {
        mockWebServer.enqueue(MockResponse().setBody(SEARCH_TV_BREAKING_BAD))
        mockWebServer.enqueue(MockResponse().setBody(TV_DETAILS_BREAKING_BAD))
        mockWebServer.enqueue(MockResponse().setBody(SEASON_5_BREAKING_BAD))

        repository.resolveMetadata("Breaking.Bad.S05E14.mkv").getOrThrow()

        assertEquals(listOf("nl", "nl", "nl"), List(3) { mockWebServer.takeRequest().requestUrl?.queryParameter("language") })
    }

    @Test
    fun `system follows the language of the television`() = runTest {
        every { preferences.getLanguage() } returns flowOf("system")
        mockWebServer.enqueue(MockResponse().setBody("""{"page":1,"results":[],"total_results":0}"""))
        val television = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            repository.resolveMetadata("Inception.2010.mkv")
        } finally {
            Locale.setDefault(television)
        }
        assertEquals("tr", mockWebServer.takeRequest().requestUrl?.queryParameter("language"))
    }

    @Test
    fun `a summary nobody translated is shown in English`() = runTest {
        mockWebServer.enqueue(MockResponse().setBody(SEARCH_MOVIE_INCEPTION))
        mockWebServer.enqueue(MockResponse().setBody(MOVIE_DETAILS_INCEPTION.replace("Cobb steals secrets...", "")))
        mockWebServer.enqueue(MockResponse().setBody(MOVIE_DETAILS_INCEPTION))

        val movie = repository.resolveMetadata("Inception.2010.mkv").getOrThrow()

        assertEquals("Cobb steals secrets...", movie?.overview)
        assertEquals(listOf("nl", "nl", "en"), List(3) { mockWebServer.takeRequest().requestUrl?.queryParameter("language") })
    }

    // ── Épisodes d'une saison ──────────────────────────────────────────────────────────────────

    private fun season(vararg episodes: Pair<String, String>) = MockResponse().setBody(
        episodes.mapIndexed { i, (name, overview) ->
            """{"id":$i,"episode_number":${i + 1},"name":"$name","overview":"$overview","still_path":"/e$i.jpg","runtime":${if (i == 0) 58 else 0}}"""
        }.joinToString(",", """{"id":1,"season_number":1,"poster_path":null,"episodes":[""", "]}")
    )

    @Test
    fun `episodes of a season come with their name, summary, image and length`() = runTest {
        mockWebServer.enqueue(MockResponse().setBody(SEARCH_TV_BREAKING_BAD))
        mockWebServer.enqueue(season("Pilot" to "Walter kookt.", "Kat in de zak" to "Een probleem."))

        val (first, second) = repository.resolveSeason("Breaking.Bad.S01.1080p", 1).getOrThrow()

        assertEquals(EpisodeMetadata(1, "Pilot", "Walter kookt.", "https://image.tmdb.org/t/p/w500/e0.jpg", 58), first)
        assertNull("Durée inconnue de TMDB", second.runtimeMinutes)

        // Saison suivante : la série n'est pas cherchée une deuxième fois
        mockWebServer.enqueue(season("Seven Thirty-Seven" to "Verder."))
        repository.resolveSeason("Breaking.Bad.S02.1080p", 2).getOrThrow()
        val paths = List(3) { mockWebServer.takeRequest().requestUrl?.encodedPath }
        assertEquals(listOf("/search/tv", "/tv/1396/season/1", "/tv/1396/season/2"), paths)
    }

    @Test
    fun `an episode nobody translated is shown in English`() = runTest {
        mockWebServer.enqueue(MockResponse().setBody(SEARCH_TV_BREAKING_BAD))
        mockWebServer.enqueue(season("Pilot" to "Walter kookt.", "Aflevering 2" to ""))
        mockWebServer.enqueue(season("Pilot" to "Walter cooks.", "Cat's in the Bag" to "A problem."))

        val episodes = repository.resolveSeason("Breaking.Bad.S01.1080p", 1).getOrThrow()
        assertEquals(listOf("Pilot", "Cat's in the Bag"), episodes.map { it.title })
        assertEquals(listOf("Walter kookt.", "A problem."), episodes.map { it.overview })
    }

    @Test
    fun `an unknown show or season has no episodes, an outage is a failure`() = runTest {
        mockWebServer.enqueue(MockResponse().setBody("""{"page":1,"results":[],"total_results":0}"""))
        assertEquals(emptyList<EpisodeMetadata>(), repository.resolveSeason("Vacances.S01", 1).getOrThrow())

        mockWebServer.enqueue(MockResponse().setBody(SEARCH_TV_BREAKING_BAD))
        mockWebServer.enqueue(MockResponse().setResponseCode(404))
        assertEquals(emptyList<EpisodeMetadata>(), repository.resolveSeason("Breaking.Bad.S01", 99).getOrThrow())

        mockWebServer.enqueue(MockResponse().setResponseCode(503))
        assertTrue(repository.resolveSeason("Breaking.Bad.S01", 1).isFailure)
    }

    companion object {
        const val SEARCH_MOVIE_INCEPTION = """
            {"page":1,"results":[
              {"id":27205,"title":"Inception","original_title":"Inception",
               "overview":"Cobb...","poster_path":"/poster.jpg","backdrop_path":"/back.jpg",
               "release_date":"2010-07-16","vote_average":8.4,"genre_ids":[28,878]}
            ],"total_results":1}
        """

        const val MOVIE_DETAILS_INCEPTION = """
            {"id":27205,"title":"Inception","overview":"Cobb steals secrets...",
             "poster_path":"/poster.jpg","backdrop_path":"/back.jpg",
             "release_date":"2010-07-16","vote_average":8.4,"runtime":148,
             "genres":[{"id":28,"name":"Action"},{"id":878,"name":"Science-Fiction"}]}
        """

        const val SEARCH_TV_BREAKING_BAD = """
            {"page":1,"results":[
              {"id":1396,"name":"Breaking Bad","original_name":"Breaking Bad",
               "overview":"Walter White...","poster_path":"/bb.jpg","backdrop_path":"/bbb.jpg",
               "first_air_date":"2008-01-20","vote_average":9.5,"genre_ids":[18]}
            ],"total_results":1}
        """

        const val TV_DETAILS_BREAKING_BAD = """
            {"id":1396,"name":"Breaking Bad","overview":"Walter White...",
             "poster_path":"/bb.jpg","backdrop_path":"/bbb.jpg",
             "first_air_date":"2008-01-20","vote_average":9.5,
             "genres":[{"id":18,"name":"Drama"}]}
        """

        const val SEASON_5_BREAKING_BAD = """
            {"id":3577,"season_number":5,"episodes":[
              {"id":62160,"episode_number":13,"name":"To'hajiilee","overview":"Hank...","still_path":null},
              {"id":62161,"episode_number":14,"name":"Ozymandias","overview":"Walt loses...","still_path":null},
              {"id":62162,"episode_number":15,"name":"Granite State","overview":"Walt hides...","still_path":null}
            ]}
        """
    }
}
