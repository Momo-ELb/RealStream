package be.streaming.realstream.feature.torrents

import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.testing.asSnapshot
import app.cash.turbine.test
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentFile
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.TorrentSort
import be.streaming.realstream.core.domain.model.UserMessage
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.FavoriteRepository
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import be.streaming.realstream.core.domain.usecase.GetTorrentInfoUseCase
import be.streaming.realstream.core.domain.usecase.GetTorrentsUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class TorrentsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val getTorrents: GetTorrentsUseCase = mockk()
    private val getTorrentInfo: GetTorrentInfoUseCase = mockk()
    private val torrentRepository: TorrentRepository = mockk()
    private val metadataRepository: MetadataRepository = mockk(relaxed = true)
    private val watchHistoryRepository: WatchHistoryRepository = mockk(relaxed = true)
    private val favoriteRepository: FavoriteRepository = mockk(relaxed = true)
    private val language = MutableStateFlow("fr")
    private val preferences: PlayerPreferenceRepository = mockk { every { getLanguage() } returns language }
    private lateinit var viewModel: TorrentsViewModel

    private val fakeTorrent = Torrent(
        id = "abc123",
        hash = "deadbeef",
        filename = "The.Matrix.1999.mkv",
        bytes = 8_000_000_000L,
        status = TorrentStatus.DOWNLOADED,
        progress = 100,
        seeders = 0,
        speed = 0,
        added = "2026-01-01T12:00:00Z",
        links = listOf("https://link1"),
        files = listOf(
            TorrentFile(id = 1, path = "/The.Matrix.1999.mkv", bytes = 8_000_000_000L, selected = true)
        )
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        every { getTorrents(any()) } returns flowOf(PagingData.empty())
        coEvery { torrentRepository.getUserInfo() } returns Result.success(Triple("testuser", "test@test.com", "premium"))
        coEvery { torrentRepository.checkDownloads() } returns Result.success(0)
        every { favoriteRepository.observeFavorites() } returns flowOf(emptyList())
        every { favoriteRepository.observeFavoriteIds() } returns flowOf(emptySet())
        every { watchHistoryRepository.observeRecentInProgress() } returns flowOf(emptyList())
        coEvery { metadataRepository.resolveMetadata(any()) } returns Result.success(null)
        viewModel = createViewModel()
    }

    private fun movie(title: String) = MediaMetadata.Movie(
        title = title, overview = null, posterUrl = "https://img/m.jpg",
        backdropUrl = null, releaseYear = 1999, rating = 8.7, genres = emptyList(),
        runtimeMinutes = 136
    )

    private fun createViewModel() = TorrentsViewModel(
        getTorrents = getTorrents,
        getTorrentInfo = getTorrentInfo,
        torrentRepository = torrentRepository,
        metadataRepository = metadataRepository,
        watchHistoryRepository = watchHistoryRepository,
        favoriteRepository = favoriteRepository,
        preferences = preferences
    )

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loadTorrentDetail emits Success on valid id`() = runTest {
        coEvery { getTorrentInfo("abc123") } returns Result.success(fakeTorrent)

        viewModel.detailState.test {
            assertEquals(TorrentDetailUiState.Loading, awaitItem())
            viewModel.loadTorrentDetail("abc123")
            testDispatcher.scheduler.advanceUntilIdle()
            val state = awaitItem()
            assertTrue(state is TorrentDetailUiState.Success)
            assertEquals("The.Matrix.1999.mkv", (state as TorrentDetailUiState.Success).torrent.filename)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `loadTorrentDetail emits Error on failure`() = runTest {
        coEvery { getTorrentInfo("bad_id") } returns Result.failure(ApiException(404))

        viewModel.detailState.test {
            assertEquals(TorrentDetailUiState.Loading, awaitItem())
            viewModel.loadTorrentDetail("bad_id")
            testDispatcher.scheduler.advanceUntilIdle()
            assertEquals(TorrentDetailUiState.Error(UserMessage.NOT_FOUND), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `titles already shown are asked again when the language changes`() = runTest {
        coEvery { metadataRepository.resolveMetadata("Matrix.mkv") } answers { Result.success(movie("Matrix [${language.value}]")) }
        viewModel.requestMetadata("Matrix.mkv")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("Matrix [fr]", viewModel.metadataByFilename.value["Matrix.mkv"]?.title)

        language.value = "nl"
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("Matrix [nl]", viewModel.metadataByFilename.value["Matrix.mkv"]?.title)
    }

    @Test
    fun `TorrentFile isVideo returns true for video extensions`() {
        val mkv = TorrentFile(1, "/movie.mkv", 1000L, true)
        val mp4 = TorrentFile(2, "/series.mp4", 1000L, true)
        val srt = TorrentFile(3, "/sub.srt", 1000L, true)
        assertTrue(mkv.isVideo)
        assertTrue(mp4.isVideo)
        assertTrue(!srt.isVideo)
    }

    @Test
    fun `TorrentStatus isPlayable only for DOWNLOADED`() {
        assertEquals(true, TorrentStatus.DOWNLOADED.isPlayable)
        assertEquals(false, TorrentStatus.DOWNLOADING.isPlayable)
        assertEquals(false, TorrentStatus.ERROR.isPlayable)
    }

    @Test
    fun `requestMetadata fetches and caches result`() = runTest {
        val fakeMeta = movie("The Matrix")
        coEvery { metadataRepository.resolveMetadata("The.Matrix.1999.mkv") } returns Result.success(fakeMeta)

        viewModel.requestMetadata("The.Matrix.1999.mkv")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(fakeMeta, viewModel.metadataByFilename.value["The.Matrix.1999.mkv"])
        coVerify(exactly = 1) { metadataRepository.resolveMetadata("The.Matrix.1999.mkv") }
    }

    @Test
    fun `requestMetadata is idempotent — second call hits cache`() = runTest {
        coEvery { metadataRepository.resolveMetadata("The.Matrix.1999.mkv") } returns Result.success(null)

        viewModel.requestMetadata("The.Matrix.1999.mkv")
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.requestMetadata("The.Matrix.1999.mkv")
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) { metadataRepository.resolveMetadata("The.Matrix.1999.mkv") }
    }

    @Test
    fun `requestMetadata asks again after an outage`() = runTest {
        coEvery { metadataRepository.resolveMetadata("film.mkv") } returnsMany
            listOf(Result.failure(IOException("hors ligne")), Result.success(null))

        repeat(3) {
            viewModel.requestMetadata("film.mkv")
            testDispatcher.scheduler.advanceUntilIdle()
        }

        // 1er appel en panne, 2e réussi (titre inconnu de TMDB), 3e inutile
        coVerify(exactly = 2) { metadataRepository.resolveMetadata("film.mkv") }
    }

    @Test
    fun `requestWatchProgress takes max progress across all links keyed by torrentId`() = runTest {
        coEvery { watchHistoryRepository.get("https://link1") } returns WatchHistory(
            fileLink = "https://link1", torrentId = "abc", filename = "Movie",
            positionMs = 30_000L, durationMs = 100_000L, watchedAt = 0L
        )
        coEvery { watchHistoryRepository.get("https://link2") } returns WatchHistory(
            fileLink = "https://link2", torrentId = "abc", filename = "Movie",
            positionMs = 70_000L, durationMs = 100_000L, watchedAt = 0L
        )

        viewModel.requestWatchProgress("abc", listOf("https://link1", "https://link2"))
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(70, viewModel.watchProgress.value["abc"])
    }

    @Test
    fun `requestWatchProgress is no-op on empty links`() = runTest {
        viewModel.requestWatchProgress("abc", emptyList())
        testDispatcher.scheduler.advanceUntilIdle()
        coVerify(exactly = 0) { watchHistoryRepository.get(any()) }
    }

    // ── Sort and search tests ─────────────────────────────────────────────────

    @Test
    fun `given sort NAME_ASC when setSortOrder called then sortOrder emits NAME_ASC`() = runTest {
        viewModel.sortOrder.test {
            // valeur initiale définie dans le ViewModel
            assertEquals(TorrentSort.DATE_DESC, awaitItem())
            viewModel.setSortOrder(TorrentSort.NAME_ASC)
            assertEquals(TorrentSort.NAME_ASC, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `given search query when setSearchQuery called then searchQuery emits it`() = runTest {
        viewModel.searchQuery.test {
            // valeur initiale : chaîne vide
            assertEquals("", awaitItem())
            viewModel.setSearchQuery("batman")
            assertEquals("batman", awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** Chaque lettre tapée redemandait toute la liste à Real-Debrid. */
    @Test
    fun `searching filters the list without asking for it again`() = runTest {
        val loaded = LoadState.NotLoading(endOfPaginationReached = true).let { LoadStates(it, it, it) }
        val films = listOf("Matrix.mkv", "Batman.mkv", "The.Batman.mkv").map { fakeTorrent.copy(id = it, filename = it) }
        val requests = mutableListOf<TorrentSort>()
        every { getTorrents(any()) } answers {
            requests += firstArg<TorrentSort>()
            flowOf(PagingData.from(films, loaded))
        }
        viewModel = createViewModel()
        fun shown() = async { viewModel.torrentsPager.asSnapshot().map { it.filename } }

        assertEquals(listOf("Matrix.mkv", "Batman.mkv", "The.Batman.mkv"), shown().await())
        "batman ".indices.forEach { viewModel.setSearchQuery("batman ".take(it + 1)) }
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf("Batman.mkv", "The.Batman.mkv"), shown().await())
        assertEquals(listOf(TorrentSort.DATE_DESC), requests)

        viewModel.setSortOrder(TorrentSort.NAME_ASC)
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("La recherche reste en place", listOf("Batman.mkv", "The.Batman.mkv"), shown().await())
        assertEquals(listOf(TorrentSort.DATE_DESC, TorrentSort.NAME_ASC), requests)
    }

    @Test
    fun `requestWatchProgress ignores finished episodes`() = runTest {
        coEvery { watchHistoryRepository.get("https://link1") } returns progress("https://link1", percent = 100)
        coEvery { watchHistoryRepository.get("https://link2") } returns progress("https://link2", percent = 40)

        viewModel.requestWatchProgress("abc", listOf("https://link1", "https://link2"))
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(40, viewModel.watchProgress.value["abc"])

        coEvery { watchHistoryRepository.get("https://link2") } returns progress("https://link2", percent = 100)
        viewModel.requestWatchProgress("abc", listOf("https://link1", "https://link2"))
        testDispatcher.scheduler.advanceUntilIdle()
        assertNull("La barre reste affichée une fois tout vu", viewModel.watchProgress.value["abc"])
    }

    // ── Reprendre, vu, recommencer ────────────────────────────────────────────

    private fun progress(link: String, percent: Int) = WatchHistory(
        fileLink = link, torrentId = "abc", filename = "film.mkv",
        positionMs = percent * 1_000L, durationMs = 100_000L, watchedAt = 0L
    )

    @Test
    fun `continueWatching follows the database`() = runTest {
        val inProgress = MutableStateFlow(emptyList<WatchHistory>())
        every { watchHistoryRepository.observeRecentInProgress() } returns inProgress
        viewModel = createViewModel()

        viewModel.continueWatching.test {
            assertNull("Pas encore lue", awaitItem())
            inProgress.value = listOf(progress("https://link1", percent = 42)) // on revient du lecteur
            testDispatcher.scheduler.advanceUntilIdle()
            assertEquals(listOf("https://link1"), awaitItem()?.map { it.fileLink })
            cancelAndIgnoreRemainingEvents()
        }
        coVerify { metadataRepository.resolveMetadata("film.mkv") }
    }

    @Test
    fun `deleteFromContinueWatching removes the entry from the database`() = runTest {
        viewModel.deleteFromContinueWatching("https://link1")
        testDispatcher.scheduler.advanceUntilIdle()
        coVerify(exactly = 1) { watchHistoryRepository.delete("https://link1") }
    }

    @Test
    fun `detail gives the history of each episode by its own link`() = runTest {
        val episodes = fakeTorrent.copy(
            links = listOf("lien-E01", "lien-E02"),
            files = listOf(
                TorrentFile(id = 1, path = "/a.nfo", bytes = 1L, selected = false),
                TorrentFile(id = 2, path = "/Show.S01E01.mkv", bytes = 1L, selected = true),
                TorrentFile(id = 3, path = "/Show.S01E02.mkv", bytes = 1L, selected = true)
            )
        )
        coEvery { getTorrentInfo("abc123") } returns Result.success(episodes)
        coEvery { watchHistoryRepository.get("lien-E01") } returns progress("lien-E01", percent = 100)
        coEvery { watchHistoryRepository.get("lien-E02") } returns null

        viewModel.loadTorrentDetail("abc123")
        testDispatcher.scheduler.advanceUntilIdle()

        val history = viewModel.detailWatchHistory.value
        assertEquals(setOf("lien-E01", "lien-E02"), history.keys)
        assertEquals(true, history["lien-E01"]?.isFinished)
    }

    @Test
    fun `restart forgets the position before playing`() = runTest {
        var forgotten = false
        coEvery { watchHistoryRepository.delete("https://link1") } answers { forgotten = true }

        var playedAfterDelete: Boolean? = null
        viewModel.restart("https://link1") { playedAfterDelete = forgotten }
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(true, playedAfterDelete)
    }
}
