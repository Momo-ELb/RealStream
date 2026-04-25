package be.streaming.realstream.feature.auth

import app.cash.turbine.test
import be.streaming.realstream.core.domain.model.AuthToken
import be.streaming.realstream.core.domain.model.DeviceCode
import be.streaming.realstream.core.domain.usecase.GetDeviceCodeUseCase
import be.streaming.realstream.core.domain.usecase.PollAuthTokenUseCase
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class AuthViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val getDeviceCode: GetDeviceCodeUseCase = mockk()
    private val pollAuthToken: PollAuthTokenUseCase = mockk()
    private lateinit var viewModel: AuthViewModel

    private val fakeDeviceCode = DeviceCode(
        deviceCode = "device_abc",
        userCode = "ABCD-1234",
        verificationUrl = "https://real-debrid.com/device",
        expiresIn = 300,
        interval = 5
    )

    private val fakeToken = AuthToken(
        accessToken = "access_xyz",
        refreshToken = "refresh_xyz",
        expiresIn = 3600,
        tokenType = "Bearer"
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        viewModel = AuthViewModel(getDeviceCode, pollAuthToken)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `startAuth transitions to ShowCode on success`() = runTest {
        coEvery { getDeviceCode() } returns Result.success(fakeDeviceCode)

        viewModel.uiState.test {
            assertEquals(AuthUiState.Idle, awaitItem())
            viewModel.startAuth()
            assertEquals(AuthUiState.Loading, awaitItem())
            val showCode = awaitItem()
            assertTrue(showCode is AuthUiState.ShowCode)
            assertEquals("ABCD-1234", (showCode as AuthUiState.ShowCode).userCode)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `startAuth transitions to Error when getDeviceCode fails`() = runTest {
        coEvery { getDeviceCode() } returns Result.failure(Exception("Network error"))

        viewModel.uiState.test {
            assertEquals(AuthUiState.Idle, awaitItem())
            viewModel.startAuth()
            assertEquals(AuthUiState.Loading, awaitItem())
            val error = awaitItem()
            assertTrue(error is AuthUiState.Error)
            assertEquals("Network error", (error as AuthUiState.Error).message)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `polling transitions to Authenticated on token success`() = runTest {
        coEvery { getDeviceCode() } returns Result.success(fakeDeviceCode)
        coEvery { pollAuthToken("device_abc") } returns Result.success(fakeToken)

        viewModel.uiState.test {
            assertEquals(AuthUiState.Idle, awaitItem())
            viewModel.startAuth()
            assertEquals(AuthUiState.Loading, awaitItem())
            awaitItem() // ShowCode
            assertEquals(AuthUiState.Polling, awaitItem())
            testDispatcher.scheduler.advanceTimeBy(6_000)
            assertEquals(AuthUiState.Authenticated, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `retry cancels previous polling and restarts`() = runTest {
        coEvery { getDeviceCode() } returns Result.success(fakeDeviceCode)

        viewModel.uiState.test {
            assertEquals(AuthUiState.Idle, awaitItem())
            viewModel.startAuth()
            awaitItem() // Loading
            awaitItem() // ShowCode
            viewModel.retry()
            awaitItem() // Polling (from first startAuth)
            awaitItem() // Loading (from retry)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
