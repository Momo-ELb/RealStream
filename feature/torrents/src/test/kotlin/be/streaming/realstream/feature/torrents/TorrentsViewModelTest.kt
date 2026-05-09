package be.streaming.realstream.feature.torrents

import androidx.paging.PagingData
import app.cash.turbine.test
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentFile
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.TorrentSort
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.FavoriteRepository
import be.streaming.realstream.core.domain.repository.MetadataRepository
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TorrentsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val getTorrents: GetTorrentsUseCase = mockk()
    private val getTorrentInfo: GetTorrentInfoUseCase = mockk()
    private val torrentRepository: TorrentRepository = mockk()
    private val metadataRepository: MetadataRepository = mockk(relaxed = true)
    private val watchHistoryRepository: WatchHistoryRepository = mockk(relaxed = true)
    private val favoriteRepository: FavoriteRepository = mockk(relaxed = true)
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
        every { getTorrents() } returns flowOf(PagingData.empty())
        coEvery { torrentRepository.getUserInfo() } returns Result.success(Triple("testuser", "test@test.com", "premium"))
        coEvery { torrentRepository.checkDownloads() } returns Result.success(0)
        every { favoriteRepository.observeFavorites() } returns flowOf(emptyList())
        every { favoriteRepository.observeFavoriteIds() } returns flowOf(emptySet())
        viewModel = TorrentsViewModel(
            getTorrents = getTorrents,
            getTorrentInfo = getTorrentInfo,
            torrentRepository = torrentRepository,
            metadataRepository = metadataRepository,
            watchHistoryRepository = watchHistoryRepository,
            favoriteRepository = favoriteRepository
        )
    }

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
        coEvery { getTorrentInfo("bad_id") } returns Result.failure(Exception("Not found"))

        viewModel.detailState.test {
            assertEquals(TorrentDetailUiState.Loading, awaitItem())
            viewModel.loadTorrentDetail("bad_id")
            testDispatcher.scheduler.advanceUntilIdle()
            val state = awaitItem()
            assertTrue(state is TorrentDetailUiState.Error)
            // toUserMessage() maps unknown exceptions to a user-friendly message
            assertEquals("Une erreur inattendue s'est produite.", (state as TorrentDetailUiState.Error).message)
            cancelAndIgnoreRemainingEvents()
        }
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
        val fakeMeta = MediaMetadata.Movie(
            title = "The Matrix", overview = null, posterUrl = "https://img/m.jpg",
            backdropUrl = null, releaseYear = 1999, rating = 8.7, genres = emptyList(),
            runtimeMinutes = 136
        )
        coEvery { metadataRepository.resolveMetadata("The.Matrix.1999.mkv") } returns fakeMeta

        viewModel.requestMetadata("The.Matrix.1999.mkv")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(fakeMeta, viewModel.metadataByFilename.value["The.Matrix.1999.mkv"])
        coVerify(exactly = 1) { metadataRepository.resolveMetadata("The.Matrix.1999.mkv") }
    }

    @Test
    fun `requestMetadata is idempotent — second call hits cache`() = runTest {
        coEvery { metadataRepository.resolveMetadata("The.Matrix.1999.mkv") } returns null

        viewModel.requestMetadata("The.Matrix.1999.mkv")
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.requestMetadata("The.Matrix.1999.mkv")
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) { metadataRepository.resolveMetadata("The.Matrix.1999.mkv") }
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

    // ── deleteFromContinueWatching tests ──────────────────────────────────────

    @Test
    fun `given item in continueWatching when deleteFromContinueWatching called then item removed from list`() = runTest {
        val item = WatchHistory(fileLink = "https://link/file.mkv", torrentId = "t1", filename = "film.mkv", positionMs = 4200L, durationMs = 10000L, watchedAt = 0L)
        coEvery { watchHistoryRepository.getRecentInProgress() } returns listOf(item)
        viewModel = TorrentsViewModel(getTorrents, getTorrentInfo, torrentRepository, metadataRepository, watchHistoryRepository, favoriteRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.continueWatching.test {
            assertEquals(listOf(item), awaitItem())
            viewModel.deleteFromContinueWatching(item.fileLink)
            testDispatcher.scheduler.advanceUntilIdle()
            assertEquals(emptyList<WatchHistory>(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `given item deleted when deleteFromContinueWatching called then repository delete invoked`() = runTest {
        val item = WatchHistory(fileLink = "https://link/file.mkv", torrentId = "t1", filename = "film.mkv", positionMs = 4200L, durationMs = 10000L, watchedAt = 0L)
        coEvery { watchHistoryRepository.getRecentInProgress() } returns listOf(item)
        viewModel = TorrentsViewModel(getTorrents, getTorrentInfo, torrentRepository, metadataRepository, watchHistoryRepository, favoriteRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.deleteFromContinueWatching(item.fileLink)
        testDispatcher.scheduler.advanceUntilIdle()
        coVerify(exactly = 1) { watchHistoryRepository.delete(item.fileLink) }
    }
}
