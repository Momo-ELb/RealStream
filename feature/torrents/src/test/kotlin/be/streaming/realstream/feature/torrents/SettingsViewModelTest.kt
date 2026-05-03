package be.streaming.realstream.feature.torrents

import app.cash.turbine.test
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.core.domain.model.User
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import be.streaming.realstream.core.domain.repository.StreamRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val authRepository: AuthRepository = mockk(relaxed = true)
    private val streamRepository: StreamRepository = mockk()
    private val playerPreferenceRepository: PlayerPreferenceRepository = mockk(relaxed = true)

    private val fakeUser = User(
        id = 1L, username = "marc", email = "marc@test.com",
        type = "premium", premium = 1, expiration = "2026-12-31T00:00:00.000Z", avatar = null
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        every { playerPreferenceRepository.getPreferredPlayer() } returns flowOf(PreferredPlayer.EXOPLAYER)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildVm() = SettingsViewModel(authRepository, streamRepository, playerPreferenceRepository)

    // ── uiState ───────────────────────────────────────────────────────────────

    @Test
    fun `init success emits Loaded with user`() = runTest {
        coEvery { streamRepository.getUser() } returns Result.success(fakeUser)
        val vm = buildVm()

        vm.uiState.test {
            awaitItem() // Loading
            val loaded = awaitItem() as SettingsViewModel.UiState.Loaded
            assertEquals("marc", loaded.user?.username)
            assertTrue(loaded.user?.isPremium == true)
            assertEquals("2026-12-31", loaded.user?.expiration?.take(10))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `init failure emits Loaded with null user`() = runTest {
        coEvery { streamRepository.getUser() } returns Result.failure(Exception("network"))
        val vm = buildVm()

        vm.uiState.test {
            awaitItem() // Loading
            val loaded = awaitItem() as SettingsViewModel.UiState.Loaded
            assertNull(loaded.user)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `logout transitions through LoggingOut then LoggedOut and calls authRepository`() = runTest {
        coEvery { streamRepository.getUser() } returns Result.success(fakeUser)
        val vm = buildVm()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.uiState.test {
            awaitItem() // Loaded (after init)
            vm.logout()
            assertTrue(awaitItem() is SettingsViewModel.UiState.LoggingOut)
            assertTrue(awaitItem() is SettingsViewModel.UiState.LoggedOut)
            cancelAndIgnoreRemainingEvents()
        }
        coVerify(exactly = 1) { authRepository.logout() }
    }

    // ── preferredPlayer ───────────────────────────────────────────────────────

    @Test
    fun `preferredPlayer defaults to EXOPLAYER`() = runTest {
        coEvery { streamRepository.getUser() } returns Result.failure(Exception())
        val vm = buildVm()

        vm.preferredPlayer.test {
            assertEquals(PreferredPlayer.EXOPLAYER, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `preferredPlayer reflects repository value VLC`() = runTest {
        every { playerPreferenceRepository.getPreferredPlayer() } returns flowOf(PreferredPlayer.VLC)
        coEvery { streamRepository.getUser() } returns Result.failure(Exception())
        val vm = buildVm()

        vm.preferredPlayer.test {
            awaitItem() // stateIn émet d'abord son initialValue (EXOPLAYER) avant l'upstream
            testDispatcher.scheduler.advanceUntilIdle()
            assertEquals(PreferredPlayer.VLC, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setPreferredPlayer delegates to repository`() = runTest {
        coEvery { streamRepository.getUser() } returns Result.failure(Exception())
        val vm = buildVm()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.setPreferredPlayer(PreferredPlayer.MX_PLAYER)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) { playerPreferenceRepository.setPreferredPlayer(PreferredPlayer.MX_PLAYER) }
    }

    @Test
    fun `preferredPlayer updates when repository emits new value`() = runTest {
        val playerFlow = MutableStateFlow(PreferredPlayer.EXOPLAYER)
        every { playerPreferenceRepository.getPreferredPlayer() } returns playerFlow
        coEvery { streamRepository.getUser() } returns Result.failure(Exception())
        val vm = buildVm()

        vm.preferredPlayer.test {
            assertEquals(PreferredPlayer.EXOPLAYER, awaitItem())
            playerFlow.value = PreferredPlayer.MX_PLAYER
            assertEquals(PreferredPlayer.MX_PLAYER, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
