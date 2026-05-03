package be.streaming.realstream.feature.torrents

import app.cash.turbine.test
import be.streaming.realstream.core.domain.model.User
import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.StreamRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    private val fakeUser = User(
        id = 1L, username = "marc", email = "marc@test.com",
        type = "premium", premium = 1, expiration = "2026-12-31T00:00:00.000Z", avatar = null
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `init success emits Loaded with user`() = runTest {
        coEvery { streamRepository.getUser() } returns Result.success(fakeUser)
        val vm = SettingsViewModel(authRepository, streamRepository)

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
        val vm = SettingsViewModel(authRepository, streamRepository)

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
        val vm = SettingsViewModel(authRepository, streamRepository)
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
}
