package be.streaming.realstream.feature.player

import app.cash.turbine.test
import be.streaming.realstream.core.domain.model.StreamLink
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val getStreamUrl: GetStreamUrlUseCase = mockk()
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
        viewModel = PlayerViewModel(getStreamUrl)
    }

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
            cancelAndIgnoreRemainingEvents()
        }

        assertNotNull(viewModel.streamUrl.value)
        assertEquals("https://cdn.real-debrid.com/dl/stream.mp4", viewModel.streamUrl.value)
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
            assertEquals("Lien invalide", error.message)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onPlaybackEnded sets state to Ended`() = runTest {
        viewModel.uiState.test {
            awaitItem() // Idle
            viewModel.onPlaybackEnded()
            assertEquals(PlayerUiState.Ended, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onPlaybackError sets Error state`() = runTest {
        viewModel.uiState.test {
            awaitItem() // Idle
            viewModel.onPlaybackError("Erreur de buffer")
            val error = awaitItem()
            assertTrue(error is PlayerUiState.Error)
            assertEquals("Erreur de buffer", (error as PlayerUiState.Error).message)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
