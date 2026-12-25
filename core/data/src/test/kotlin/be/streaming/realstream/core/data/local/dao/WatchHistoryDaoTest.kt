package be.streaming.realstream.core.data.local.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import be.streaming.realstream.core.data.local.RealStreamDatabase
import be.streaming.realstream.core.data.local.entity.WatchHistoryEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WatchHistoryDaoTest {

    private lateinit var db: RealStreamDatabase
    private lateinit var dao: WatchHistoryDao

    private val entry1 = WatchHistoryEntity(
        fileLink = "https://rd.com/file1.mkv",
        torrentId = "t1",
        filename = "Movie.mkv",
        positionMs = 3_600_000L,
        durationMs = 7_200_000L
    )
    private val entry2 = WatchHistoryEntity(
        fileLink = "https://rd.com/file2.mkv",
        torrentId = "t2",
        filename = "Episode.mkv",
        positionMs = 0L,
        durationMs = 2_700_000L
    )

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            RealStreamDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.watchHistoryDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `upsert then getByLink returns correct entry`() = runTest {
        dao.upsert(entry1)

        val result = dao.getByLink("https://rd.com/file1.mkv")
        assertNotNull(result)
        assertEquals("Movie.mkv", result!!.filename)
        assertEquals(3_600_000L, result.positionMs)
        assertEquals(7_200_000L, result.durationMs)
    }

    @Test
    fun `getByLink returns null when link does not exist`() = runTest {
        val result = dao.getByLink("https://rd.com/nonexistent.mkv")
        assertNull(result)
    }

    @Test
    fun `upsert overwrites existing entry with same link`() = runTest {
        dao.upsert(entry1)

        val updated = entry1.copy(positionMs = 5_400_000L)
        dao.upsert(updated)

        val result = dao.getByLink(entry1.fileLink)
        assertEquals(5_400_000L, result!!.positionMs)
    }

    @Test
    fun `deleteByLink removes entry`() = runTest {
        dao.upsert(entry1)
        dao.upsert(entry2)

        dao.deleteByLink(entry1.fileLink)

        assertNull(dao.getByLink(entry1.fileLink))
        assertNotNull(dao.getByLink(entry2.fileLink))
    }

    @Test
    fun `deleteByLink on non-existent link does not throw`() = runTest {
        dao.deleteByLink("https://rd.com/ghost.mkv")
        assertNull(dao.getByLink("https://rd.com/ghost.mkv"))
    }

    @Test
    fun `progressPercent is calculated correctly`() = runTest {
        dao.upsert(entry1)

        val result = dao.getByLink(entry1.fileLink)!!
        assertEquals(50, result.progressPercent)
    }

    @Test
    fun `progressPercent is zero when durationMs is zero`() = runTest {
        val zeroEntry = entry2.copy(positionMs = 1000L, durationMs = 0L)
        dao.upsert(zeroEntry)

        val result = dao.getByLink(zeroEntry.fileLink)!!
        assertEquals(0, result.progressPercent)
    }

    // === observeRecentInProgress ===

    @Test
    fun `observeRecentInProgress returns entries with progress between 1 and 94 percent`() = runTest {
        // 50% → inclus
        dao.upsert(entry1)
        // 0% → exclu (positionMs = 0)
        dao.upsert(entry2)

        val result = dao.observeRecentInProgress().first()
        assertEquals(1, result.size)
        assertEquals(entry1.fileLink, result[0].fileLink)
    }

    @Test
    fun `observeRecentInProgress excludes finished entries at 95 percent or more`() = runTest {
        val finished = WatchHistoryEntity(
            fileLink = "https://rd.com/finished.mkv",
            torrentId = "t3",
            filename = "Finished.mkv",
            positionMs = 9_600_000L,
            durationMs = 10_000_000L // 96%
        )
        dao.upsert(finished)

        val result = dao.observeRecentInProgress().first()
        assertTrue(result.none { it.fileLink == finished.fileLink })
    }

    @Test
    fun `observeRecentInProgress orders by watchedAt descending`() = runTest {
        val older = entry1.copy(watchedAt = 1_000L)
        val newer = WatchHistoryEntity(
            fileLink = "https://rd.com/newer.mkv",
            torrentId = "t4",
            filename = "Newer.mkv",
            positionMs = 1_000_000L,
            durationMs = 5_000_000L,
            watchedAt = 2_000L
        )
        dao.upsert(older)
        dao.upsert(newer)

        val result = dao.observeRecentInProgress().first()
        assertEquals(newer.fileLink, result[0].fileLink)
        assertEquals(older.fileLink, result[1].fileLink)
    }

    @Test
    fun `observeRecentInProgress returns at most 10 entries`() = runTest {
        repeat(15) { i ->
            dao.upsert(
                WatchHistoryEntity(
                    fileLink = "https://rd.com/file$i.mkv",
                    torrentId = "t$i",
                    filename = "File$i.mkv",
                    positionMs = 1_000_000L,
                    durationMs = 5_000_000L,
                    watchedAt = i.toLong()
                )
            )
        }

        val result = dao.observeRecentInProgress().first()
        assertEquals(10, result.size)
    }

    @Test
    fun `observeRecentInProgress returns empty list when no in-progress entries`() = runTest {
        dao.upsert(entry2) // 0% — exclu

        val result = dao.observeRecentInProgress().first()
        assertTrue(result.isEmpty())
    }
}
