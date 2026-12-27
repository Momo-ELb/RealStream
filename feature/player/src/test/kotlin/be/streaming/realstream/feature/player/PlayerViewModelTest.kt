package be.streaming.realstream.feature.player

import androidx.media3.common.PlaybackException
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.EpisodeMetadata
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.StreamLink
import be.streaming.realstream.core.domain.model.SubtitleStyle
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentFile
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.domain.model.UserMessage
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.repository.StreamRepository
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import be.streaming.realstream.core.domain.usecase.DeleteWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.GetLibraryUseCase
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
import be.streaming.realstream.core.domain.usecase.GetVideosUseCase
import be.streaming.realstream.core.domain.usecase.GetWatchProgressUseCase
import be.streaming.realstream.core.domain.usecase.SaveWatchProgressUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val streams = mockk<StreamRepository> {
        coEvery { unrestrictLink(any()) } answers {
            val link = firstArg<String>()
            Result.success(StreamLink("id", "$link.mkv", "video/x-matroska", 1, link, "host", "https://cdn/$link"))
        }
    }
    private val history = mockk<WatchHistoryRepository>(relaxed = true) { coEvery { this@mockk.get(any()) } returns null }
    private val torrents = mockk<TorrentRepository> { coEvery { getTorrentInfo(any()) } returns Result.failure(ApiException(404)) }
    private val list = MutableStateFlow(emptyList<Torrent>())
    private val metadata = mockk<MetadataRepository> {
        coEvery { resolveMetadata(any()) } returns Result.success(null)
        coEvery { resolveSeason(any(), any()) } returns Result.success(emptyList())
    }
    private val preferences = mockk<PlayerPreferenceRepository>(relaxed = true) {
        every { getSubtitleLanguage() } returns flowOf(null)
        every { getSubtitleStyle() } returns flowOf(SubtitleStyle())
        every { matchesFrameRate() } returns flowOf(true)
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { torrents.observeTorrents() } returns list
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = PlayerViewModel(
        GetStreamUrlUseCase(streams), GetWatchProgressUseCase(history), SaveWatchProgressUseCase(history), DeleteWatchProgressUseCase(history),
        GetLibraryUseCase(torrents, dispatcher), GetVideosUseCase(torrents), metadata, preferences
    )

    private fun torrent(id: String, filename: String, vararg links: String) =
        Torrent(id, "h", filename, 1_000, TorrentStatus.DOWNLOADED, 100, 0, 0, id, links.toList())

    /** Une saison en un seul torrent : liens « e1 », « e2 »… */
    private fun season(episodes: Int, id: String = "t1") {
        val links = (1..episodes).map { "e$it" }
        val listed = torrent(id, "Foundation.S01.1080p", *links.toTypedArray())
        list.value = listOf(listed)
        coEvery { torrents.getTorrentInfo(id) } returns
            Result.success(listed.copy(files = (1..episodes).map { TorrentFile(it, "/Foundation.S01E%02d.mkv".format(it), 1_000, selected = true) }))
    }

    private fun PlayerViewModel.neighbours() = nowPlaying.value.let { it.previous?.video?.link to it.next?.video?.link }

    // ── Ouvrir une vidéo ──────────────────────────────────────────────────────────────────────────

    @Test
    fun `a video starts at the beginning, or where it was left`() = runTest {
        val viewModel = viewModel()
        viewModel.open("film", "Matrix", "t1")
        assertEquals(PlayerUiState.Ready("https://cdn/film", resumeAtMs = 0), viewModel.uiState.value)

        coEvery { history.get("film") } returns WatchHistory("film", "t1", "f.mkv", positionMs = 1_800_000, durationMs = 7_200_000, watchedAt = 0)
        val resumed = viewModel().apply { open("film", "Matrix", "t1") }
        assertEquals(PlayerUiState.Ready("https://cdn/film", resumeAtMs = 1_800_000), resumed.uiState.value)
    }

    @Test
    fun `the subtitle delay belongs to a video, and comes back with it`() = runTest {
        season(episodes = 2)
        coEvery { history.get("e1") } returns
            WatchHistory("e1", "t1", "f.mkv", positionMs = 60_000, durationMs = 60_000, watchedAt = 0, subtitleDelayMs = -500)
        val viewModel = viewModel()
        viewModel.open("e1", "Foundation", "t1")
        assertEquals("Même pour une vidéo déjà vue", -500L, viewModel.subtitleDelayMs.value)

        viewModel.delaySubtitles(750)
        viewModel.onProgress(10_000, 60_000)
        coVerify { history.save(match { it.fileLink == "e1" && it.subtitleDelayMs == 750L }) }

        viewModel.playNext()
        assertEquals("L'épisode suivant a ses propres sous-titres", 0L, viewModel.subtitleDelayMs.value)
    }

    @Test
    fun `a video that does not open says why, and can be retried`() = runTest {
        coEvery { streams.unrestrictLink("film") } returns Result.failure(ApiException(503))
        val viewModel = viewModel()
        viewModel.open("film", "Matrix", "")
        assertEquals(PlayerUiState.Error(UserMessage.SERVICE_UNAVAILABLE), viewModel.uiState.value)

        coEvery { streams.unrestrictLink("film") } returns Result.success(StreamLink("id", "f.mkv", "", 1, "film", "h", "https://cdn/film"))
        viewModel.retry()
        assertEquals(PlayerUiState.Ready("https://cdn/film", 0), viewModel.uiState.value)
    }

    @Test
    fun `a playback error says whether the file or the network is at fault`() = runTest {
        val viewModel = viewModel()
        viewModel.onPlaybackError(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED)
        assertEquals(PlayerUiState.Error(UserMessage.VIDEO_UNSUPPORTED), viewModel.uiState.value)
    }

    @Test
    fun `opening again does not restart the video`() = runTest {
        val viewModel = viewModel()
        repeat(2) { viewModel.open("film", "Matrix", "t1") }
        coVerify(exactly = 1) { streams.unrestrictLink("film") }
    }

    // ── Ce que l'écran affiche ────────────────────────────────────────────────────────────────────

    @Test
    fun `the name given by the previous screen is shown until TMDB gives a better one`() = runTest {
        list.value = listOf(torrent("t1", "Spirited.Away.2001.mkv", "film"))
        val viewModel = viewModel()
        assertEquals("", viewModel.nowPlaying.value.name)
        coEvery { metadata.resolveMetadata(any()) } returns
            Result.success(MediaMetadata.Movie("Le Voyage de Chihiro", null, null, null, 2001, 8.5, listOf("Animation"), 125))
        viewModel.open("film", "Spirited Away", "t1")
        assertEquals("Le Voyage de Chihiro", viewModel.nowPlaying.value.name)
    }

    @Test
    fun `an episode is shown with its name, and those around it with theirs`() = runTest {
        season(3)
        coEvery { metadata.resolveSeason(any(), 1) } returns Result.success((1..3).map { EpisodeMetadata(it, "Titre $it", null, null, 50) })
        val viewModel = viewModel()
        viewModel.open("e2", "Foundation", "t1")
        with(viewModel.nowPlaying.value) {
            assertEquals("Foundation", name)
            assertEquals(listOf("Titre 1", "Titre 2", "Titre 3"), listOf(previous, video, next).map { it?.metadata?.title })
        }
        coVerify(exactly = 1) { metadata.resolveSeason(any(), 1) }
    }

    @Test
    fun `the first episode has none before it, the last none after`() = runTest {
        season(2)
        assertEquals(null to "e2", viewModel().apply { open("e1", "Foundation", "t1") }.neighbours())
        assertEquals("e1" to null, viewModel().apply { open("e2", "Foundation", "t1") }.neighbours())
    }

    /** Les épisodes d'une série arrivent souvent un par un, chacun dans son torrent. */
    @Test
    fun `the next episode is found even in another torrent`() = runTest {
        list.value = listOf(torrent("t1", "Foundation.S01E10.mkv", "s1e10"), torrent("t2", "Foundation.S02E01.mkv", "s2e1"))
        val viewModel = viewModel()
        viewModel.open("s1e10", "Foundation", "t1")
        viewModel.playNext()
        assertEquals(PlayerUiState.Ready("https://cdn/s2e1", 0), viewModel.uiState.value)

        viewModel.onProgress(positionMs = 5_000, durationMs = 100_000)
        coVerify { history.save(match { it.fileLink == "s2e1" && it.torrentId == "t2" }) }
    }

    @Test
    fun `the previous episode is one press away`() = runTest {
        season(2)
        val viewModel = viewModel()
        viewModel.open("e2", "Foundation", "t1")
        viewModel.playPrevious()
        assertEquals(PlayerUiState.Ready("https://cdn/e1", 0), viewModel.uiState.value)
        assertEquals(null to "e2", viewModel.neighbours())
    }

    // ── Fin d'une vidéo ───────────────────────────────────────────────────────────────────────────

    @Test
    fun `a finished episode is marked as watched, and the next one is announced`() = runTest {
        season(2)
        val viewModel = viewModel()
        viewModel.open("e1", "Foundation", "t1")
        viewModel.onPlaybackEnded(durationMs = 100_000)
        assertEquals(PlayerUiState.UpNext, viewModel.uiState.value)
        coVerify { history.save(match { it.fileLink == "e1" && it.isFinished }) }

        viewModel.playNext()
        viewModel.onPlaybackEnded(durationMs = 100_000)
        assertEquals("Rien après le dernier", PlayerUiState.Ended, viewModel.uiState.value)
    }

    @Test
    fun `a video missing from the account does not lead to the first episode`() = runTest {
        season(2)
        val viewModel = viewModel()
        viewModel.open("ancien-lien", "Foundation", "t1")
        viewModel.onPlaybackEnded(durationMs = 100_000)
        assertEquals(PlayerUiState.Ended, viewModel.uiState.value)
    }

    // ── Position ──────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `the position is saved with the real file name and the torrent`() = runTest {
        val viewModel = viewModel()
        viewModel.open("film", "Matrix", "t1")
        viewModel.onProgress(positionMs = 5_000, durationMs = 100_000)
        coVerify {
            history.save(match { it.fileLink == "film" && it.positionMs == 5_000L && it.durationMs == 100_000L && it.filename == "film.mkv" && it.torrentId == "t1" })
        }
    }

    @Test
    fun `the position of the previous video is never saved on the next one`() = runTest {
        season(2)
        coEvery { streams.unrestrictLink("e2") } coAnswers { awaitCancellation() } // le flux suivant se fait attendre
        val viewModel = viewModel()
        viewModel.open("e1", "Foundation", "t1")
        viewModel.playNext()
        viewModel.onProgress(positionMs = 90_000, durationMs = 100_000)
        coVerify(exactly = 0) { history.save(any()) }
    }

    @Test
    fun `nothing is saved before the video has started`() = runTest {
        val viewModel = viewModel()
        viewModel.open("film", "Matrix", "t1")
        viewModel.onProgress(positionMs = 0, durationMs = 100_000)
        viewModel.onProgress(positionMs = 5_000, durationMs = -1)
        coVerify(exactly = 0) { history.save(any()) }
    }

    @Test
    fun `starting over forgets the position`() = runTest {
        val viewModel = viewModel()
        viewModel.open("film", "Matrix", "t1")
        viewModel.restart()
        coVerify { history.delete("film") }
    }

    // ── Sous-titres ───────────────────────────────────────────────────────────────────────────────

    @Test
    fun `the subtitle language chosen last time is remembered`() = runTest {
        every { preferences.getSubtitleLanguage() } returns flowOf("nl")
        val viewModel = viewModel()
        assertEquals("nl", viewModel.preferredSubtitleLanguage.value)
        viewModel.saveSubtitleLanguage(null)
        coVerify { preferences.setSubtitleLanguage(null) }
    }

    @Test
    fun `a video opened without its torrent has nothing around it`() = runTest {
        val viewModel = viewModel()
        viewModel.open("film", "Matrix", "")
        assertEquals("Matrix", viewModel.nowPlaying.value.name)
        assertNull(viewModel.nowPlaying.value.video)
        coVerify(exactly = 0) { torrents.getTorrentInfo(any()) }
    }
}
