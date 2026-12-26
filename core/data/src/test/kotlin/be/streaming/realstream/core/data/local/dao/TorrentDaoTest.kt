package be.streaming.realstream.core.data.local.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import be.streaming.realstream.core.data.local.RealStreamDatabase
import be.streaming.realstream.core.data.local.entity.TorrentEntity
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TorrentDaoTest {

    private lateinit var db: RealStreamDatabase
    private lateinit var dao: TorrentDao

    private val entity1 = TorrentEntity(
        id = "t1", hash = "abc", filename = "Movie.mkv",
        bytes = 1_000_000L, status = "DOWNLOADED", progress = 100,
        seeders = 0, speed = 0, added = "2026-01-01T10:00:00Z", links = "https://link1"
    )
    private val entity2 = TorrentEntity(
        id = "t2", hash = "def", filename = "Series.S01E01.mkv",
        bytes = 500_000L, status = "DOWNLOADING", progress = 45,
        seeders = 5, speed = 1024, added = "2026-01-02T10:00:00Z", links = "https://link2"
    )

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            RealStreamDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.torrentDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `insertAll then getById returns correct entity`() = runTest {
        dao.insertAll(listOf(entity1, entity2))

        val result = dao.getById("t1")
        assertNotNull(result)
        assertEquals("Movie.mkv", result!!.filename)
        assertEquals("DOWNLOADED", result.status)
        assertEquals(100, result.progress)
    }

    @Test
    fun `getById returns null when id does not exist`() = runTest {
        dao.insertAll(listOf(entity1))

        val result = dao.getById("unknown_id")
        assertNull(result)
    }

    @Test
    fun `insertAll with REPLACE strategy overwrites existing entity`() = runTest {
        dao.insertAll(listOf(entity1))

        val updated = entity1.copy(filename = "Movie.UPDATED.mkv", progress = 50)
        dao.insertAll(listOf(updated))

        val result = dao.getById("t1")
        assertEquals("Movie.UPDATED.mkv", result!!.filename)
        assertEquals(50, result.progress)
    }

    @Test
    fun `clearAll removes all rows`() = runTest {
        dao.insertAll(listOf(entity1, entity2))
        dao.clearAll()

        assertNull(dao.getById("t1"))
        assertNull(dao.getById("t2"))
    }

    @Test
    fun `clearAll on empty table does not throw`() = runTest {
        dao.clearAll()
        assertNull(dao.getById("t1"))
    }

    @Test
    fun `insertAll with multiple entities stores all correctly`() = runTest {
        dao.insertAll(listOf(entity1, entity2))

        assertEquals("Movie.mkv", dao.getById("t1")!!.filename)
        assertEquals("Series.S01E01.mkv", dao.getById("t2")!!.filename)
    }

    @Test
    fun `links stored and retrieved as comma-separated string`() = runTest {
        val withLinks = entity1.copy(links = "https://link1,https://link2,https://link3")
        dao.insertAll(listOf(withLinks))

        val result = dao.getById("t1")
        assertEquals("https://link1,https://link2,https://link3", result!!.links)
    }

    @Test
    fun `the library follows the table, the latest arrival first`() = runTest {
        dao.insertAll(listOf(entity1, entity2))
        assertEquals(listOf("t2", "t1"), dao.observeAll().first().map { it.id })
    }

    @Test
    fun `what the last update did not rewrite is removed`() = runTest {
        dao.insertAll(listOf(entity1.copy(cachedAt = 10), entity2.copy(cachedAt = 20)))
        dao.deleteCachedBefore(20)
        assertEquals(listOf("t2"), dao.observeAll().first().map { it.id })
    }
}
