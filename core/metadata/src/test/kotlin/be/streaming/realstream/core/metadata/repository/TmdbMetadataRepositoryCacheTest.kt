package be.streaming.realstream.core.metadata.repository

import be.streaming.realstream.core.data.local.dao.MetadataCacheDao
import be.streaming.realstream.core.data.local.entity.MetadataCacheEntity
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.metadata.api.TmdbApiService
import be.streaming.realstream.core.metadata.dto.TmdbMovieDto
import be.streaming.realstream.core.metadata.dto.TmdbSearchResponse
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class TmdbMetadataRepositoryCacheTest {

    private val api: TmdbApiService = mockk(relaxed = true)
    private val cacheDao: MetadataCacheDao = mockk(relaxed = true)
    private val preferences: PlayerPreferenceRepository = mockk { every { getLanguage() } returns flowOf("fr") }
    private val repository = TmdbMetadataRepositoryImpl(api, cacheDao, preferences)

    /** Base "movie" cache entity with a fresh cachedAt (within TTL). */
    private fun freshMovieEntity(filename: String = "Inception.mkv"): MetadataCacheEntity =
        MetadataCacheEntity(
            filename = filename,
            type = "movie",
            title = "Inception",
            overview = null,
            posterUrl = "https://img/p.jpg",
            backdropUrl = null,
            releaseYear = 2010,
            rating = 8.4,
            genres = "Action",
            runtimeMinutes = 148,
            seasonNumber = null,
            episodeNumber = null,
            episodeTitle = null,
            episodeOverview = null,
            cachedAt = System.currentTimeMillis()
        )

    /** An empty TMDB search response (no results). */
    private fun emptyMovieSearchResponse(): Response<TmdbSearchResponse<TmdbMovieDto>> =
        Response.success(TmdbSearchResponse(page = 1, results = emptyList(), totalResults = 0))

    @Test
    fun `returns cached movie without network call when within TTL`() = runTest {
        coEvery { cacheDao.get("fr:Inception.mkv") } returns freshMovieEntity()

        val result = repository.resolveMetadata("Inception.mkv").getOrThrow()

        // Cache hit: result must be a Movie with the cached title
        assertNotNull(result)
        assertTrue(result is MediaMetadata.Movie)

        // No network calls should have been made
        coVerify(exactly = 0) { api.searchMovie(any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.getMovieDetails(any(), any()) }
    }

    @Test
    fun `each language has its own entry`() = runTest {
        coEvery { cacheDao.get("fr:Inception.mkv") } returns freshMovieEntity()
        coEvery { cacheDao.get("nl:Inception.mkv") } returns null
        coEvery { api.searchMovie(any(), any(), any(), any()) } returns emptyMovieSearchResponse()
        every { preferences.getLanguage() } returns flowOf("nl")

        repository.resolveMetadata("Inception.mkv")

        coVerify(exactly = 1) { api.searchMovie(any(), any(), "nl", any()) }
        coVerify { cacheDao.upsert(match { it.filename == "nl:Inception.mkv" }) }
    }

    @Test
    fun `calls network and upserts when cache miss`() = runTest {
        // Cache miss
        coEvery { cacheDao.get("fr:Inception.mkv") } returns null
        // API returns empty results (network call happens, null result is cached)
        coEvery { api.searchMovie(any(), any(), any(), any()) } returns emptyMovieSearchResponse()

        repository.resolveMetadata("Inception.mkv")

        // Must have attempted a network search
        coVerify(exactly = 1) { api.searchMovie(any(), any(), any(), any()) }
        // Must have persisted the (null) result to cache
        coVerify(exactly = 1) { cacheDao.upsert(any()) }
    }

    @Test
    fun `calls network when cache entry is expired`() = runTest {
        // Expired entry: cachedAt = 0L means TTL has long passed
        val expiredEntity = freshMovieEntity().copy(cachedAt = 0L)
        coEvery { cacheDao.get("fr:Inception.mkv") } returns expiredEntity
        coEvery { api.searchMovie(any(), any(), any(), any()) } returns emptyMovieSearchResponse()

        repository.resolveMetadata("Inception.mkv")

        // Expired cache must trigger a network call
        coVerify(exactly = 1) { api.searchMovie(any(), any(), any(), any()) }
    }

    /** Entrée « titre inconnu », telle que l'app l'écrit ([type] « none » jusqu'à la 1.1.1). */
    private fun unknownTitleEntity(type: String) =
        freshMovieEntity("Unknown.avi").copy(type = type, title = null, posterUrl = null)

    @Test
    fun `cached unknown title returns null without network call`() = runTest {
        coEvery { cacheDao.get("fr:Unknown.avi") } returns unknownTitleEntity("not_found")

        assertNull(repository.resolveMetadata("Unknown.avi").getOrThrow())

        coVerify(exactly = 0) { api.searchMovie(any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.searchTv(any(), any(), any(), any()) }
    }

    @Test
    fun `none entry of an older version is asked again, it may come from an outage`() = runTest {
        coEvery { cacheDao.get("fr:Unknown.avi") } returns unknownTitleEntity("none")
        coEvery { api.searchMovie(any(), any(), any(), any()) } returns emptyMovieSearchResponse()

        repository.resolveMetadata("Unknown.avi")

        coVerify(exactly = 1) { api.searchMovie(any(), any(), any(), any()) }
    }

    @Test
    fun `unknown title is cached`() = runTest {
        coEvery { cacheDao.get("fr:Random.Unknown.avi") } returns null
        coEvery { api.searchMovie(any(), any(), any(), any()) } returns emptyMovieSearchResponse()

        assertNull(repository.resolveMetadata("Random.Unknown.avi").getOrThrow())

        coVerify { cacheDao.upsert(match { entity -> entity.type == "not_found" }) }
    }

    @Test
    fun `an outage or a refused key is never cached`() = runTest {
        coEvery { cacheDao.get("fr:Inception.mkv") } returns null
        coEvery { api.searchMovie(any(), any(), any(), any()) } returns
            Response.error(401, """{"status_code":7}""".toResponseBody()) andThenThrows IOException("hors ligne")

        repeat(2) { assertTrue(repository.resolveMetadata("Inception.mkv").isFailure) }

        coVerify(exactly = 0) { cacheDao.upsert(any()) }
    }
}
