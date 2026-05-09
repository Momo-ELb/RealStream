package be.streaming.realstream.core.metadata.repository

import be.streaming.realstream.core.data.local.dao.MetadataCacheDao
import be.streaming.realstream.core.data.local.entity.MetadataCacheEntity
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.metadata.api.TmdbApiService
import be.streaming.realstream.core.metadata.dto.TmdbMovieDto
import be.streaming.realstream.core.metadata.dto.TmdbSearchResponse
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class TmdbMetadataRepositoryCacheTest {

    private val api: TmdbApiService = mockk(relaxed = true)
    private val cacheDao: MetadataCacheDao = mockk(relaxed = true)
    private val repository = TmdbMetadataRepositoryImpl(api = api, cacheDao = cacheDao)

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
        coEvery { cacheDao.get("Inception.mkv") } returns freshMovieEntity()

        val result = repository.resolveMetadata("Inception.mkv")

        // Cache hit: result must be a Movie with the cached title
        assertNotNull(result)
        assertTrue(result is MediaMetadata.Movie)

        // No network calls should have been made
        coVerify(exactly = 0) { api.searchMovie(any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.getMovieDetails(any(), any()) }
    }

    @Test
    fun `calls network and upserts when cache miss`() = runTest {
        // Cache miss
        coEvery { cacheDao.get("Inception.mkv") } returns null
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
        coEvery { cacheDao.get("Inception.mkv") } returns expiredEntity
        coEvery { api.searchMovie(any(), any(), any(), any()) } returns emptyMovieSearchResponse()

        repository.resolveMetadata("Inception.mkv")

        // Expired cache must trigger a network call
        coVerify(exactly = 1) { api.searchMovie(any(), any(), any(), any()) }
    }

    @Test
    fun `cache hit for type none returns null without network call`() = runTest {
        // "none" entity within TTL means the last network call found nothing
        val noneEntity = MetadataCacheEntity(
            filename = "Unknown.avi",
            type = "none",
            title = null,
            overview = null,
            posterUrl = null,
            backdropUrl = null,
            releaseYear = null,
            rating = null,
            genres = null,
            runtimeMinutes = null,
            seasonNumber = null,
            episodeNumber = null,
            episodeTitle = null,
            episodeOverview = null,
            cachedAt = System.currentTimeMillis()
        )
        coEvery { cacheDao.get("Unknown.avi") } returns noneEntity

        val result = repository.resolveMetadata("Unknown.avi")

        // type "none" deserialises to null
        assertNull(result)
        // No network calls
        coVerify(exactly = 0) { api.searchMovie(any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.searchTv(any(), any(), any(), any()) }
    }

    @Test
    fun `caches null network result as none type`() = runTest {
        // Cache miss for this filename
        coEvery { cacheDao.get("Random.Unknown.avi") } returns null
        // API returns empty results → resolveMovie returns null
        coEvery { api.searchMovie(any(), any(), any(), any()) } returns emptyMovieSearchResponse()

        repository.resolveMetadata("Random.Unknown.avi")

        // The null result must be persisted with type = "none"
        coVerify {
            cacheDao.upsert(match { entity -> entity.type == "none" })
        }
    }
}
