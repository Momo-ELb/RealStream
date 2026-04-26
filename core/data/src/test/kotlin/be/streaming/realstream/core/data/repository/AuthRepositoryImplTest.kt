package be.streaming.realstream.core.data.repository

import android.content.SharedPreferences
import be.streaming.realstream.core.network.api.RealDebridApiService
import be.streaming.realstream.core.network.dto.DeviceCodeDto
import be.streaming.realstream.core.network.dto.DeviceCredentialsDto
import be.streaming.realstream.core.network.dto.TokenDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

class AuthRepositoryImplTest {

    private val api: RealDebridApiService = mockk()
    private val prefs: SharedPreferences = mockk(relaxed = true)
    private val prefsEditor: SharedPreferences.Editor = mockk(relaxed = true)
    private lateinit var repository: AuthRepositoryImpl

    private val fakeCredentials = DeviceCredentialsDto(
        clientId = "APP_CLIENT_ID",
        clientSecret = "APP_CLIENT_SECRET"
    )
    private val fakeToken = TokenDto("access_xyz", 3600L, "refresh_xyz", "Bearer")

    @Before
    fun setUp() {
        every { prefs.edit() } returns prefsEditor
        every { prefsEditor.putString(any(), any()) } returns prefsEditor
        every { prefsEditor.putLong(any(), any()) } returns prefsEditor
        every { prefsEditor.apply() } returns Unit
        repository = AuthRepositoryImpl(api, prefs)
    }

    // ─── getDeviceCode ─────────────────────────────────────────────────────────

    @Test
    fun `getDeviceCode returns DeviceCode on success`() = runTest {
        val dto = DeviceCodeDto("dev123", "ABCD-1234", "https://rd.com/device", 300, 5)
        coEvery { api.getDeviceCode(any(), any()) } returns Response.success(dto)

        val result = repository.getDeviceCode()
        assertTrue(result.isSuccess)
        val code = result.getOrThrow()
        assertEquals("ABCD-1234", code.userCode)
        assertEquals(5, code.interval)
    }

    @Test
    fun `getDeviceCode returns failure on null body`() = runTest {
        coEvery { api.getDeviceCode(any(), any()) } returns Response.success(null)

        val result = repository.getDeviceCode()
        assertTrue(result.isFailure)
    }

    // ─── pollToken — flux complet en 2 étapes ──────────────────────────────────

    @Test
    fun `pollToken saves token to prefs after full two-step flow`() = runTest {
        coEvery { api.getDeviceCredentials(any(), any()) } returns Response.success(fakeCredentials)
        coEvery { api.getToken(fakeCredentials.clientId, fakeCredentials.clientSecret, any(), any()) } returns
            Response.success(fakeToken)

        val result = repository.pollToken("dev123")
        assertTrue(result.isSuccess)
        assertEquals("access_xyz", result.getOrThrow().accessToken)
        verify { prefsEditor.putString("access_token", "access_xyz") }
        verify { prefsEditor.putString("refresh_token", "refresh_xyz") }
        verify { prefsEditor.putString("oauth_client_id", fakeCredentials.clientId) }
        verify { prefsEditor.putString("oauth_client_secret", fakeCredentials.clientSecret) }
    }

    @Test
    fun `pollToken passes device_code as 'code' to device credentials endpoint`() = runTest {
        val publicClientId = "X245A4XAIBGVM"
        coEvery { api.getDeviceCredentials(publicClientId, "dev123") } returns
            Response.success(fakeCredentials)
        coEvery { api.getToken(any(), any(), any(), any()) } returns Response.success(fakeToken)

        val result = repository.pollToken("dev123")
        assertTrue(result.isSuccess)
        coVerify { api.getDeviceCredentials(publicClientId, "dev123") }
    }

    @Test
    fun `pollToken returns authorization_pending when credentials endpoint returns 403`() = runTest {
        // Real-Debrid retourne 403 {"error":null} pendant l'attente de validation utilisateur
        coEvery { api.getDeviceCredentials(any(), any()) } returns
            Response.error(403, """{"error":null,"error_code":null}""".toResponseBody())

        val result = repository.pollToken("dev123")
        assertTrue(result.isFailure)
        assertEquals("authorization_pending", result.exceptionOrNull()?.message)
    }

    @Test
    fun `pollToken returns failure when token exchange fails after credentials obtained`() = runTest {
        coEvery { api.getDeviceCredentials(any(), any()) } returns Response.success(fakeCredentials)
        coEvery { api.getToken(any(), any(), any(), any()) } returns
            Response.error(400, "bad_request".toResponseBody())

        val result = repository.pollToken("dev123")
        assertTrue(result.isFailure)
    }

    @Test
    fun `pollToken returns failure when credentials body is null`() = runTest {
        coEvery { api.getDeviceCredentials(any(), any()) } returns Response.success(null)

        val result = repository.pollToken("dev123")
        assertTrue(result.isFailure)
    }

    @Test
    fun `pollToken uses client_id and client_secret from credentials in token request`() = runTest {
        coEvery { api.getDeviceCredentials(any(), "device_abc") } returns Response.success(fakeCredentials)
        coEvery { api.getToken("APP_CLIENT_ID", "APP_CLIENT_SECRET", "device_abc", any()) } returns
            Response.success(fakeToken)

        val result = repository.pollToken("device_abc")
        assertTrue(result.isSuccess)
    }

    // ─── autres ────────────────────────────────────────────────────────────────

    @Test
    fun `logout clears all token and credential prefs`() = runTest {
        every { prefsEditor.remove(any()) } returns prefsEditor

        repository.logout()

        verify { prefsEditor.remove("access_token") }
        verify { prefsEditor.remove("refresh_token") }
        verify { prefsEditor.remove("token_expiry") }
        verify { prefsEditor.remove("oauth_client_id") }
        verify { prefsEditor.remove("oauth_client_secret") }
    }

    @Test
    fun `getToken returns stored access token from prefs`() {
        every { prefs.getString("access_token", null) } returns "my_token"
        assertEquals("my_token", repository.getToken())
    }
}
