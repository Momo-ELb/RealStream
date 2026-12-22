package be.streaming.realstream.feature.auth

import android.util.Log
import app.cash.turbine.test
import be.streaming.realstream.core.domain.model.AuthToken
import be.streaming.realstream.core.domain.model.DeviceCode
import be.streaming.realstream.core.domain.usecase.GetDeviceCodeUseCase
import be.streaming.realstream.core.domain.usecase.PollAuthTokenUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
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
        coEvery { pollAuthToken(any()) } returns Result.failure(Exception("authorization_pending"))
        viewModel = AuthViewModel(getDeviceCode, pollAuthToken)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `startAuth transitions to Polling with code data on success`() = runTest {
        coEvery { getDeviceCode() } returns Result.success(fakeDeviceCode)

        viewModel.uiState.test {
            assertEquals(AuthUiState.Idle, awaitItem())
            viewModel.startAuth()
            assertEquals(AuthUiState.Loading, awaitItem())
            val polling = awaitItem()
            assertTrue(polling is AuthUiState.Polling)
            assertEquals("ABCD-1234", (polling as AuthUiState.Polling).userCode)
            assertEquals("https://real-debrid.com/device", polling.verificationUrl)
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
            assertEquals(AuthErrorType.UNKNOWN, (error as AuthUiState.Error).errorType)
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
            val polling = awaitItem()
            assertTrue(polling is AuthUiState.Polling)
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
            awaitItem() // Polling (from first startAuth)
            viewModel.retry()
            awaitItem() // Loading (from retry)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `login writes neither the device code nor the tokens to logcat`() = runTest {
        val lines = mutableListOf<String>()
        mockkStatic(Log::class)
        try {
            every { Log.d(any(), capture(lines)) } returns 0
            every { Log.w(any(), capture(lines)) } returns 0
            every { Log.e(any(), capture(lines)) } returns 0
            coEvery { getDeviceCode() } returns Result.success(fakeDeviceCode)
            coEvery { pollAuthToken(any()) } returns Result.success(fakeToken)

            viewModel.startAuth()
            testDispatcher.scheduler.advanceUntilIdle()
        } finally {
            unmockkStatic(Log::class)
        }
        assertEquals(AuthUiState.Authenticated, viewModel.uiState.value)
        assertTrue(lines.isNotEmpty())
        listOf("device_abc", "access_xyz", "refresh_xyz", "access_xyz".take(4)).forEach { secret ->
            assertTrue("« $secret » dans logcat : $lines", lines.none { secret in it })
        }
    }
}
