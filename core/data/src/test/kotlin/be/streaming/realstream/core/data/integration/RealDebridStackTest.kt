package be.streaming.realstream.core.data.integration

import android.content.Context
import android.content.SharedPreferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import be.streaming.realstream.core.data.local.RealStreamDatabase
import be.streaming.realstream.core.data.repository.AuthRepositoryImpl
import be.streaming.realstream.core.data.repository.StreamRepositoryImpl
import be.streaming.realstream.core.data.repository.TorrentRepositoryImpl
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.domain.model.UserMessage
import be.streaming.realstream.core.domain.model.toUserMessage
import be.streaming.realstream.core.network.api.RealDebridApiService
import be.streaming.realstream.core.network.interceptor.AuthInterceptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/**
 * Intégration de la couche données : vrai client HTTP (OkHttp, AuthInterceptor, Retrofit, Gson), vraie base Room et
 * vrais dépôts, face à un serveur local qui répond comme Real-Debrid. Rien n'est simulé côté app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RealDebridStackTest {

    private val server = MockWebServer()
    private lateinit var prefs: SharedPreferences
    private lateinit var db: RealStreamDatabase
    private lateinit var auth: AuthRepositoryImpl
    private lateinit var torrents: TorrentRepositoryImpl
    private lateinit var streams: StreamRepositoryImpl

    /** Réponse par chemin ; un chemin absent donne 404. */
    private val routes = mutableMapOf<String, (RecordedRequest) -> MockResponse>()

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                routes[request.requestUrl!!.encodedPath]?.invoke(request) ?: MockResponse().setResponseCode(404)
        }
        server.start()
        val context = ApplicationProvider.getApplicationContext<Context>()
        prefs = context.getSharedPreferences("stack_test", Context.MODE_PRIVATE)
        db = Room.inMemoryDatabaseBuilder(context, RealStreamDatabase::class.java).allowMainThreadQueries().build()

        lateinit var tokens: AuthRepositoryImpl
        val client = OkHttpClient.Builder()
            .readTimeout(500, TimeUnit.MILLISECONDS)
            .addInterceptor(AuthInterceptor { tokens })
            .build()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(RealDebridApiService::class.java)
        tokens = AuthRepositoryImpl(api, prefs)
        auth = tokens
        torrents = TorrentRepositoryImpl(api, db.torrentDao())
        streams = StreamRepositoryImpl(api)
    }

    @After
    fun tearDown() {
        db.close()
        server.shutdown()
    }

    private fun json(body: String, code: Int = 200) = MockResponse().setResponseCode(code).setBody(body)

    /** Le plus petit numéro est le plus récent, comme dans la liste de Real-Debrid. */
    private fun torrentJson(id: Int, filename: String = "Film.$id.mkv", status: String = "downloaded") =
        """{"id":"T$id","hash":"h$id","filename":"$filename","bytes":$id,"status":"$status","progress":64,
            "seeders":0,"speed":0,"added":"%06d","links":["https://rd/$id"]}""".format(100_000 - id)

    /** Sert [all] comme Real-Debrid : `page` commence à 1, 204 sans corps après la dernière page. */
    private fun serveTorrents(all: List<String>) {
        routes["/rest/1.0/torrents"] = { request ->
            val page = request.requestUrl!!.queryParameter("page")!!.toInt()
            val limit = request.requestUrl!!.queryParameter("limit")!!.toInt()
            val slice = all.drop((page - 1) * limit).take(limit)
            if (slice.isEmpty()) MockResponse().setResponseCode(204) else json(slice.joinToString(",", "[", "]"))
        }
    }

    private suspend fun library() = torrents.observeTorrents().first().map { it.id }

    private suspend fun refreshedLibrary(): List<String> {
        torrents.refresh().getOrThrow()
        return library()
    }

    // ── Connexion ─────────────────────────────────────────────────────────────────────────────

    @Test
    fun `device flow stores the token, then logout erases every secret`() = runTest {
        routes["/oauth/v2/device/credentials"] = { json("""{"client_id":"cid-value","client_secret":"key-value"}""") }
        routes["/oauth/v2/token"] =
            { json("""{"access_token":"access-value","expires_in":3600,"refresh_token":"refresh-value","token_type":"Bearer"}""") }

        assertTrue(auth.pollToken("device-code-value").isSuccess)
        assertEquals("access-value", auth.getToken())

        auth.logout()
        assertFalse(auth.hasToken())
        assertEquals("Il reste des secrets après la déconnexion", emptyMap<String, Any>(), prefs.all)
    }

    @Test
    fun `login leaves no secret in logcat`() = runTest {
        routes["/oauth/v2/device/credentials"] = { json("""{"client_id":"cid-value","client_secret":"key-value"}""") }
        routes["/oauth/v2/token"] =
            { json("""{"access_token":"access-value","expires_in":3600,"refresh_token":"refresh-value","token_type":"Bearer"}""") }

        val token = auth.pollToken("device-code-value").getOrThrow()

        val logcat = ShadowLog.getLogs().joinToString("\n") { "${it.msg} ${it.throwable}" } + "\n$token"
        listOf("cid-value", "key-value", "access-value", "refresh-value", "device-code-value").forEach {
            assertFalse("« $it » est dans logcat ou dans AuthToken.toString()", it in logcat)
        }
    }

    @Test
    fun `login waits while the user has not confirmed the code`() = runTest {
        routes["/oauth/v2/device/credentials"] = { json("""{"error":null}""", 403) }
        val error = auth.pollToken("device-code-value").exceptionOrNull()
        assertEquals("authorization_pending", error?.message)
        assertFalse(auth.hasToken())
    }

    // ── Jeton expiré ──────────────────────────────────────────────────────────────────────────

    /** Se connecte, puis Real-Debrid n'accepte plus que [validToken]. */
    private suspend fun loggedInThenExpired(validToken: String = "renewed") {
        routes["/oauth/v2/device/credentials"] = { json("""{"client_id":"cid-value","client_secret":"key-value"}""") }
        routes["/oauth/v2/token"] =
            { json("""{"access_token":"access-value","expires_in":3600,"refresh_token":"refresh-value","token_type":"Bearer"}""") }
        auth.pollToken("device-code-value").getOrThrow()
        routes["/rest/1.0/user"] = { request ->
            if (request.getHeader("Authorization") == "Bearer $validToken") {
                json("""{"id":1,"username":"mo","email":"m@example.com","type":"premium","premium":1,"expiration":"2030","avatar":null}""")
            } else {
                json("""{"error":"bad_token","error_code":8}""", 401)
            }
        }
    }

    @Test
    fun `an expired token is renewed once for all waiting calls`() = runTest {
        loggedInThenExpired()
        val renewals = CopyOnWriteArrayList<String>()
        routes["/oauth/v2/token"] = { request ->
            renewals += request.body.readUtf8()
            json("""{"access_token":"renewed","expires_in":3600,"token_type":"Bearer"}""")
        }

        // Plus d'appels que les 5 qu'OkHttp mène de front vers un même serveur : le renouvellement ne doit pas attendre son tour
        val users = List(8) { async(Dispatchers.IO) { streams.getUser() } }.awaitAll()

        assertEquals(List(8) { "mo" }, users.map { it.getOrThrow().username })
        assertEquals("Jeton demandé plusieurs fois", 1, renewals.size)
        listOf("client_id=cid-value", "client_secret=key-value", "code=refresh-value").forEach {
            assertTrue("$it absent de ${renewals[0]}", it in renewals[0])
        }
        assertEquals("renewed", auth.getToken())
        assertEquals("Real-Debrid ne redonne pas toujours ce jeton", "refresh-value", prefs.getString("refresh_token", null))
    }

    @Test
    fun `a revoked access ends the session and erases every secret`() = runTest {
        loggedInThenExpired()
        routes["/oauth/v2/token"] = { json("""{"error":"invalid_grant"}""", 403) }
        assertTrue(auth.isAuthenticated().first())

        assertTrue(streams.getUser().isFailure)

        assertFalse("L'app doit revenir à la connexion", auth.isAuthenticated().first())
        assertEquals("Il reste des secrets", emptyMap<String, Any>(), prefs.all)
    }

    @Test
    fun `an outage during the renewal keeps the session`() = runTest {
        loggedInThenExpired()
        mapOf(
            "503" to json("oops", 503),
            "page HTML" to json("<html>portail Wi-Fi</html>"),
            "jeton absent" to json("{}")
        ).forEach { (name, response) ->
            routes["/oauth/v2/token"] = { response }
            assertTrue(name, streams.getUser().isFailure)
            assertTrue(name, auth.isAuthenticated().first())
            assertEquals(name, "refresh-value", prefs.getString("refresh_token", null))
        }
    }

    // ── Liste des torrents ────────────────────────────────────────────────────────────────────

    @Test
    fun `the whole library is loaded, the latest arrival first`() = runTest {
        serveTorrents((1..620).map { torrentJson(it) })
        assertEquals((1..620).map { "T$it" }, refreshedLibrary())
    }

    @Test
    fun `other files and stuck torrents are left out, what is on its way is kept`() = runTest {
        serveTorrents(
            listOf(
                torrentJson(1), torrentJson(2, "Notice.pdf"), torrentJson(3, status = "downloading"), torrentJson(4, status = "dead"),
                torrentJson(5, status = "waiting_files_selection"), torrentJson(6, status = "un_nouvel_etat")
            )
        )
        assertEquals(listOf("T1", "T3"), refreshedLibrary())
        val onItsWay = torrents.observeTorrents().first().last()
        assertEquals(TorrentStatus.DOWNLOADING to 64, onItsWay.status to onItsWay.progress)
    }

    @Test
    fun `what was deleted from the account disappears`() = runTest {
        serveTorrents(listOf(torrentJson(1), torrentJson(2)))
        refreshedLibrary()
        Thread.sleep(5) // deux mises à jour ne commencent jamais à la même milliseconde
        serveTorrents(listOf(torrentJson(2), torrentJson(3)))
        assertEquals(listOf("T2", "T3"), refreshedLibrary())

        Thread.sleep(5)
        serveTorrents(emptyList())
        assertEquals("Compte vidé", emptyList<String>(), refreshedLibrary())
    }

    /** Hors ligne, l'app s'ouvre sur la dernière bibliothèque connue. */
    @Test
    fun `a failed update keeps the library`() = runTest {
        serveTorrents(listOf(torrentJson(1)))
        refreshedLibrary()
        routes["/rest/1.0/torrents"] = { json("oops", 503) }
        assertEquals(UserMessage.SERVICE_UNAVAILABLE, torrents.refresh().exceptionOrNull()?.toUserMessage())
        assertEquals(listOf("T1"), library())
    }

    @Test
    fun `nothing of the library is left after a logout`() = runTest {
        serveTorrents(listOf(torrentJson(1)))
        refreshedLibrary()
        torrents.forget()
        assertEquals(emptyList<String>(), library())
    }

    @Test
    fun `links are kept with the library`() = runTest {
        serveTorrents(listOf(torrentJson(1)))
        refreshedLibrary()
        assertEquals(listOf("https://rd/1"), torrents.observeTorrents().first().single().links)
    }

    // ── Pannes ────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `server failures give a failed result that the app can explain, never a crash`() = runTest {
        val noAnswer = MockResponse().setBodyDelay(2, TimeUnit.SECONDS).setBody("{}").setHeadersDelay(2, TimeUnit.SECONDS)
        val failures = listOf(
            Triple("panne", json("oops", 500), UserMessage.SERVICE_UNAVAILABLE),
            Triple("trop d'appels", json("""{"error":"too_many_requests","error_code":34}""", 429), UserMessage.TOO_MANY_REQUESTS),
            Triple("page HTML à la place du JSON", json("<html>maintenance</html>"), UserMessage.UNEXPECTED),
            Triple("JSON tronqué", json("""{"id":1,"username":"""), UserMessage.UNEXPECTED),
            Triple("réponse vide", json(""), UserMessage.UNEXPECTED),
            Triple("aucune réponse avant le délai", noAnswer, UserMessage.TIMEOUT)
        )
        failures.forEach { (name, response, message) ->
            routes["/rest/1.0/user"] = { response }
            assertEquals(name, message, streams.getUser().exceptionOrNull()?.toUserMessage())
        }
    }

    /** Le corps de la réponse s'affichait tel quel à la place de la liste. */
    @Test
    fun `a refused torrent list says why`() = runTest {
        routes["/rest/1.0/torrents"] = { json("""{"error":"permission_denied","error_code":9}""", 403) }
        assertEquals(UserMessage.ACCESS_DENIED, torrents.refresh().exceptionOrNull()?.toUserMessage())
    }

    @Test
    fun `a video link with special characters reaches the server unchanged`() = runTest {
        val link = "https://real-debrid.com/d/A&B=C?x=1+2%20é"
        var received: String? = null
        routes["/rest/1.0/unrestrict/link"] = { request ->
            received = request.body.readUtf8()
            json("""{"id":"1","filename":"f.mkv","mimeType":"video/x-matroska","filesize":1,"link":"l","host":"h","download":"https://d/f.mkv"}""")
        }
        assertEquals("https://d/f.mkv", streams.unrestrictLink(link).getOrThrow().download)
        assertEquals(link, java.net.URLDecoder.decode(received!!.substringAfter("link=").substringBefore("&"), "UTF-8"))
    }

    // ── Suppression ───────────────────────────────────────────────────────────────────────────

    @Test
    fun `a deleted torrent leaves the account and the device`() = runTest {
        serveTorrents(listOf(torrentJson(1), torrentJson(2)))
        refreshedLibrary()
        val methods = CopyOnWriteArrayList<String?>()
        routes["/rest/1.0/torrents/delete/T1"] = { request ->
            methods += request.method
            MockResponse().setResponseCode(204)
        }
        assertTrue(torrents.delete("T1").isSuccess)
        assertEquals(listOf("DELETE"), methods)
        assertEquals(listOf("T2"), library())
    }

    /** Supprimé entre-temps depuis le site : Real-Debrid ne le connaît plus. */
    @Test
    fun `a torrent already gone counts as deleted`() = runTest {
        serveTorrents(listOf(torrentJson(1)))
        refreshedLibrary()
        assertTrue(torrents.delete("T1").isSuccess)
        assertEquals(emptyList<String>(), library())
    }

    @Test
    fun `a torrent Real-Debrid does not delete stays in the library`() = runTest {
        serveTorrents(listOf(torrentJson(1)))
        refreshedLibrary()
        routes["/rest/1.0/torrents/delete/T1"] = { json("""{"error":"service_unavailable"}""", 503) }
        assertEquals(UserMessage.SERVICE_UNAVAILABLE, torrents.delete("T1").exceptionOrNull()?.toUserMessage())
        assertEquals(listOf("T1"), refreshedLibrary())
    }

    /** La liste partie avant la suppression arrive après : elle contient encore le torrent. */
    @Test
    fun `an update that started before does not bring a deleted torrent back`() = runTest {
        serveTorrents(listOf(torrentJson(1), torrentJson(2)))
        refreshedLibrary()
        routes["/rest/1.0/torrents/delete/T1"] = { MockResponse().setResponseCode(204) }
        torrents.delete("T1").getOrThrow()
        assertEquals(listOf("T2"), refreshedLibrary())
    }
}
