package be.streaming.realstream.core.network.security

import be.streaming.realstream.core.network.api.RealDebridApiService
import be.streaming.realstream.core.network.di.AuthTokenProvider
import be.streaming.realstream.core.network.di.NetworkModule
import be.streaming.realstream.core.network.dto.DeviceCredentialsDto
import be.streaming.realstream.core.network.dto.TokenDto
import be.streaming.realstream.core.network.interceptor.AuthInterceptor
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/** Le jeton Real-Debrid et les codes OAuth ne sortent ni dans les logs, ni vers un autre serveur. */
class NetworkSecretsTest {

    private val server = MockWebServer()
    private val otherServer = MockWebServer()
    private val logs = mutableListOf<String>()

    private var token: String? = TOKEN
    private val tokens = object : AuthTokenProvider {
        override fun getToken(): String? = token
        override fun renewToken(expired: String): String? = null
        override fun endSession() = Unit
    }

    private val client = OkHttpClient.Builder()
        .addInterceptor(AuthInterceptor { tokens })
        .addInterceptor(NetworkModule.httpLogging { logs += it })
        .build()

    private val api: RealDebridApiService by lazy {
        Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(RealDebridApiService::class.java)
    }

    @Before
    fun setUp() {
        server.start()
        otherServer.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
        otherServer.shutdown()
    }

    private fun assertNotLogged(vararg secrets: String) {
        assertTrue("Le journal HTTP du build debug devrait contenir la requête", logs.isNotEmpty())
        secrets.forEach { secret ->
            assertFalse("« $secret » est dans le journal HTTP :\n${logs.joinToString("\n")}", logs.any { secret in it })
        }
    }

    @Test
    fun `oauth exchange leaves no token, code or client secret in the http log`() = runTest {
        server.enqueue(MockResponse().setBody("""{"client_id":"$CLIENT_ID","client_secret":"$CLIENT_SECRET"}"""))
        server.enqueue(
            MockResponse().setBody(
                """{"access_token":"new-access","expires_in":3600,"refresh_token":"new-refresh","token_type":"Bearer"}"""
            )
        )

        server.enqueue(MockResponse().setBody("""{"access_token":"renewed","expires_in":3600,"token_type":"Bearer"}"""))

        api.getDeviceCredentials(clientId = CLIENT_ID, deviceCode = DEVICE_CODE)
        api.getToken(clientId = CLIENT_ID, clientSecret = CLIENT_SECRET, code = DEVICE_CODE)
        api.refreshToken(clientId = CLIENT_ID, clientSecret = CLIENT_SECRET, refreshToken = "refresh-value").execute()

        assertNotLogged(
            TOKEN, CLIENT_ID, CLIENT_SECRET, DEVICE_CODE, "new-access", "new-refresh", "refresh-value", "renewed"
        )
    }

    @Test
    fun `token is sent as bearer header, never in the url`() = runTest {
        server.enqueue(MockResponse().setBody("[]"))
        api.getTorrents()

        val request = server.takeRequest()
        assertEquals("Bearer $TOKEN", request.getHeader("Authorization"))
        assertFalse(request.path!!.contains(TOKEN))
    }

    @Test
    fun `no authorization header without a token`() = runTest {
        token = null
        server.enqueue(MockResponse().setBody("[]"))
        api.getTorrents()
        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `token does not follow a redirect to another server`() {
        // « localhost » et « 127.0.0.1 » sont deux hôtes différents pour OkHttp
        val elsewhere = otherServer.url("/steal").newBuilder().host("127.0.0.1").build()
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", elsewhere.toString()))
        otherServer.enqueue(MockResponse().setBody("ok"))

        val start = server.url("/rest/1.0/user").newBuilder().host("localhost").build()
        client.newCall(Request.Builder().url(start).build()).execute().close()

        assertEquals("Bearer $TOKEN", server.takeRequest().getHeader("Authorization"))
        assertNull(otherServer.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `oauth dtos never print their secrets`() {
        val printed = "${DeviceCredentialsDto(CLIENT_ID, CLIENT_SECRET)} ${TokenDto(TOKEN, 3600, "refresh-value", "Bearer")}"
        listOf(CLIENT_ID, CLIENT_SECRET, TOKEN, "refresh-value").forEach { assertFalse(printed, it in printed) }
    }

    private companion object {
        const val TOKEN = "current-access"
        const val CLIENT_ID = "user-client-id"
        const val CLIENT_SECRET = "user-client-key"
        const val DEVICE_CODE = "device-code-value"
    }
}
