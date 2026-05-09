package be.streaming.realstream.core.data.local.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import be.streaming.realstream.core.data.local.RealStreamDatabase
import be.streaming.realstream.core.data.local.entity.FavoriteEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class FavoriteDaoTest {

    private lateinit var db: RealStreamDatabase
    private lateinit var dao: FavoriteDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            RealStreamDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.favoriteDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `insert then observeAll emits the entry`() = runTest {
        dao.insert(FavoriteEntity(torrentId = "t1", filename = "Movie.mkv", addedAt = 1000L))

        val result = dao.observeAll().first()
        assertEquals(1, result.size)
        assertEquals("t1", result[0].torrentId)
        assertEquals("Movie.mkv", result[0].filename)
    }

    @Test
    fun `observeAll returns empty list initially`() = runTest {
        val result = dao.observeAll().first()
        assertTrue(result.isEmpty())
    }

    @Test
    fun `insert with IGNORE does not overwrite existing entry`() = runTest {
        // Insert original entry
        dao.insert(FavoriteEntity(torrentId = "t1", filename = "Original.mkv", addedAt = 1000L))
        // Attempt to insert with same torrentId but different filename
        dao.insert(FavoriteEntity(torrentId = "t1", filename = "Overwrite.mkv", addedAt = 2000L))

        val result = dao.observeAll().first()
        // IGNORE strategy: only 1 entry with the original data
        assertEquals(1, result.size)
        assertEquals("Original.mkv", result[0].filename)
        assertEquals(1000L, result[0].addedAt)
    }

    @Test
    fun `delete removes entry`() = runTest {
        dao.insert(FavoriteEntity(torrentId = "t1", filename = "Movie.mkv", addedAt = 1000L))
        dao.delete("t1")

        val result = dao.observeAll().first()
        assertTrue(result.isEmpty())
    }

    @Test
    fun `delete non-existent entry does not throw`() = runTest {
        // Should complete without exception even if no row exists
        dao.delete("ghost")

        val result = dao.observeAll().first()
        assertTrue(result.isEmpty())
    }

    @Test
    fun `exists returns 1 when present`() = runTest {
        dao.insert(FavoriteEntity(torrentId = "t1", filename = "Movie.mkv", addedAt = 1000L))

        val count = dao.exists("t1")
        assertEquals(1, count)
    }

    @Test
    fun `exists returns 0 when absent`() = runTest {
        val count = dao.exists("ghost")
        assertEquals(0, count)
    }

    @Test
    fun `observeIds emits torrentId of inserted entries`() = runTest {
        dao.insert(FavoriteEntity(torrentId = "t1", filename = "Movie.mkv", addedAt = 1000L))
        dao.insert(FavoriteEntity(torrentId = "t2", filename = "Series.mkv", addedAt = 2000L))

        val ids = dao.observeIds().first()
        assertEquals(2, ids.size)
        assertTrue(ids.contains("t1"))
        assertTrue(ids.contains("t2"))
    }

    @Test
    fun `observeAll orders by addedAt DESC`() = runTest {
        // Insert older first, then newer
        dao.insert(FavoriteEntity(torrentId = "t1", filename = "Older.mkv", addedAt = 1000L))
        dao.insert(FavoriteEntity(torrentId = "t2", filename = "Newer.mkv", addedAt = 2000L))

        val result = dao.observeAll().first()
        // Newest addedAt should appear first
        assertEquals("t2", result[0].torrentId)
        assertEquals("t1", result[1].torrentId)
    }
}
