package be.streaming.realstream.core.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import be.streaming.realstream.core.data.local.entity.FavoriteEntity
import be.streaming.realstream.core.data.local.entity.MetadataCacheEntity
import be.streaming.realstream.core.data.local.entity.TorrentEntity
import be.streaming.realstream.core.data.local.entity.WatchHistoryEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Non-regression test for the Room schema post-migration AGP/KSP2.
 *
 * Objective: open an in-memory DB, access every DAO, and perform one
 * insert + read per DAO. A KSP2 or Room 2.6 → 2.7 schema break will
 * surface here as a compile error or a Room schema mismatch exception.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RoomSchemaRegressionTest {

    private lateinit var db: RealStreamDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            RealStreamDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `given in-memory db when database opens then all four DAOs are accessible`() {
        assertNotNull(db.torrentDao())
        assertNotNull(db.watchHistoryDao())
        assertNotNull(db.metadataCacheDao())
        assertNotNull(db.favoriteDao())
    }

    @Test
    fun `given torrentDao when insert then getById returns entity`() = runTest {
        val entity = TorrentEntity(
            id = "reg-t1",
            hash = "aabbcc",
            filename = "RegressionMovie.mkv",
            bytes = 2_000_000L,
            status = "DOWNLOADED",
            progress = 100,
            seeders = 0,
            speed = 0L,
            added = "2026-01-01T00:00:00Z",
            links = "https://cdn.rd.com/file1"
        )
        db.torrentDao().insertAll(listOf(entity))

        val result = db.torrentDao().getById("reg-t1")
        assertNotNull(result)
        assertEquals("reg-t1", result!!.id)
        assertEquals("aabbcc", result.hash)
        assertEquals("RegressionMovie.mkv", result.filename)
        assertEquals(2_000_000L, result.bytes)
        assertEquals("DOWNLOADED", result.status)
        assertEquals(100, result.progress)
    }

    @Test
    fun `given watchHistoryDao when upsert then getByLink returns entity`() = runTest {
        val entity = WatchHistoryEntity(
            fileLink = "https://cdn.rd.com/regression.mkv",
            torrentId = "reg-t2",
            filename = "RegressionEpisode.mkv",
            positionMs = 120_000L,
            durationMs = 3_600_000L,
            watchedAt = 1_700_000_000L
        )
        db.watchHistoryDao().upsert(entity)

        val result = db.watchHistoryDao().getByLink("https://cdn.rd.com/regression.mkv")
        assertNotNull(result)
        assertEquals("reg-t2", result!!.torrentId)
        assertEquals(120_000L, result.positionMs)
        assertEquals(3_600_000L, result.durationMs)
        assertEquals(3, result.progressPercent)
    }

    @Test
    fun `given metadataCacheDao when upsert then get returns entity with all fields`() = runTest {
        val entity = MetadataCacheEntity(
            filename = "RegressionFilm.mkv",
            type = "movie",
            title = "Regression Film",
            overview = "A film about regressions.",
            posterUrl = "https://img.tmdb.org/p.jpg",
            backdropUrl = "https://img.tmdb.org/b.jpg",
            releaseYear = 2026,
            rating = 7.5,
            genres = "Drama,Thriller",
            runtimeMinutes = 120,
            seasonNumber = null,
            episodeNumber = null,
            episodeTitle = null,
            episodeOverview = null,
            cachedAt = 1_700_000_000L
        )
        db.metadataCacheDao().upsert(entity)

        val result = db.metadataCacheDao().get("RegressionFilm.mkv")
        assertNotNull(result)
        assertEquals("Regression Film", result!!.title)
        assertEquals("movie", result.type)
        assertEquals(2026, result.releaseYear)
        assertEquals(7.5, result.rating)
        assertEquals("Drama,Thriller", result.genres)
        assertEquals(120, result.runtimeMinutes)
        assertNull(result.seasonNumber)
        assertEquals(1_700_000_000L, result.cachedAt)
    }

    @Test
    fun `given favoriteDao when insert then it is listed`() = runTest {
        val entity = FavoriteEntity(
            torrentId = "reg-fav1",
            filename = "RegressionFavorite.mkv",
            addedAt = 1_700_000_000L
        )
        db.favoriteDao().insert(entity)

        assertEquals(listOf(entity), db.favoriteDao().observeAll().first())
    }

    @Test
    fun `given favoriteDao when delete then it is gone`() = runTest {
        val entity = FavoriteEntity(
            torrentId = "reg-fav2",
            filename = "ToDelete.mkv",
            addedAt = 1_700_000_000L
        )
        db.favoriteDao().insert(entity)
        db.favoriteDao().delete(listOf("reg-fav2"))

        assertEquals(emptyList<FavoriteEntity>(), db.favoriteDao().observeAll().first())
    }

    @Test
    fun `given torrentDao when clearAll then getById returns null`() = runTest {
        val entity = TorrentEntity(
            id = "reg-t3",
            hash = "ff00ff",
            filename = "ToErase.mkv",
            bytes = 1L,
            status = "DOWNLOADING",
            progress = 10,
            seeders = 3,
            speed = 512L,
            added = "2026-05-10T00:00:00Z",
            links = ""
        )
        db.torrentDao().insertAll(listOf(entity))
        db.torrentDao().clearAll()

        assertNull(db.torrentDao().getById("reg-t3"))
    }
}
