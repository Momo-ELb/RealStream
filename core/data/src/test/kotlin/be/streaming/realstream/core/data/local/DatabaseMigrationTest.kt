package be.streaming.realstream.core.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import be.streaming.realstream.core.data.local.RealStreamDatabase.Companion.withMigrationPolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Une mise à jour de l'app garde les favoris et la reprise de lecture, depuis chaque schéma publié.
 * Les schémas exportés par Room sont dans `core/data/schemas` et se commitent avec le code.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), RealStreamDatabase::class.java)

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var db: RealStreamDatabase? = null

    @After
    fun tearDown() {
        db?.close()
        context.deleteDatabase(NAME)
    }

    private fun openAsApp(): RealStreamDatabase =
        Room.databaseBuilder(context, RealStreamDatabase::class.java, NAME)
            .withMigrationPolicy()
            .allowMainThreadQueries()
            .build()
            .also { db = it }

    private fun publishedSchemas(): List<Int> =
        File("schemas/${RealStreamDatabase::class.java.name}").listFiles().orEmpty()
            .mapNotNull { it.nameWithoutExtension.toIntOrNull() }
            .filter { it !in RealStreamDatabase.UNPUBLISHED_VERSIONS }
            .sorted()

    @Test
    fun `current schema is exported and committed`() {
        val current = openAsApp().openHelper.readableDatabase.version
        assertTrue("Schéma $current absent de core/data/schemas : ${publishedSchemas()}", current in publishedSchemas())
    }

    @Test
    fun `favorites and watch progress survive the update from every published schema`() = runTest {
        assertTrue(FIRST_PUBLISHED in publishedSchemas())
        publishedSchemas().forEach { version ->
            helper.createDatabase(NAME, version).use { old ->
                old.execSQL("INSERT INTO favorites (torrentId, filename, addedAt) VALUES ('T1', 'Film.mkv', 1)")
                old.execSQL(
                    "INSERT INTO watch_history (fileLink, torrentId, filename, positionMs, durationMs, watchedAt) " +
                        "VALUES ('https://rd/1', 'T1', 'Film.mkv', 1000, 9000, 1)"
                )
            }

            val updated = openAsApp()
            assertEquals("favori perdu depuis le schéma $version", listOf("T1"), updated.favoriteDao().observeAll().first().map { it.torrentId })
            val film = updated.watchHistoryDao().getByLink("https://rd/1")
            assertEquals(1000L, film?.positionMs)
            assertEquals("Ses sous-titres n'étaient pas décalés", 0L, film?.subtitleDelayMs)
            updated.close()
            context.deleteDatabase(NAME)
        }
    }

    @Test
    fun `a database from a never published schema is recreated without crashing`() {
        val file = context.getDatabasePath(NAME).apply { parentFile!!.mkdirs() }
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null).use {
            it.execSQL("CREATE TABLE torrents (id TEXT PRIMARY KEY)")
            it.version = 2
        }
        assertNotNull(openAsApp().openHelper.readableDatabase)
    }

    private companion object {
        const val NAME = "migration-test.db"
        const val FIRST_PUBLISHED = 3
    }
}
