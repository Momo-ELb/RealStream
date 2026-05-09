package be.streaming.realstream.core.data.local.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import be.streaming.realstream.core.data.local.RealStreamDatabase
import be.streaming.realstream.core.data.local.entity.MetadataCacheEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MetadataCacheDaoTest {

    private lateinit var db: RealStreamDatabase
    private lateinit var dao: MetadataCacheDao

    /** Reusable base entity for type "movie". */
    private val movieEntity = MetadataCacheEntity(
        filename = "Inception.mkv",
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
        cachedAt = 1_000_000L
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
    fun `get returns null when cache is empty`() = runTest {
        val result = dao.get("Inception.mkv")
        assertNull(result)
    }

    @Test
    fun `upsert then get returns stored entity`() = runTest {
        dao.upsert(movieEntity)

        val result = dao.get("Inception.mkv")
        assertEquals("Inception.mkv", result!!.filename)
        assertEquals("movie", result.type)
        assertEquals("Inception", result.title)
        assertEquals(2010, result.releaseYear)
        assertEquals(8.4, result.rating)
        assertEquals(148, result.runtimeMinutes)
        assertEquals("Action", result.genres)
        assertEquals(1_000_000L, result.cachedAt)
    }

    @Test
    fun `upsert replaces existing entry on same filename`() = runTest {
        dao.upsert(movieEntity)
        // Upsert with the same filename but updated cachedAt and different title
        val updated = movieEntity.copy(title = "Inception Updated", cachedAt = 2_000_000L)
        dao.upsert(updated)

        val result = dao.get("Inception.mkv")
        // REPLACE strategy: the second upsert wins
        assertEquals("Inception Updated", result!!.title)
        assertEquals(2_000_000L, result.cachedAt)
    }

    @Test
    fun `get by different key returns null`() = runTest {
        dao.upsert(movieEntity) // stored under "Inception.mkv"

        val result = dao.get("file2.mkv")
        assertNull(result)
    }

    @Test
    fun `upsert with type none — get returns entity with type none`() = runTest {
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
            cachedAt = 500L
        )
        dao.upsert(noneEntity)

        val result = dao.get("Unknown.avi")
        assertEquals("none", result!!.type)
        assertNull(result.title)
        assertNull(result.posterUrl)
    }
}
