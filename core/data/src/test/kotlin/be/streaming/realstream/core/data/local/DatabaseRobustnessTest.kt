package be.streaming.realstream.core.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import be.streaming.realstream.core.data.local.entity.FavoriteEntity
import be.streaming.realstream.core.data.local.entity.WatchHistoryEntity
import be.streaming.realstream.core.data.repository.FavoriteRepositoryImpl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Base sur disque, comme dans l'app : persistance, noms piégés, accès simultanés, intégrité du fichier SQLite. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DatabaseRobustnessTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: RealStreamDatabase

    @Before
    fun setUp() {
        db = open()
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(NAME)
    }

    private fun open() = Room.databaseBuilder(context, RealStreamDatabase::class.java, NAME).build()

    private fun history(link: String, position: Long, duration: Long = 1_000, watchedAt: Long = 0) =
        WatchHistoryEntity(link, "T", "f.mkv", position, duration, watchedAt)

    @Test
    fun `data is still there after the app restarts`() = runBlocking {
        db.favoriteDao().insert(FavoriteEntity("T1", "Film.mkv", 1))
        db.watchHistoryDao().upsert(history("link", 500))
        db.close()

        db = open()
        assertEquals(listOf("T1"), db.favoriteDao().observeIds().first())
        assertEquals(500L, db.watchHistoryDao().getByLink("link")?.positionMs)
    }

    @Test
    fun `hostile file names are stored as plain text`() = runBlocking {
        val names = listOf(
            "'; DROP TABLE favorites; --",
            "\" OR \"1\"=\"1",
            "Amélie 100% %s _ \\ / 🎬 فيلم Фильм.mkv",
            "a".repeat(5_000)
        )
        val repository = FavoriteRepositoryImpl(db.favoriteDao())
        names.forEach { repository.toggle(it, it) }

        assertEquals(names.toSet(), repository.observeFavoriteIds().first())
        assertEquals(names.toSet(), repository.observeFavorites().first().map { it.filename }.toSet())

        // Retirer le nom piégé ne retire que lui
        repository.toggle(names[1], names[1])
        assertEquals(names.toSet() - names[1], repository.observeFavoriteIds().first())
    }

    @Test
    fun `simultaneous writes keep every row and a healthy file`() = runBlocking {
        (1..100).map { i ->
            async(Dispatchers.IO) {
                db.watchHistoryDao().upsert(history("link$i", i.toLong(), watchedAt = i.toLong()))
                db.watchHistoryDao().upsert(history("shared", i.toLong()))
                db.favoriteDao().insert(FavoriteEntity("T$i", "f$i.mkv", i.toLong()))
            }
        }.awaitAll()

        assertEquals(100, db.favoriteDao().observeIds().first().size)
        assertTrue((1..100).all { db.watchHistoryDao().getByLink("link$it") != null })
        db.openHelper.readableDatabase.query("PRAGMA integrity_check").use {
            assertTrue(it.moveToFirst())
            assertEquals("ok", it.getString(0))
        }
    }

    @Test
    fun `continue watching keeps the 10 latest unfinished videos`() = runBlocking {
        val dao = db.watchHistoryDao()
        dao.upsert(history("finished", 950, watchedAt = 99))
        dao.upsert(history("not started", 0, watchedAt = 98))
        dao.upsert(history("unknown duration", 10, duration = 0, watchedAt = 97))
        (1..12).forEach { dao.upsert(history("v$it", 100, watchedAt = it.toLong())) }

        assertEquals((12 downTo 3).map { "v$it" }, dao.observeRecentInProgress().first().map { it.fileLink })
    }

    @Test
    fun `deleting progress only touches that video`() = runBlocking {
        val dao = db.watchHistoryDao()
        dao.upsert(history("a", 1))
        dao.upsert(history("b", 2))
        dao.deleteByLink("a")
        assertNull(dao.getByLink("a"))
        assertEquals(2L, dao.getByLink("b")?.positionMs)
    }

    private companion object {
        const val NAME = "robustness-test.db"
    }
}
