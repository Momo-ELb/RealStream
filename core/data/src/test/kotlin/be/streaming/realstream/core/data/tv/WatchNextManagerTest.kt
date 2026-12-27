package be.streaming.realstream.core.data.tv

import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.TvContractCompat.WatchNextPrograms
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.MetadataRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class WatchNextManagerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val metadata: MetadataRepository = mockk { coEvery { resolveMetadata(any()) } returns Result.success(null) }
    private val manager by lazy { WatchNextManager(context, metadata) }
    private lateinit var tv: FakeTvProvider
    private val cards get() = tv.rows.values.toList()

    @Before
    fun setUp() {
        tv = Robolectric.buildContentProvider(FakeTvProvider::class.java).create(TvContractCompat.AUTHORITY).get()
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)
    }

    private fun watched(link: String = "link", positionMs: Long = 600_000L, at: Long = 1L, filename: String = "Film.2020.mkv") =
        WatchHistory(link, "t1", filename, positionMs, durationMs = 6_000_000L, watchedAt = at)

    @Test
    fun `a started video has one card, whose position follows playback`() = runTest {
        manager.upsert(watched(at = 1L))
        manager.upsert(watched(positionMs = 610_000L, at = 2L))
        manager.upsert(watched(link = "autre", at = 3L))

        assertEquals(listOf("link", "autre"), cards.map { it.getAsString(WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID) })
        val card = cards.first()
        assertEquals(610_000, card.getAsInteger(WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS))
        assertEquals(6_000_000, card.getAsInteger(WatchNextPrograms.COLUMN_DURATION_MILLIS))
        assertEquals(2L, card.getAsLong(WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS))
        assertEquals("Le titre a disparu", "Film 2020", card.getAsString(WatchNextPrograms.COLUMN_TITLE))
    }

    @Test
    fun `a phone has no such row`() = runTest {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, false)
        manager.upsert(watched())
        assertTrue(cards.isEmpty())
    }

    @Test
    fun `a video barely opened has no card`() = runTest {
        manager.upsert(watched(positionMs = 20_000L))
        assertTrue(cards.isEmpty())
    }

    @Test
    fun `the card shows the TMDB title and image, and opens the video`() = runTest {
        val launcher = ComponentName(context, "Accueil")
        shadowOf(context.packageManager).apply {
            addActivityIfNotPresent(launcher)
            addIntentFilterForActivity(launcher, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER) })
        }
        coEvery { metadata.resolveMetadata("Serie.S02E05.mkv") } returns Result.success(
            MediaMetadata.TvShow(
                title = "La Série", overview = "Résumé", posterUrl = "https://img/p.jpg", backdropUrl = "https://img/b.jpg",
                releaseYear = 2020, rating = 8.0, genres = emptyList(),
                seasonNumber = 2, episodeNumber = 5, episodeTitle = "Le Titre", episodeOverview = null
            )
        )

        manager.upsert(watched(filename = "Serie.S02E05.mkv"))

        val card = cards.single()
        assertEquals("La Série", card.getAsString(WatchNextPrograms.COLUMN_TITLE))
        assertEquals("Le Titre", card.getAsString(WatchNextPrograms.COLUMN_EPISODE_TITLE))
        assertEquals("https://img/b.jpg", card.getAsString(WatchNextPrograms.COLUMN_POSTER_ART_URI))
        assertEquals(WatchNextPrograms.TYPE_TV_EPISODE, card.getAsInteger(WatchNextPrograms.COLUMN_TYPE))
        val intent = Intent.parseUri(card.getAsString(WatchNextPrograms.COLUMN_INTENT_URI), Intent.URI_INTENT_SCHEME)
        assertEquals(launcher, intent.component)
        assertEquals("link", intent.getStringExtra(WatchNextManager.EXTRA_PLAY_LINK))
    }

    @Test
    fun `without TMDB the card still has a name and an image`() = runTest {
        coEvery { metadata.resolveMetadata(any()) } returns Result.failure(IOException("hors ligne"))
        manager.upsert(watched())

        assertEquals("Film 2020", cards.single().getAsString(WatchNextPrograms.COLUMN_TITLE))
        assertTrue(cards.single().getAsString(WatchNextPrograms.COLUMN_POSTER_ART_URI).startsWith("android.resource://"))
    }

    /** L'utilisateur a retiré la carte de la ligne, puis a repris le film. */
    @Test
    fun `a removed card comes back when the video is resumed`() = runTest {
        manager.upsert(watched(at = 1L))
        cards.single().put(WatchNextPrograms.COLUMN_BROWSABLE, 0)

        manager.upsert(watched(at = 2L))

        assertEquals(1, cards.single().getAsInteger(WatchNextPrograms.COLUMN_BROWSABLE))
    }

    @Test
    fun `removing a video leaves the other cards`() = runTest {
        manager.upsert(watched("a"))
        manager.upsert(watched("b"))
        manager.upsert(watched("c"))
        manager.remove(setOf("a", "c", "inconnue"))
        assertEquals(listOf("b"), cards.map { it.getAsString(WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID) })
    }

    @Test
    fun `logging out removes every card`() = runTest {
        manager.upsert(watched("a"))
        manager.upsert(watched("b"))
        manager.clear()
        assertTrue(cards.isEmpty())
    }

    @Test
    fun `a television that refuses never breaks saving the position`() = runTest {
        tv.refuses = true
        manager.upsert(watched())
        manager.remove(setOf("link"))
        manager.clear()
    }
}

/** Le fournisseur TV d'Android vu par une app : aucune condition dans les requêtes, et un type sur chaque carte. */
class FakeTvProvider : ContentProvider() {

    val rows = linkedMapOf<Long, ContentValues>()
    var refuses = false
    private var nextId = 1L

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor {
        if (refuses || !selection.isNullOrEmpty()) throw SecurityException("Selection not allowed for $uri")
        val columns = checkNotNull(projection)
        return MatrixCursor(columns).apply {
            rows.forEach { (id, row) -> addRow(columns.map { if (it == WatchNextPrograms._ID) id else row.get(it) }) }
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        requireNotNull(values?.getAsInteger(WatchNextPrograms.COLUMN_TYPE)) { "Missing the required column: type" }
        val row = ContentValues(values)
        if (row.getAsInteger(WatchNextPrograms.COLUMN_BROWSABLE) == null) row.put(WatchNextPrograms.COLUMN_BROWSABLE, 1)
        rows[nextId] = row
        return ContentUris.withAppendedId(uri, nextId++)
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int {
        rows.getValue(ContentUris.parseId(uri)).putAll(values)
        return 1
    }

    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int {
        if (refuses) throw SecurityException("Refused for $uri")
        if (uri == WatchNextPrograms.CONTENT_URI) rows.clear() else rows.remove(ContentUris.parseId(uri))
        return 1
    }

    override fun getType(uri: Uri): String? = null
}
