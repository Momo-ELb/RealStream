package be.streaming.realstream.feature.torrents

import androidx.paging.PagingData
import app.cash.turbine.test
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentFile
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.domain.usecase.GetTorrentInfoUseCase
import be.streaming.realstream.core.domain.usecase.GetTorrentsUseCase
import io.mockk.coEvery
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
        viewModel = TorrentsViewModel(getTorrents, getTorrentInfo, torrentRepository)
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
            assertEquals("Not found", (state as TorrentDetailUiState.Error).message)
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
}
