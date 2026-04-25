package be.streaming.realstream.core.data.repository

import android.content.SharedPreferences
import be.streaming.realstream.core.network.api.RealDebridApiService
import be.streaming.realstream.core.network.dto.DeviceCodeDto
import be.streaming.realstream.core.network.dto.TokenDto
import io.mockk.coEvery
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

    @Before
    fun setUp() {
        every { prefs.edit() } returns prefsEditor
        every { prefsEditor.putString(any(), any()) } returns prefsEditor
        every { prefsEditor.putLong(any(), any()) } returns prefsEditor
        every { prefsEditor.apply() } returns Unit
        repository = AuthRepositoryImpl(api, prefs)
    }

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

    @Test
    fun `pollToken saves token to prefs on success`() = runTest {
        val tokenDto = TokenDto("access_xyz", 3600L, "refresh_xyz", "Bearer")
        coEvery { api.getToken(any(), any(), any(), any()) } returns Response.success(tokenDto)

        val result = repository.pollToken("dev123")
        assertTrue(result.isSuccess)
        verify { prefsEditor.putString("access_token", "access_xyz") }
        verify { prefsEditor.putString("refresh_token", "refresh_xyz") }
    }

    @Test
    fun `pollToken returns failure on HTTP error`() = runTest {
        coEvery { api.getToken(any(), any(), any(), any()) } returns
            Response.error(403, "authorization_pending".toResponseBody())

        val result = repository.pollToken("dev123")
        assertTrue(result.isFailure)
    }

    @Test
    fun `logout clears prefs`() = runTest {
        every { prefsEditor.remove(any()) } returns prefsEditor

        repository.logout()

        verify { prefsEditor.remove("access_token") }
        verify { prefsEditor.remove("refresh_token") }
        verify { prefsEditor.remove("token_expiry") }
    }

    @Test
    fun `getAccessToken returns stored token`() {
        every { prefs.getString("access_token", null) } returns "my_token"
        assertEquals("my_token", repository.getAccessToken())
    }
}
