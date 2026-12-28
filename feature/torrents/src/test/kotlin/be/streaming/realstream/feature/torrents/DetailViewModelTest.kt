package be.streaming.realstream.feature.torrents

import be.streaming.realstream.core.domain.fake.FakeFavorites
import be.streaming.realstream.core.domain.fake.FakeHistory
import be.streaming.realstream.core.domain.fake.FakeTorrents
import be.streaming.realstream.core.domain.fake.season
import be.streaming.realstream.core.domain.fake.torrent
import be.streaming.realstream.core.domain.fake.watched
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.EpisodeMetadata
import be.streaming.realstream.core.domain.model.UserMessage
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.domain.usecase.DeleteTitleUseCase
import be.streaming.realstream.core.domain.usecase.GetLibraryUseCase
import be.streaming.realstream.core.domain.usecase.GetVideosUseCase
import be.streaming.realstream.core.domain.usecase.SetWatchedUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DetailViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val metadata = mockk<MetadataRepository> {
        coEvery { resolveMetadata(any()) } returns Result.success(null)
        coEvery { resolveSeason(any(), any()) } returns Result.success(emptyList())
    }
    private val history = FakeHistory()
    private val favorites = FakeFavorites()

    private fun viewModel(torrents: FakeTorrents) =
        main.owns(
            DetailViewModel(
                GetLibraryUseCase(torrents), GetVideosUseCase(torrents), metadata, history, SetWatchedUseCase(history), favorites,
                DeleteTitleUseCase(torrents, history, favorites)
            )
        )

    private suspend fun DetailViewModel.ready(accept: (DetailUiState.Ready) -> Boolean = { true }) =
        state.filterIsInstance<DetailUiState.Ready>().first { accept(it) }

    /** Une saison en un seul torrent : liens « lien-1-1 », « lien-1-2 »… */
    private fun foundation(episodes: Int) = season("1", "Foundation", number = 1, episodes = episodes)

    @Test
    fun `the page shows the episodes and the one to watch`() = runTest {
        val viewModel = viewModel(FakeTorrents(foundation(episodes = 3)))
        history.save(watched("lien-1-1", minutes = 60))
        viewModel.open("1")
        val ready = viewModel.ready()
        assertEquals(listOf(1, 2, 3), ready.videos.map { it.episode })
        assertEquals("lien-1-2", ready.next?.video?.link)
    }

    @Test
    fun `a failure says why, and can be retried`() = runTest {
        val torrents = FakeTorrents(foundation(episodes = 2)).apply { details["1"] = Result.failure(ApiException(503)) }
        val viewModel = viewModel(torrents)
        viewModel.open("1")
        assertEquals(UserMessage.SERVICE_UNAVAILABLE, viewModel.state.filterIsInstance<DetailUiState.Failed>().first().message)

        torrents.details.clear()
        viewModel.retry()
        assertEquals(2, viewModel.ready().videos.size)
    }

    /** Au retour du lecteur, la fiche doit déjà savoir ce qui a été vu. */
    @Test
    fun `what was just played is where the page comes back to`() = runTest {
        val viewModel = viewModel(FakeTorrents(foundation(episodes = 3)))
        viewModel.open("1")
        assertEquals(null, viewModel.ready().afterPlaying)

        history.save(watched("lien-1-1", minutes = 60, at = 1))
        assertEquals("L'épisode vu, puis le suivant", "lien-1-2", viewModel.ready { it.afterPlaying != null }.afterPlaying?.link)
        history.save(watched("lien-1-3", minutes = 1, at = 2))
        assertEquals("Ouvert un instant seulement", "lien-1-3", viewModel.ready { "lien-1-3" in it.history }.afterPlaying?.link)
    }

    @Test
    fun `a season is described once, and again only if TMDB did not answer`() = runTest {
        coEvery { metadata.resolveSeason(any(), 1) } returnsMany listOf(
            Result.failure(Exception("hors ligne")), Result.success(listOf(EpisodeMetadata(1, "The Emperor's Peace", null, null, 70)))
        )
        val viewModel = viewModel(FakeTorrents(foundation(episodes = 1)))
        backgroundScope.launch { viewModel.state.collect {} }
        viewModel.open("1")
        viewModel.ready()
        repeat(3) { viewModel.requestSeason(1) }
        assertEquals("The Emperor's Peace", viewModel.episodes.value[1]?.single()?.title)
        coVerify(exactly = 2) { metadata.resolveSeason(any(), 1) }
    }

    @Test
    fun `an episode, then the season, are marked as watched and back`() = runTest {
        val viewModel = viewModel(FakeTorrents(foundation(episodes = 3)))
        backgroundScope.launch { viewModel.state.collect {} }
        viewModel.open("1")
        val videos = viewModel.ready().videos

        viewModel.setWatched(videos.take(1), watched = true)
        assertEquals("lien-1-2", viewModel.ready { it.history.size == 1 }.next?.video?.link)
        viewModel.setWatched(videos, watched = true)
        assertEquals(true, viewModel.ready { it.history.size == 3 }.next?.alreadyWatched)
        viewModel.setWatched(videos, watched = false)
        assertEquals("lien-1-1", viewModel.ready { it.history.isEmpty() }.next?.video?.link)
    }

    @Test
    fun `the page adds to favorites and removes from them`() = runTest {
        val viewModel = viewModel(FakeTorrents(torrent("1", "Dune.2021.mkv")))
        backgroundScope.launch { viewModel.state.collect {} }
        viewModel.open("1")
        assertFalse(viewModel.ready().isFavorite)
        viewModel.toggleFavorite()
        assertTrue(viewModel.ready { it.isFavorite }.isFavorite)
        viewModel.toggleFavorite()
        viewModel.ready { !it.isFavorite }
    }
}
