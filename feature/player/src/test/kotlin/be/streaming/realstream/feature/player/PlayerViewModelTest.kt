package be.streaming.realstream.feature.player

import androidx.media3.common.PlaybackException
import app.cash.turbine.test
import be.streaming.realstream.core.domain.model.StreamLink
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentFile
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.domain.model.UserMessage
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.usecase.DeleteWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
import be.streaming.realstream.core.domain.usecase.GetTorrentInfoUseCase
import be.streaming.realstream.core.domain.usecase.GetWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.SaveWatchProgressUseCase
import io.mockk.coEvery
import io.mockk.coJustRun
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val getStreamUrl: GetStreamUrlUseCase = mockk()
    private val getWatchProgress: GetWatchProgressUseCase = mockk()
    private val saveWatchProgress: SaveWatchProgressUseCase = mockk(relaxed = true)
    private val deleteWatchProgress: DeleteWatchProgressUseCase = mockk(relaxed = true)
    private val getTorrentInfo: GetTorrentInfoUseCase = mockk()
    private val playerPrefs: PlayerPreferenceRepository = mockk(relaxed = true)
    private lateinit var viewModel: PlayerViewModel

    private val fakeStreamLink = StreamLink(
        id = "stream1",
        filename = "The.Matrix.1999.mp4",
        mimeType = "video/mp4",
        fileSize = 8_000_000_000L,
        link = "https://original.link",
        host = "real-debrid.com",
        download = "https://cdn.real-debrid.com/dl/stream.mp4"
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        coEvery { getWatchProgress(any()) } returns null
        every { playerPrefs.getSubtitleLanguage() } returns flowOf(null)
        viewModel = createViewModel()
    }

    /**
     * Instancie un PlayerViewModel avec les mocks courants.
     * Permet aux tests de sous-titres de créer un VM après avoir reconfiguré playerPrefs.
     */
    private fun createViewModel() = PlayerViewModel(
        getStreamUrl = getStreamUrl,
        getWatchProgress = getWatchProgress,
        saveWatchProgress = saveWatchProgress,
        deleteWatchProgress = deleteWatchProgress,
        getTorrentInfo = getTorrentInfo,
        playerPrefs = playerPrefs
    )

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loadStream transitions to Ready and exposes streamUrl on success`() = runTest {
        coEvery { getStreamUrl("https://original.link") } returns Result.success(fakeStreamLink)

        viewModel.uiState.test {
            assertEquals(PlayerUiState.Idle, awaitItem())
            viewModel.loadStream("https://original.link", "The Matrix")
            val loading = awaitItem()
            assertTrue(loading is PlayerUiState.Loading)
            assertEquals("The Matrix", (loading as PlayerUiState.Loading).title)
            testDispatcher.scheduler.advanceUntilIdle()
            val ready = awaitItem()
            assertTrue(ready is PlayerUiState.Ready)
            assertEquals(0L, (ready as PlayerUiState.Ready).resumePositionMs)
            cancelAndIgnoreRemainingEvents()
        }

        assertNotNull(viewModel.streamUrl.value)
        assertEquals("https://cdn.real-debrid.com/dl/stream.mp4", viewModel.streamUrl.value)
    }

    @Test
    fun `loadStream restores resumePositionMs when watch history exists`() = runTest {
        coEvery { getStreamUrl("https://original.link") } returns Result.success(fakeStreamLink)
        coEvery { getWatchProgress("https://original.link") } returns WatchHistory(
            fileLink = "https://original.link",
            torrentId = "t1",
            filename = "The.Matrix.1999.mp4",
            positionMs = 1_800_000L,
            durationMs = 7_200_000L,
            watchedAt = 0L
        )

        viewModel.uiState.test {
            awaitItem() // Idle
            viewModel.loadStream("https://original.link", "The Matrix")
            awaitItem() // Loading
            advanceUntilIdle()
            val ready = awaitItem() as PlayerUiState.Ready
            assertEquals(1_800_000L, ready.resumePositionMs)
            assertEquals(1_800_000L, ready.positionMs)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `loadStream transitions to Error on failure`() = runTest {
        coEvery { getStreamUrl(any()) } returns Result.failure(Exception("Lien invalide"))

        viewModel.uiState.test {
            awaitItem() // Idle
            viewModel.loadStream("bad_link", "Film")
            awaitItem() // Loading
            advanceUntilIdle()
            val error = awaitItem()
            assertTrue(error is PlayerUiState.Error)
            assertTrue((error as PlayerUiState.Error).canRetry)
            assertEquals(UserMessage.UNEXPECTED, error.message)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `resume position is ready before the stream url starts the player`() = runTest {
        coEvery { getStreamUrl("link") } returns Result.success(fakeStreamLink)
        coEvery { getWatchProgress("link") } coAnswers {
            assertNull("Le lecteur démarrerait à 0 avant d'avoir la position", viewModel.streamUrl.value)
            WatchHistory("link", "t1", "Movie.mkv", positionMs = 50_000L, durationMs = 100_000L, watchedAt = 0L)
        }
        viewModel.loadStream("link", "Movie")
        advanceUntilIdle()

        assertEquals(fakeStreamLink.download, viewModel.streamUrl.value)
        assertEquals(50_000L, (viewModel.uiState.value as PlayerUiState.Ready).resumePositionMs)
    }

    @Test
    fun `onPlaybackEnded marks the video as watched and sets state to Ended`() = runTest {
        coEvery { getStreamUrl("link") } returns Result.success(fakeStreamLink)
        viewModel.loadStream("link", "title")
        advanceUntilIdle()

        viewModel.onPlaybackEnded(durationMs = 100_000L)
        advanceUntilIdle()

        assertEquals(PlayerUiState.Ended, viewModel.uiState.value)
        coVerify { saveWatchProgress(match { it.fileLink == "link" && it.isFinished }) }
        coVerify(exactly = 0) { deleteWatchProgress(any()) }
    }

    @Test
    fun `onPlaybackError sets Error state`() = runTest {
        viewModel.uiState.test {
            awaitItem() // Idle
            viewModel.onPlaybackError(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED)
            assertEquals(PlayerUiState.Error(UserMessage.VIDEO_UNSUPPORTED), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onProgressTick saves the real file name and the torrent, needed to resume and find the next episode`() = runTest {
        coEvery { getStreamUrl("link") } returns Result.success(fakeStreamLink)
        coEvery { getTorrentInfo("t1") } returns Result.failure(IllegalStateException("hors ligne"))
        viewModel.loadStream("link", "Matrix")
        viewModel.loadEpisodeContext("t1", "link")
        advanceUntilIdle()

        viewModel.onProgressTick(positionMs = 5_000L, durationMs = 100_000L)
        advanceUntilIdle()

        coVerify {
            saveWatchProgress(match { entry ->
                entry.fileLink == "link" &&
                    entry.positionMs == 5_000L &&
                    entry.durationMs == 100_000L &&
                    entry.filename == "The.Matrix.1999.mp4" &&
                    entry.torrentId == "t1"
            })
        }
    }

    @Test
    fun `the position of the previous video is never saved on the next one`() = runTest {
        coEvery { getStreamUrl("link1") } returns Result.success(fakeStreamLink)
        coEvery { getStreamUrl("link2") } coAnswers { awaitCancellation() } // le flux suivant se fait attendre
        viewModel.loadStream("link1", "S01E01.mkv")
        advanceUntilIdle()
        viewModel.loadStream("link2", "S01E02.mkv")
        advanceUntilIdle()

        viewModel.onProgressTick(positionMs = 90_000L, durationMs = 100_000L)
        advanceUntilIdle()

        coVerify(exactly = 0) { saveWatchProgress(any()) }
    }

    @Test
    fun `onProgressTick is no-op when positionMs is zero`() = runTest {
        coEvery { getStreamUrl("link") } returns Result.success(fakeStreamLink)
        viewModel.loadStream("link", "Movie.mkv")
        advanceUntilIdle()

        viewModel.onProgressTick(positionMs = 0L, durationMs = 100_000L)
        advanceUntilIdle()

        coVerify(exactly = 0) { saveWatchProgress(any()) }
    }

    @Test
    fun `restartFromBeginning deletes history and resets resumePositionMs`() = runTest {
        coEvery { getStreamUrl("link") } returns Result.success(fakeStreamLink)
        coEvery { getWatchProgress("link") } returns WatchHistory(
            fileLink = "link", torrentId = "", filename = "", positionMs = 50_000L, durationMs = 100_000L, watchedAt = 0L
        )
        viewModel.loadStream("link", "Movie.mkv")
        advanceUntilIdle()
        assertEquals(50_000L, (viewModel.uiState.value as PlayerUiState.Ready).resumePositionMs)

        viewModel.restartFromBeginning()
        advanceUntilIdle()

        assertEquals(0L, (viewModel.uiState.value as PlayerUiState.Ready).resumePositionMs)
        coVerify { deleteWatchProgress("link") }
    }

    // ── Episode navigation tests ───────────────────────────────────────────────

    private fun fakeTorrent(links: List<String>, fileNames: List<String>): Torrent {
        val files = fileNames.mapIndexed { idx, name ->
            TorrentFile(id = idx + 1, path = name, bytes = 1_000L, selected = true)
        }
        return Torrent(
            id = "t1",
            hash = "abc",
            filename = "Series.S01",
            bytes = 3_000L,
            links = links,
            files = files,
            status = TorrentStatus.DOWNLOADED,
            progress = 100,
            seeders = 5,
            speed = 0L,
            added = ""
        )
    }

    @Test
    fun `loadEpisodeContext sets hasPreviousEpisode and hasNextEpisode correctly`() = runTest {
        val links = listOf("link1", "link2", "link3")
        val names = listOf("S01E01.mkv", "S01E02.mkv", "S01E03.mkv")
        coEvery { getTorrentInfo("t1") } returns Result.success(fakeTorrent(links, names))

        viewModel.loadEpisodeContext("t1", "link1")
        advanceUntilIdle()

        // First episode: no previous, has next
        assertEquals(false, viewModel.hasPreviousEpisode.value)
        assertEquals(true, viewModel.hasNextEpisode.value)
    }

    @Test
    fun `loadEpisodeContext on middle episode exposes both prev and next`() = runTest {
        val links = listOf("link1", "link2", "link3")
        val names = listOf("S01E01.mkv", "S01E02.mkv", "S01E03.mkv")
        coEvery { getTorrentInfo("t1") } returns Result.success(fakeTorrent(links, names))

        viewModel.loadEpisodeContext("t1", "link2")
        advanceUntilIdle()

        assertEquals(true, viewModel.hasPreviousEpisode.value)
        assertEquals(true, viewModel.hasNextEpisode.value)
    }

    @Test
    fun `loadEpisodeContext on last episode has prev but no next`() = runTest {
        val links = listOf("link1", "link2", "link3")
        val names = listOf("S01E01.mkv", "S01E02.mkv", "S01E03.mkv")
        coEvery { getTorrentInfo("t1") } returns Result.success(fakeTorrent(links, names))

        viewModel.loadEpisodeContext("t1", "link3")
        advanceUntilIdle()

        assertEquals(true, viewModel.hasPreviousEpisode.value)
        assertEquals(false, viewModel.hasNextEpisode.value)
    }

    @Test
    fun `a video missing from the torrent does not jump to the first episode at the end`() = runTest {
        coEvery { getStreamUrl(any()) } returns Result.success(fakeStreamLink)
        coEvery { getTorrentInfo("t1") } returns
            Result.success(fakeTorrent(listOf("link1", "link2"), listOf("S01E01.mkv", "S01E02.mkv")))

        viewModel.loadStream("ancien-lien", "S01E02.mkv")
        viewModel.loadEpisodeContext("t1", "ancien-lien")
        advanceUntilIdle()
        viewModel.onPlaybackEnded(durationMs = 100_000L)
        advanceUntilIdle()

        assertEquals(PlayerUiState.Ended, viewModel.uiState.value)
    }

    @Test
    fun `loadEpisodeContext with blank torrentId is a no-op`() = runTest {
        viewModel.loadEpisodeContext("", "link1")
        advanceUntilIdle()

        assertEquals(false, viewModel.hasPreviousEpisode.value)
        assertEquals(false, viewModel.hasNextEpisode.value)
        coVerify(exactly = 0) { getTorrentInfo(any()) }
    }

    @Test
    fun `navigateToNextEpisode loads the next episode stream`() = runTest {
        val links = listOf("link1", "link2")
        val names = listOf("S01E01.mkv", "S01E02.mkv")
        val torrent = fakeTorrent(links, names)
        coEvery { getTorrentInfo("t1") } returns Result.success(torrent)
        coEvery { getStreamUrl("link1") } returns Result.success(fakeStreamLink)
        coEvery { getStreamUrl("link2") } returns Result.success(
            fakeStreamLink.copy(filename = "S01E02.mkv", download = "https://cdn.rd.com/ep2.mp4")
        )

        viewModel.loadEpisodeContext("t1", "link1")
        advanceUntilIdle()
        assertEquals(true, viewModel.hasNextEpisode.value)

        viewModel.navigateToNextEpisode()
        advanceUntilIdle()

        // After navigating to next, hasPreviousEpisode is true, hasNextEpisode is false
        assertEquals(true, viewModel.hasPreviousEpisode.value)
        assertEquals(false, viewModel.hasNextEpisode.value)
        assertEquals("S01E02.mkv", viewModel.currentTitle.value)
    }

    @Test
    fun `onPlaybackEnded auto-advances to next episode when available`() = runTest {
        val links = listOf("link1", "link2")
        val names = listOf("S01E01.mkv", "S01E02.mkv")
        coEvery { getTorrentInfo("t1") } returns Result.success(fakeTorrent(links, names))
        coEvery { getStreamUrl("link1") } returns Result.success(fakeStreamLink)
        coEvery { getStreamUrl("link2") } returns Result.success(
            fakeStreamLink.copy(filename = "S01E02.mkv", download = "https://cdn.rd.com/ep2.mp4")
        )

        viewModel.loadStream("link1", "S01E01.mkv")
        viewModel.loadEpisodeContext("t1", "link1")
        advanceUntilIdle()

        viewModel.onPlaybackEnded(durationMs = 100_000L)
        advanceUntilIdle()

        // State should not be Ended — it should be Loading then Ready for ep2
        assertTrue(viewModel.uiState.value is PlayerUiState.Ready)
        assertEquals("S01E02.mkv", viewModel.currentTitle.value)
    }

    @Test
    fun `retry reloads the episode that failed, not the one the player was opened with`() = runTest {
        coEvery { getTorrentInfo("t1") } returns Result.success(fakeTorrent(listOf("link1", "link2"), listOf("S01E01.mkv", "S01E02.mkv")))
        coEvery { getStreamUrl("link1") } returns Result.success(fakeStreamLink)
        coEvery { getStreamUrl("link2") } returns Result.failure(IllegalStateException("HTTP 503"))
        viewModel.loadStream("link1", "S01E01.mkv")
        viewModel.loadEpisodeContext("t1", "link1")
        advanceUntilIdle()
        viewModel.onPlaybackEnded(durationMs = 100_000L)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value is PlayerUiState.Error)

        val episode2 = fakeStreamLink.copy(filename = "S01E02.mkv", download = "https://cdn.rd.com/ep2.mp4")
        coEvery { getStreamUrl("link2") } returns Result.success(episode2)
        viewModel.retry()
        advanceUntilIdle()

        assertEquals(episode2.download, viewModel.streamUrl.value)
        assertEquals("S01E02.mkv", viewModel.currentTitle.value)
    }

    @Test
    fun `onPlaybackEnded emits Ended when no next episode`() = runTest {
        // No torrent context loaded — episode list is empty, so Ended is emitted
        coEvery { getStreamUrl("link") } returns Result.success(fakeStreamLink)
        viewModel.loadStream("link", "Movie.mkv")
        advanceUntilIdle()

        viewModel.onPlaybackEnded(durationMs = 100_000L)
        advanceUntilIdle()

        assertEquals(PlayerUiState.Ended, viewModel.uiState.value)
    }

    // ── Subtitle preference tests ─────────────────────────────────────────────

    @Test
    fun `given subtitle language set when saveSubtitleLanguage called then persisted`() = runTest {
        coJustRun { playerPrefs.setSubtitleLanguage("fr") }
        viewModel.saveSubtitleLanguage("fr")
        testDispatcher.scheduler.advanceUntilIdle()
        coVerify { playerPrefs.setSubtitleLanguage("fr") }
    }

    @Test
    fun `given subtitle disabled when saveSubtitleLanguage null called then preference cleared`() = runTest {
        coJustRun { playerPrefs.setSubtitleLanguage(null) }
        viewModel.saveSubtitleLanguage(null)
        testDispatcher.scheduler.advanceUntilIdle()
        coVerify { playerPrefs.setSubtitleLanguage(null) }
    }

    @Test
    fun `given saved subtitle language when preferredSubtitleLanguage observed then emits it`() = runTest {
        every { playerPrefs.getSubtitleLanguage() } returns flowOf("en")
        // Instancier après avoir reconfiguré le mock pour que stateIn capte le bon flow
        val vm = createViewModel()
        vm.preferredSubtitleLanguage.test {
            // Le StateFlow émet d'abord sa valeur initiale (null), puis la valeur du flow
            val first = awaitItem()
            val value = if (first == null) awaitItem() else first
            assertEquals("en", value)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `currentTitle updates when navigating between episodes`() = runTest {
        val links = listOf("link1", "link2")
        val names = listOf("S01E01.mkv", "S01E02.mkv")
        coEvery { getTorrentInfo("t1") } returns Result.success(fakeTorrent(links, names))
        coEvery { getStreamUrl(any()) } returns Result.success(fakeStreamLink)

        viewModel.loadStream("link1", "S01E01.mkv")
        advanceUntilIdle()
        assertEquals("S01E01.mkv", viewModel.currentTitle.value)

        viewModel.loadEpisodeContext("t1", "link1")
        advanceUntilIdle()
        viewModel.navigateToNextEpisode()
        advanceUntilIdle()

        assertEquals("S01E02.mkv", viewModel.currentTitle.value)
    }
}
