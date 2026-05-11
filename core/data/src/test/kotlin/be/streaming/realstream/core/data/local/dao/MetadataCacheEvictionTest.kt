package be.streaming.realstream.core.data.local.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import be.streaming.realstream.core.data.local.RealStreamDatabase
import be.streaming.realstream.core.data.local.entity.MetadataCacheEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Non-regression tests for MetadataCacheDao eviction behaviour.
 *
 * Context for migration: Room 2.7+ can change how REPLACE conflict strategy
 * interacts with nullable fields and primary keys. These tests validate that:
 *   1. An upsert on an existing key truly replaces all fields (not a partial update)
 *   2. Cache entries identified as "stale" (old cachedAt) can be overwritten
 *   3. The DAO correctly differentiates entries by filename (primary key)
 *   4. Nulls survive a round-trip (no accidental NOT NULL constraint introduced)
 *
 * Note: MetadataCacheDao has no evictExpired() method — eviction is done by
 * the caller comparing cachedAt against a TTL. These tests simulate that
 * pattern by verifying the REPLACE behaviour that eviction relies on.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MetadataCacheEvictionTest {

    private lateinit var db: RealStreamDatabase
    private lateinit var dao: MetadataCacheDao

    private fun movieEntry(
        filename: String = "Movie.mkv",
        title: String? = "A Movie",
        cachedAt: Long = 1_000_000L
    ) = MetadataCacheEntity(
        filename = filename,
        type = "movie",
        title = title,
        overview = "Synopsis.",
        posterUrl = "https://img/p.jpg",
        backdropUrl = null,
        releaseYear = 2020,
        rating = 7.0,
        genres = "Action",
        runtimeMinutes = 90,
        seasonNumber = null,
        episodeNumber = null,
        episodeTitle = null,
        episodeOverview = null,
        cachedAt = cachedAt
    )

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            RealStreamDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.metadataCacheDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `given stale entry when upsert with newer cachedAt then cachedAt is updated`() = runTest {
        dao.upsert(movieEntry(cachedAt = 1_000L))
        dao.upsert(movieEntry(cachedAt = 9_000_000L))

        val result = dao.get("Movie.mkv")
        assertNotNull(result)
        assertEquals(9_000_000L, result!!.cachedAt)
    }

    @Test
    fun `given stale entry when upsert with different title then title is replaced`() = runTest {
        dao.upsert(movieEntry(title = "Old Title", cachedAt = 1_000L))
        dao.upsert(movieEntry(title = "Refreshed Title", cachedAt = 9_000_000L))

        val result = dao.get("Movie.mkv")
        assertEquals("Refreshed Title", result!!.title)
    }

    @Test
    fun `given cached entry with old timestamp when caller checks staleness then cachedAt allows TTL comparison`() = runTest {
        val ttlMs = 3_600_000L
        val nowMs = 10_000_000L
        val staleTimestamp = nowMs - ttlMs - 1L

        dao.upsert(movieEntry(cachedAt = staleTimestamp))

        val result = dao.get("Movie.mkv")!!
        val isStale = (nowMs - result.cachedAt) > ttlMs
        assertEquals(true, isStale)
    }

    @Test
    fun `given fresh entry when caller checks staleness then entry is not stale`() = runTest {
        val ttlMs = 3_600_000L
        val nowMs = 10_000_000L
        val freshTimestamp = nowMs - 60_000L

        dao.upsert(movieEntry(cachedAt = freshTimestamp))

        val result = dao.get("Movie.mkv")!!
        val isStale = (nowMs - result.cachedAt) > ttlMs
        assertEquals(false, isStale)
    }

    @Test
    fun `given two entries with different filenames when upsert one then the other is unchanged`() = runTest {
        dao.upsert(movieEntry(filename = "Alpha.mkv", cachedAt = 1_000L))
        dao.upsert(movieEntry(filename = "Beta.mkv", cachedAt = 2_000L))
        dao.upsert(movieEntry(filename = "Alpha.mkv", cachedAt = 9_000_000L))

        val alpha = dao.get("Alpha.mkv")!!
        val beta = dao.get("Beta.mkv")!!
        assertEquals(9_000_000L, alpha.cachedAt)
        assertEquals(2_000L, beta.cachedAt)
    }

    @Test
    fun `given entry with all nullable fields null when upsert then get returns nulls intact`() = runTest {
        val sparse = MetadataCacheEntity(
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
            cachedAt = 500L
        )
        dao.upsert(sparse)

        val result = dao.get("Unknown.avi")!!
        assertNull(result.title)
        assertNull(result.overview)
        assertNull(result.posterUrl)
        assertNull(result.rating)
        assertNull(result.seasonNumber)
        assertNull(result.episodeNumber)
    }

    @Test
    fun `given tvshow entry when upsert then episode fields are preserved`() = runTest {
        val episode = MetadataCacheEntity(
            filename = "Show.S01E03.mkv",
            type = "tvshow",
            title = "Show Title",
            overview = "Series overview.",
            posterUrl = "https://img/s.jpg",
            backdropUrl = null,
            releaseYear = 2022,
            rating = 8.1,
            genres = "Drama",
            runtimeMinutes = null,
            seasonNumber = 1,
            episodeNumber = 3,
            episodeTitle = "Episode Three",
            episodeOverview = "Episode synopsis.",
            cachedAt = 5_000_000L
        )
        dao.upsert(episode)

        val result = dao.get("Show.S01E03.mkv")!!
        assertEquals(1, result.seasonNumber)
        assertEquals(3, result.episodeNumber)
        assertEquals("Episode Three", result.episodeTitle)
        assertEquals("Episode synopsis.", result.episodeOverview)
    }

    @Test
    fun `given upsert twice on same key when get then only latest version exists`() = runTest {
        val v1 = movieEntry(title = "Version 1", cachedAt = 1_000L)
        val v2 = movieEntry(title = "Version 2", cachedAt = 2_000L)
        dao.upsert(v1)
        dao.upsert(v2)

        val result = dao.get("Movie.mkv")!!
        assertEquals("Version 2", result.title)
        assertNotEquals(1_000L, result.cachedAt)
    }
}
