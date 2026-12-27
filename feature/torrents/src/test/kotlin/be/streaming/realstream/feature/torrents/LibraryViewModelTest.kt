package be.streaming.realstream.feature.torrents

import be.streaming.realstream.core.domain.fake.FakeFavorites
import be.streaming.realstream.core.domain.fake.FakeHistory
import be.streaming.realstream.core.domain.fake.FakeTorrents
import be.streaming.realstream.core.domain.fake.torrent
import be.streaming.realstream.core.domain.fake.watched
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.Favorite
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.domain.model.UserMessage
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.usecase.DeleteTitleUseCase
import be.streaming.realstream.core.domain.usecase.GetLibraryUseCase
import be.streaming.realstream.core.domain.usecase.GetVideosUseCase
import be.streaming.realstream.core.domain.usecase.SetWatchedUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val dune = torrent("1", "Dune.2021.mkv")
    private val history = FakeHistory()
    private val favorites = FakeFavorites()
    private val metadata = mockk<MetadataRepository> { coEvery { resolveMetadata(any()) } returns Result.success(null) }
    private val preferences = mockk<PlayerPreferenceRepository> { every { getLanguage() } returns flowOf("fr") }

    private fun viewModel(torrents: FakeTorrents, history: FakeHistory = this.history, favorites: FakeFavorites = this.favorites) =
        main.owns(
            LibraryViewModel(
                GetLibraryUseCase(torrents), GetVideosUseCase(torrents), torrents, history, SetWatchedUseCase(history), favorites,
                DeleteTitleUseCase(torrents, history, favorites), metadata, preferences
            )
        )

    /** Le rangement se fait hors du fil principal : on attend l'état, on ne le lit pas. */
    private suspend inline fun <reified T : LibraryUiState> LibraryViewModel.awaitState(crossinline accept: (T) -> Boolean = { true }): T =
        state.filterIsInstance<T>().first { accept(it) }

    private suspend fun LibraryViewModel.library() = awaitState<LibraryUiState.Ready>().library

    // ── Ce que l'écran montre ─────────────────────────────────────────────────────────────────────

    @Test
    fun `the library kept on the device is there before Real-Debrid answers`() = runTest {
        val ready = viewModel(FakeTorrents(dune)).awaitState<LibraryUiState.Ready>()
        assertEquals("Dune 2021", ready.library.movies.single().name)
        assertNull(ready.outdated)
    }

    @Test
    fun `a first launch waits, then shows what the account holds`() = runTest {
        val torrents = FakeTorrents().apply { onAccount = Result.success(listOf(dune)) }
        val viewModel = viewModel(torrents)
        assertEquals(LibraryUiState.Loading, viewModel.state.value)
        viewModel.update()
        assertEquals(1, viewModel.library().movies.size)
    }

    @Test
    fun `an empty account is not an error`() = runTest {
        val viewModel = viewModel(FakeTorrents())
        viewModel.update()
        viewModel.awaitState<LibraryUiState.Empty>()
    }

    @Test
    fun `without a library, a failure says why and can be retried`() = runTest {
        val torrents = FakeTorrents().apply { onAccount = Result.failure(ApiException(503)) }
        val viewModel = viewModel(torrents)
        viewModel.update()
        assertEquals(UserMessage.SERVICE_UNAVAILABLE, viewModel.awaitState<LibraryUiState.Failed>().message)

        torrents.onAccount = Result.success(listOf(dune))
        viewModel.update()
        assertEquals(1, viewModel.library().movies.size)
    }

    /** Hors ligne, on garde la dernière bibliothèque connue, et on dit qu'elle n'est plus à jour. */
    @Test
    fun `with a library, a failure is only a notice`() = runTest {
        val torrents = FakeTorrents(dune).apply { onAccount = Result.failure(UnknownHostException()) }
        val viewModel = viewModel(torrents)
        viewModel.update()
        val ready = viewModel.awaitState<LibraryUiState.Ready> { it.outdated != null }
        assertEquals(UserMessage.OFFLINE, ready.outdated)
        assertEquals(1, ready.library.movies.size)
    }

    // ── Suppression ───────────────────────────────────────────────────────────────────────────────

    @Test
    fun `nothing is deleted without a yes, and a refusal can be retried`() = runTest {
        val torrents = FakeTorrents(dune, torrent("2", "Alien.1979.mkv")).apply { undeletable += "1" }
        val viewModel = viewModel(torrents)
        val title = viewModel.library().movies.first { it.name == "Dune 2021" }

        viewModel.deleter.ask(title)
        assertEquals(Deletion.Asked(title), viewModel.deleter.deletion.value)
        viewModel.deleter.close()
        viewModel.deleter.confirm()
        assertNull("Une réponse sans question", viewModel.deleter.deletion.value)

        viewModel.deleter.ask(title)
        viewModel.deleter.confirm()
        assertEquals(Deletion.Failed(title, UserMessage.SERVICE_UNAVAILABLE), viewModel.deleter.deletion.value)
        assertEquals(2, viewModel.library().movies.size)

        torrents.undeletable.clear()
        viewModel.deleter.confirm()
        assertEquals(Deletion.Done(title), viewModel.deleter.deletion.value)
        viewModel.awaitState<LibraryUiState.Ready> { it.library.movies.size == 1 }
    }

    // ── Mises à jour ──────────────────────────────────────────────────────────────────────────────

    private fun TestScope.keepUpToDate(viewModel: LibraryViewModel) {
        backgroundScope.launch { viewModel.state.collect {} }
        backgroundScope.launch { viewModel.keepUpToDate() }
        runCurrent()
    }

    @Test
    fun `the library is updated when it is shown, then every ten minutes`() = runTest {
        val torrents = FakeTorrents(dune)
        val viewModel = viewModel(torrents)
        viewModel.library()
        keepUpToDate(viewModel)
        assertEquals("En arrivant", 1, torrents.refreshes)
        advanceTimeBy(9 * 60_000L)
        assertEquals(1, torrents.refreshes)
        advanceTimeBy(2 * 60_000L)
        assertEquals(2, torrents.refreshes)
    }

    @Test
    fun `coming back right away does not ask again`() = runTest {
        val torrents = FakeTorrents(dune)
        val viewModel = viewModel(torrents)
        keepUpToDate(viewModel)
        keepUpToDate(viewModel)
        assertEquals(1, torrents.refreshes)
    }

    @Test
    fun `a file on its way is followed closely`() = runTest {
        val torrents = FakeTorrents(torrent("9", "Alien.mkv", status = TorrentStatus.DOWNLOADING))
        val viewModel = viewModel(torrents)
        assertTrue(viewModel.library().isSomethingArriving)
        keepUpToDate(viewModel)
        advanceTimeBy(31_000L)
        assertEquals(2, torrents.refreshes)
    }

    // ── Actions ───────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `a title becomes a favorite, then no longer is`() = runTest {
        val viewModel = viewModel(FakeTorrents(dune))
        val title = viewModel.library().movies.single()
        backgroundScope.launch { viewModel.state.collect {} }

        viewModel.toggleFavorite(title)
        viewModel.awaitState<LibraryUiState.Ready> { it.library.isFavorite(title) }
        viewModel.toggleFavorite(title)
        viewModel.awaitState<LibraryUiState.Ready> { !it.library.isFavorite(title) }
    }

    @Test
    fun `removing a series from favorites forgets every torrent it was one by`() = runTest {
        val series = torrent("5", "Foundation.S02E01.mkv")
        val favorites = FakeFavorites(Favorite("ancien", "Foundation.S01E01.mkv", 1), Favorite("5", series.filename, 2), Favorite("1", dune.filename, 3))
        val viewModel = viewModel(FakeTorrents(series, dune), favorites = favorites)
        viewModel.toggleFavorite(viewModel.library().shows.single())
        assertEquals(listOf("1"), favorites.observeFavorites().first().map { it.torrentId })
    }

    @Test
    fun `forgetting a position removes the video from the ones to resume`() = runTest {
        val viewModel = viewModel(FakeTorrents(dune), history = FakeHistory(watched("lien-1", minutes = 30)))
        viewModel.forgetPosition(viewModel.library().started.single())
        viewModel.awaitState<LibraryUiState.Ready> { it.library.started.isEmpty() }
    }

    @Test
    fun `play picks the episode that follows the last one seen`() = runTest {
        val torrents = FakeTorrents(torrent("1", "Foundation.S01E01.mkv"), torrent("2", "Foundation.S01E02.mkv"))
        val viewModel = viewModel(torrents, history = FakeHistory(watched("lien-1", minutes = 60)))
        val next = viewModel.nextVideo(viewModel.library().shows.single()).getOrThrow()
        assertEquals("lien-2", next?.video?.link)
    }

    @Test
    fun `search finds a title by its translated name once it is known`() = runTest {
        val film = torrent("1", "Spirited.Away.mkv")
        coEvery { metadata.resolveMetadata(film.filename) } returns
            Result.success(MediaMetadata.Movie("Le Voyage de Chihiro", null, null, null, 2001, 8.5, emptyList(), 125))
        val viewModel = viewModel(FakeTorrents(film, dune))
        viewModel.requestMetadata(viewModel.library().movies.first { it.name == "Spirited Away" })
        viewModel.search("chihiro")
        assertEquals(listOf("Spirited Away"), viewModel.results.first { it?.size == 1 }?.map { it.name })
    }
}
