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

class RealDebridApiServiceTest {

    private lateinit var mockWebServer: MockWebServer
    private lateinit var api: RealDebridApiService

    @Before
    fun setUp() {
        mockWebServer = MockWebServer()
        mockWebServer.start()
        api = Retrofit.Builder()
            .baseUrl(mockWebServer.url("/"))
            .client(OkHttpClient.Builder().build())
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(RealDebridApiService::class.java)
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun `getTorrents returns list on 200`() = runTest {
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """[{"id":"abc","hash":"dead","filename":"movie.mkv",
                    "bytes":1000,"status":"downloaded","progress":100,
                    "seeders":0,"speed":0,"added":"2026-01-01","links":["https://link1"]}]"""
                )
        )
        val response = api.getTorrents()
        assertTrue(response.isSuccessful)
        val body = response.body()
        assertNotNull(body)
        assertEquals(1, body!!.size)
        assertEquals("abc", body[0].id)
        assertEquals("movie.mkv", body[0].filename)
        assertEquals("/rest/1.0/torrents?page=1&limit=50", mockWebServer.takeRequest().path)
    }

    @Test
    fun `getTorrents returns 401 on unauthorized`() = runTest {
        mockWebServer.enqueue(MockResponse().setResponseCode(401))
        val response = api.getTorrents()
        assertEquals(401, response.code())
    }

    /**
     * Régression : Real-Debrid renvoie HTTP 204 No Content quand on envoie offset=0,
     * même quand le compte contient des torrents. Le paramètre `page` (1-indexed) doit
     * être utilisé à la place. Ce test garantit qu'on n'envoie JAMAIS offset à l'API.
     */
    @Test
    fun `getTorrents never sends offset query param`() = runTest {
        mockWebServer.enqueue(MockResponse().setResponseCode(204))
        api.getTorrents()
        val path = mockWebServer.takeRequest().path ?: ""
        assertTrue(
            "Path must use 'page' not 'offset' (RD API bug avec offset=0). Path actuel: $path",
            path.contains("page=") && !path.contains("offset=")
        )
    }

    @Test
    fun `getTorrents page param is 1-indexed by default`() = runTest {
        mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody("[]"))
        api.getTorrents()
        val path = mockWebServer.takeRequest().path ?: ""
        assertTrue("Path must contain page=1, got: $path", path.contains("page=1"))
    }

    @Test
    fun `unrestrictLink returns stream link on 200`() = runTest {
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """{"id":"s1","filename":"movie.mp4","mimeType":"video/mp4",
                    "filesize":8000000,"link":"https://orig","host":"rd.com",
                    "download":"https://cdn/dl/movie.mp4"}"""
                )
        )
        val response = api.unrestrictLink("https://orig")
        assertTrue(response.isSuccessful)
        assertEquals("https://cdn/dl/movie.mp4", response.body()!!.download)
        assertEquals("/rest/1.0/unrestrict/link", mockWebServer.takeRequest().path)
    }

    @Test
    fun `getDeviceCode returns code on 200`() = runTest {
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """{"device_code":"dev123","user_code":"ABCD-1234",
                    "verification_url":"https://rd.com/device",
                    "expires_in":300,"interval":5}"""
                )
        )
        val response = api.getDeviceCode("X245A4XAIBGVM")
        assertTrue(response.isSuccessful)
        val body = response.body()!!
        assertEquals("ABCD-1234", body.userCode)
        assertEquals(5, body.interval)
        val request = mockWebServer.takeRequest()
        assertEquals("GET", request.method)
        assertTrue(request.path!!.startsWith("/oauth/v2/device/code"))
        assertTrue(request.path!!.contains("client_id=X245A4XAIBGVM"))
        assertTrue(request.path!!.contains("new_credentials=yes"))
    }

    @Test
    fun `getUser returns user profile on 200`() = runTest {
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """{"id":42,"username":"testuser","email":"test@test.com",
                    "type":"premium","premium":30,"expiration":"2026-12-31",
                    "avatar":null}"""
                )
        )
        val response = api.getUser()
        assertTrue(response.isSuccessful)
        val body = response.body()!!
        assertEquals("testuser", body.username)
        assertEquals(30, body.premium)
        assertEquals("/rest/1.0/user", mockWebServer.takeRequest().path)
    }
}
