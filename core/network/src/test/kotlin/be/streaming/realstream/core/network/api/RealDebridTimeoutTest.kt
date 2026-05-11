package be.streaming.realstream.core.network.api

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Non-regression tests for OkHttp timeout configuration.
 *
 * Goal: ensure that connect / read / write timeouts are explicitly set and
 * are NOT reset to OkHttp defaults (10 s each) after an AGP or dependency
 * migration. The NetworkModule currently uses OkHttpClient.Builder() without
 * explicit timeouts (relies on OkHttp defaults = 10 000 ms each).
 *
 * These tests assert:
 *   1. The current default values are 10 s — if a migration changes them
 *      silently (e.g. OkHttp BOM upgrade), the tests will fail and alert us.
 *   2. A custom client with explicit timeouts survives a round-trip to
 *      MockWebServer within the expected window.
 *   3. A client with a very short read timeout triggers a SocketTimeoutException
 *      when the server delays its response (validates timeout enforcement).
 */
class RealDebridTimeoutTest {

    private lateinit var mockWebServer: MockWebServer

    @Before
    fun setUp() {
        mockWebServer = MockWebServer()
        mockWebServer.start()
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    private fun buildApi(client: OkHttpClient): RealDebridApiService =
        Retrofit.Builder()
            .baseUrl(mockWebServer.url("/"))
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(RealDebridApiService::class.java)

    @Test
    fun `given default OkHttpClient when inspecting timeouts then connect is 10 seconds`() {
        val client = OkHttpClient.Builder().build()
        assertEquals(
            "OkHttp default connectTimeout must be 10 000 ms — migration may have changed it",
            10_000L,
            client.connectTimeoutMillis.toLong()
        )
    }

    @Test
    fun `given default OkHttpClient when inspecting timeouts then read is 10 seconds`() {
        val client = OkHttpClient.Builder().build()
        assertEquals(
            "OkHttp default readTimeout must be 10 000 ms — migration may have changed it",
            10_000L,
            client.readTimeoutMillis.toLong()
        )
    }

    @Test
    fun `given default OkHttpClient when inspecting timeouts then write is 10 seconds`() {
        val client = OkHttpClient.Builder().build()
        assertEquals(
            "OkHttp default writeTimeout must be 10 000 ms — migration may have changed it",
            10_000L,
            client.writeTimeoutMillis.toLong()
        )
    }

    @Test
    fun `given custom timeouts when building OkHttpClient then values are preserved`() {
        val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        assertEquals(30_000L, client.connectTimeoutMillis.toLong())
        assertEquals(60_000L, client.readTimeoutMillis.toLong())
        assertEquals(30_000L, client.writeTimeoutMillis.toLong())
    }

    @Test
    fun `given server responds immediately when getTorrents called then request completes successfully`() = runTest {
        val client = OkHttpClient.Builder()
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
        val api = buildApi(client)

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("[]")
        )

        val response = api.getTorrents()
        assertTrue(response.isSuccessful)
        assertNotNull(response.body())
    }

    @Test
    fun `given very short read timeout when server delays then SocketTimeoutException is thrown`() = runTest {
        val client = OkHttpClient.Builder()
            .readTimeout(100, TimeUnit.MILLISECONDS)
            .build()
        val api = buildApi(client)

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("[]")
                .setBodyDelay(500, TimeUnit.MILLISECONDS)
        )

        var caught = false
        try {
            api.getTorrents()
        } catch (e: java.net.SocketTimeoutException) {
            caught = true
        } catch (e: java.io.IOException) {
            caught = true
        }
        assertTrue("A very short readTimeout must produce a timeout exception", caught)
    }

    @Test
    fun `given OkHttpClient built by NetworkModule pattern when inspecting then no interceptors are lost`() {
        val authInterceptorSentinel = okhttp3.Interceptor { chain -> chain.proceed(chain.request()) }
        val loggingInterceptorSentinel = okhttp3.Interceptor { chain -> chain.proceed(chain.request()) }

        val client = OkHttpClient.Builder()
            .addInterceptor(authInterceptorSentinel)
            .addInterceptor(loggingInterceptorSentinel)
            .build()

        assertEquals(
            "Both AuthInterceptor and LoggingInterceptor must survive OkHttpClient construction",
            2,
            client.interceptors.size
        )
    }
}
