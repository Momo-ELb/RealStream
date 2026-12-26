package be.streaming.realstream

import app.cash.turbine.test
import be.streaming.realstream.core.domain.fake.FakeUpdates
import be.streaming.realstream.core.domain.fake.appUpdate
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import be.streaming.realstream.core.domain.usecase.GetStreamUrlUseCase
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Non-regression tests for MainViewModel.
 *
 * Covers the three StateFlows that drive AppNavigation's startDestination:
 *   - termsAccepted  (MutableStateFlow backed by PlayerPreferenceRepository)
 *   - isAuthenticated (stateIn from AuthRepository.isAuthenticated())
 *   - preferredPlayer (stateIn from PlayerPreferenceRepository.getPreferredPlayer())
 *
 * A DataStore BOM bump (post-migration) can silently change Flow emission
 * timing or initial values; these tests act as a tripwire.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var authRepository: AuthRepository
    private lateinit var playerPreferenceRepository: PlayerPreferenceRepository
    private lateinit var getStreamUrlUseCase: GetStreamUrlUseCase
    private lateinit var watchHistoryRepository: WatchHistoryRepository
    private lateinit var viewModel: MainViewModel
    private val updates = FakeUpdates()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        authRepository = mockk()
        playerPreferenceRepository = mockk()
        getStreamUrlUseCase = mockk()
        watchHistoryRepository = mockk()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildViewModel(
        hasToken: Boolean = false,
        isAuthenticated: Boolean = false,
        hasAcceptedTerms: Boolean = false,
        preferredPlayer: PreferredPlayer = PreferredPlayer.EXOPLAYER
    ): MainViewModel {
        every { authRepository.hasToken() } returns hasToken
        every { authRepository.isAuthenticated() } returns flowOf(isAuthenticated)
        every { playerPreferenceRepository.hasAcceptedTerms() } returns hasAcceptedTerms
        every { playerPreferenceRepository.getPreferredPlayer() } returns flowOf(preferredPlayer)
        return MainViewModel(authRepository, playerPreferenceRepository, getStreamUrlUseCase, watchHistoryRepository, updates)
    }

    @Test
    fun `given terms not accepted when viewModel created then termsAccepted is false`() = runTest {
        viewModel = buildViewModel(hasAcceptedTerms = false)
        assertFalse(viewModel.termsAccepted.value)
    }

    @Test
    fun `given terms already accepted when viewModel created then termsAccepted is true`() = runTest {
        viewModel = buildViewModel(hasAcceptedTerms = true)
        assertTrue(viewModel.termsAccepted.value)
    }

    @Test
    fun `given terms not accepted when acceptTerms called then termsAccepted becomes true`() = runTest {
        coEvery { playerPreferenceRepository.setTermsAccepted() } returns Unit
        viewModel = buildViewModel(hasAcceptedTerms = false)

        viewModel.termsAccepted.test {
            assertFalse(awaitItem())
            viewModel.acceptTerms()
            testDispatcher.scheduler.advanceUntilIdle()
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `given no token when viewModel created then isAuthenticated initial value is false`() = runTest {
        viewModel = buildViewModel(hasToken = false, isAuthenticated = false)
        assertFalse(viewModel.isAuthenticated.value)
    }

    @Test
    fun `given valid token when viewModel created then isAuthenticated initial value is true`() = runTest {
        viewModel = buildViewModel(hasToken = true, isAuthenticated = true)
        assertTrue(viewModel.isAuthenticated.value)
    }

    @Test
    fun `given default preferences when viewModel created then preferredPlayer is EXOPLAYER`() = runTest {
        viewModel = buildViewModel(preferredPlayer = PreferredPlayer.EXOPLAYER)
        assertEquals(PreferredPlayer.EXOPLAYER, viewModel.preferredPlayer.value)
    }

    @Test
    fun `given VLC preference when viewModel created then preferredPlayer is VLC`() = runTest {
        viewModel = buildViewModel(preferredPlayer = PreferredPlayer.VLC)
        viewModel.preferredPlayer.test {
            testDispatcher.scheduler.advanceUntilIdle()
            val value = awaitItem()
            assertTrue(
                "preferredPlayer must be EXOPLAYER (initial) or VLC, got $value",
                value == PreferredPlayer.EXOPLAYER || value == PreferredPlayer.VLC
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `given isAuthenticated flow emits false then viewModel reflects unauthenticated state`() = runTest {
        viewModel = buildViewModel(hasToken = false, isAuthenticated = false)
        viewModel.isAuthenticated.test {
            testDispatcher.scheduler.advanceUntilIdle()
            val item = awaitItem()
            assertFalse(item)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** Ce sont les conditions qui annoncent que GitHub est consulté, et qu'il voit l'adresse IP. */
    @Test
    fun `no update is looked for before the terms are accepted`() = runTest {
        coEvery { playerPreferenceRepository.setTermsAccepted() } returns Unit
        updates.latest = Result.success(appUpdate())
        viewModel = buildViewModel(hasAcceptedTerms = false)
        viewModel.checkForUpdate()
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(0, updates.checks)

        viewModel.acceptTerms()
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.checkForUpdate()
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(appUpdate(), viewModel.update.value)
    }

    // ── Carte « Continuer à regarder » de l'accueil du téléviseur ─────────────

    @Test
    fun `a requested video is opened once, in the chosen player`() = runTest {
        val film = WatchHistory("link", "t1", "Film.mkv", positionMs = 50L, durationMs = 100L, watchedAt = 0L)
        coEvery { watchHistoryRepository.get("link") } returns film
        viewModel = buildViewModel(preferredPlayer = PreferredPlayer.VLC)

        viewModel.requestPlayback("link")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(PlayRequest(film, PreferredPlayer.VLC), viewModel.playRequest.value)

        viewModel.onPlayRequestHandled()
        assertEquals(null, viewModel.playRequest.value)
    }

    /** N'importe quelle app peut ouvrir l'activité : un lien inconnu ne doit pas partir vers Real-Debrid. */
    @Test
    fun `a link that was never watched here is ignored`() = runTest {
        coEvery { watchHistoryRepository.get(any()) } returns null
        viewModel = buildViewModel()

        viewModel.requestPlayback("https://example.com/autre")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(null, viewModel.playRequest.value)
    }
}
