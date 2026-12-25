package be.streaming.realstream.core.network.interceptor

import be.streaming.realstream.core.network.di.AuthTokenProvider
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** Jeton expiré : un seul renouvellement, un seul nouvel essai, et la session ne se termine que si Real-Debrid refuse. */
class AuthInterceptorTest {

    private class FakeTokens : AuthTokenProvider {
        var current: String? = "old"
        var next: () -> String? = { "new" }
        var renewals = 0
        var ended = false

        override fun getToken(): String? = current
        override fun renewToken(expired: String): String? {
            assertEquals("old", expired)
            renewals++
            return next()?.also { current = it }
        }
        override fun endSession() {
            ended = true
            current = null
        }
    }

    private val server = MockWebServer()
    private val tokens = FakeTokens()
    private val client = OkHttpClient.Builder().addInterceptor(AuthInterceptor { tokens }).build()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.shutdown()

    private fun answer(vararg codes: Int) = codes.forEach {
        server.enqueue(MockResponse().setResponseCode(it).setBody("réponse $it"))
    }

    private fun get(path: String = "/rest/1.0/user"): Response =
        client.newCall(Request.Builder().url(server.url(path)).build()).execute()

    @Test
    fun `an expired token is renewed and the call replayed`() {
        answer(401, 200)
        assertEquals("réponse 200", get().use { it.body.string() })

        assertEquals("Bearer old", server.takeRequest().getHeader("Authorization"))
        assertEquals("Bearer new", server.takeRequest().getHeader("Authorization"))
        assertEquals(1, tokens.renewals)
        assertFalse(tokens.ended)
    }

    @Test
    fun `the session ends when the new token is refused too, after one retry only`() {
        answer(401, 401)
        assertEquals(401, get().use { it.code })
        assertEquals(2, server.requestCount)
        assertTrue(tokens.ended)
    }

    @Test
    fun `without a new token the refusal reaches the caller`() {
        tokens.next = { null }
        answer(401)
        assertEquals("réponse 401", get().use { it.body.string() })
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `being offline during the renewal does not end the session`() {
        tokens.next = { throw IOException("hors ligne") }
        answer(401)
        assertThrows(IOException::class.java) { get() }
        assertFalse(tokens.ended)
        assertEquals("old", tokens.current)
    }

    @Test
    fun `only a 401 asks for a new token`() {
        listOf(200, 403, 429, 503).forEach { code ->
            answer(code)
            assertEquals(code, get().use { it.code })
        }
        assertEquals(0, tokens.renewals)
    }

    @Test
    fun `oauth calls carry no token and never trigger a renewal`() {
        answer(401)
        assertEquals(401, get("/oauth/v2/token").use { it.code })
        assertNull(server.takeRequest().getHeader("Authorization"))
        assertEquals(0, tokens.renewals)
    }
}
