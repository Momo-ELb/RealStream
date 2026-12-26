package be.streaming.realstream.feature.auth

import android.util.Log
import app.cash.turbine.test
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.AuthToken
import be.streaming.realstream.core.domain.model.DeviceCode
import be.streaming.realstream.core.domain.model.UserMessage
import be.streaming.realstream.core.domain.usecase.GetDeviceCodeUseCase
import be.streaming.realstream.core.domain.usecase.PollAuthTokenUseCase
import io.mockk.coEvery
import io.mockk.coVerify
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
import java.net.SocketTimeoutException
import java.net.UnknownHostException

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
    fun `startAuth shows the code and how long it is valid`() = runTest {
        coEvery { getDeviceCode() } returns Result.success(fakeDeviceCode)

        viewModel.uiState.test {
            assertEquals(AuthUiState.Idle, awaitItem())
            viewModel.startAuth()
            assertEquals(AuthUiState.Loading, awaitItem())
            assertEquals(AuthUiState.Waiting("ABCD-1234", "https://real-debrid.com/device", minutesLeft = 5), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `startAuth transitions to Error when getDeviceCode fails`() = runTest {
        coEvery { getDeviceCode() } returns Result.failure(UnknownHostException("api.real-debrid.com"))

        viewModel.uiState.test {
            assertEquals(AuthUiState.Idle, awaitItem())
            viewModel.startAuth()
            assertEquals(AuthUiState.Loading, awaitItem())
            assertEquals(AuthUiState.Error(UserMessage.OFFLINE), awaitItem())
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
            assertTrue(awaitItem() is AuthUiState.Waiting)
            testDispatcher.scheduler.advanceTimeBy(6_000)
            assertEquals(AuthUiState.Authenticated, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** Le Wi-Fi décroche pendant que l'utilisateur saisit le code sur son téléphone : le code affiché reste le bon. */
    @Test
    fun `a passing failure keeps the code on screen`() = runTest {
        coEvery { getDeviceCode() } returns Result.success(fakeDeviceCode)
        coEvery { pollAuthToken("device_abc") } returnsMany listOf(
            Result.failure(SocketTimeoutException()), Result.failure(ApiException(503)), Result.success(fakeToken)
        )

        viewModel.startAuth()
        testDispatcher.scheduler.advanceTimeBy(11_000)
        assertTrue("${viewModel.uiState.value}", viewModel.uiState.value is AuthUiState.Waiting)
        testDispatcher.scheduler.advanceTimeBy(5_000)
        assertEquals(AuthUiState.Authenticated, viewModel.uiState.value)
    }

    @Test
    fun `a refused code stops the polling, an ignored one expires`() = runTest {
        coEvery { getDeviceCode() } returns Result.success(fakeDeviceCode)
        coEvery { pollAuthToken("device_abc") } returns Result.failure(ApiException(400, "invalid_code"))
        viewModel.startAuth()
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(AuthUiState.Error(UserMessage.UNEXPECTED), viewModel.uiState.value)

        coEvery { pollAuthToken("device_abc") } returns Result.failure(Exception("authorization_pending"))
        viewModel.retry()
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(AuthUiState.CodeExpired, viewModel.uiState.value)
    }

    /** L'app abandonnait au bout de cinq minutes un code encore bon pour vingt-cinq. */
    @Test
    fun `the code is awaited as long as Real-Debrid accepts it`() = runTest {
        coEvery { getDeviceCode() } returns Result.success(fakeDeviceCode.copy(expiresIn = 1_800))
        viewModel.startAuth()
        testDispatcher.scheduler.advanceTimeBy(29 * 60_000L + 1_000)
        assertEquals(1, (viewModel.uiState.value as AuthUiState.Waiting).minutesLeft)

        coEvery { pollAuthToken("device_abc") } returns Result.success(fakeToken)
        testDispatcher.scheduler.advanceTimeBy(6_000)
        assertEquals(AuthUiState.Authenticated, viewModel.uiState.value)
    }

    /** L'écran est recomposé (langue, retour d'une autre app) : le code tapé sur le téléphone ne doit pas changer. */
    @Test
    fun `starting again keeps the code already shown`() = runTest {
        coEvery { getDeviceCode() } returns Result.success(fakeDeviceCode)
        repeat(2) {
            viewModel.startAuth()
            testDispatcher.scheduler.advanceTimeBy(1_000)
        }
        coVerify(exactly = 1) { getDeviceCode() }
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @Test
    fun `retry cancels previous polling and restarts`() = runTest {
        coEvery { getDeviceCode() } returns Result.success(fakeDeviceCode)

        viewModel.uiState.test {
            assertEquals(AuthUiState.Idle, awaitItem())
            viewModel.startAuth()
            awaitItem() // Loading
            awaitItem() // Waiting (from first startAuth)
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
