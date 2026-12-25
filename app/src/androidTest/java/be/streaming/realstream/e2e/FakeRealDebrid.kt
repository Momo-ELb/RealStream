package be.streaming.realstream.e2e

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Faux Real-Debrid : un vrai serveur HTTP sur l'émulateur, qui répond comme l'API publique
 * (https://api.real-debrid.com/) pour les parcours des tests E2E. Aucun appel ne sort de l'appareil.
 */
class FakeRealDebrid {

    val server = MockWebServer()
    val baseUrl: String get() = server.url("/").toString()

    /** Si vrai, `device/credentials` reste en « authorization_pending » (403), comme Real-Debrid avant validation. */
    var pendingAuthorization = true

    /** Seul jeton accepté par `/rest/` ; null : tous le sont. */
    var validToken: String? = null

    /** Si vrai, Real-Debrid refuse de prolonger la session (accès révoqué par l'utilisateur). */
    var refreshRefused = false

    /** Liens que l'app a demandé à lire, dans l'ordre. */
    val requestedLinks = CopyOnWriteArrayList<String>()

    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl?.encodedPath ?: ""
                return when {
                    path == "/oauth/v2/device/code" -> json(DEVICE_CODE)
                    path == "/oauth/v2/device/credentials" ->
                        if (pendingAuthorization) MockResponse().setResponseCode(403).setBody("""{"error":null}""")
                        else json("""{"client_id":"CID","client_secret":"SECRET"}""")
                    path == "/oauth/v2/token" -> token(renewal = "code=refresh" in request.body.readUtf8())
                    validToken != null && request.getHeader("Authorization") != "Bearer $validToken" ->
                        MockResponse().setResponseCode(401).setBody("""{"error":"bad_token","error_code":8}""")
                    path == "/rest/1.0/user" -> json(USER)
                    path == "/rest/1.0/torrents" -> json(TORRENTS)
                    path.startsWith("/rest/1.0/torrents/info/") -> json(torrentInfo(path.substringAfterLast('/')))
                    path == "/rest/1.0/unrestrict/link" -> {
                        requestedLinks += URLDecoder.decode(request.body.readUtf8().substringAfter("link="), "UTF-8")
                        json(UNRESTRICTED)
                    }
                    else -> MockResponse().setResponseCode(404).setBody("""{"error":"unknown_resource"}""")
                }
            }
        }
        server.start()
    }

    fun shutdown() = runCatching { server.shutdown() }

    private fun token(renewal: Boolean): MockResponse = when {
        !renewal -> json(TOKEN)
        refreshRefused -> MockResponse().setResponseCode(403).setBody("""{"error":"invalid_grant"}""")
        else -> json("""{"access_token":"$RENEWED_TOKEN","expires_in":3600,"token_type":"Bearer"}""")
    }

    private fun json(body: String) = MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(body)

    companion object {
        const val USER_CODE = "ABCD1234"
        const val USERNAME = "e2e_tester"
        const val RENEWED_TOKEN = "e2e-token-2"
        const val MOVIE_ID = "T1"
        const val MOVIE_FILENAME = "Big.Buck.Bunny.2008.1080p.mkv"
        const val SERIES_ID = "T2"
        const val SERIES_FILENAME = "Sintel.S01.1080p"

        private val DEVICE_CODE = """
            {"device_code":"DEVICE","user_code":"$USER_CODE","verification_url":"https://real-debrid.com/device",
             "expires_in":600,"interval":5}
        """.trimIndent()
        private val TOKEN = """{"access_token":"e2e-token","expires_in":3600,"refresh_token":"refresh","token_type":"Bearer"}"""
        private val USER = """
            {"id":1,"username":"$USERNAME","email":"e2e@example.com","type":"premium","premium":864000,
             "expiration":"2030-01-01T00:00:00.000Z","avatar":null}
        """.trimIndent()
        private val TORRENTS = """
            [
              {"id":"$MOVIE_ID","hash":"aaa","filename":"$MOVIE_FILENAME","bytes":1500000000,"status":"downloaded",
               "progress":100,"seeders":10,"speed":0,"added":"2026-05-01T10:00:00.000Z","links":["https://real-debrid.com/d/1"]},
              {"id":"$SERIES_ID","hash":"bbb","filename":"$SERIES_FILENAME","bytes":4200000000,"status":"downloaded",
               "progress":100,"seeders":4,"speed":0,"added":"2026-05-02T10:00:00.000Z",
               "links":["https://real-debrid.com/d/2","https://real-debrid.com/d/3"]}
            ]
        """.trimIndent()
        private val UNRESTRICTED = """
            {"id":"u1","filename":"$MOVIE_FILENAME","mimeType":"video/x-matroska","filesize":1500000000,
             "link":"https://real-debrid.com/d/1","host":"real-debrid.com","download":"http://127.0.0.1:1/video.mkv"}
        """.trimIndent()

        private fun torrentInfo(id: String): String = when (id) {
            SERIES_ID -> """
                {"id":"$SERIES_ID","hash":"bbb","filename":"$SERIES_FILENAME","bytes":4200000000,"status":"downloaded",
                 "progress":100,"seeders":4,"speed":0,"added":"2026-05-02T10:00:00.000Z",
                 "links":["https://real-debrid.com/d/2","https://real-debrid.com/d/3"],
                 "files":[{"id":1,"path":"/Lisez-moi.nfo","bytes":1000,"selected":0},
                          {"id":2,"path":"/Sintel.S01E01.1080p.mkv","bytes":2100000000,"selected":1},
                          {"id":3,"path":"/Sintel.S01E02.1080p.mkv","bytes":2100000000,"selected":1}]}
            """.trimIndent()
            else -> """
                {"id":"$MOVIE_ID","hash":"aaa","filename":"$MOVIE_FILENAME","bytes":1500000000,"status":"downloaded",
                 "progress":100,"seeders":10,"speed":0,"added":"2026-05-01T10:00:00.000Z",
                 "links":["https://real-debrid.com/d/1"],
                 "files":[{"id":1,"path":"/Sample/sample.mkv","bytes":1000000,"selected":0},
                          {"id":2,"path":"/$MOVIE_FILENAME","bytes":1500000000,"selected":1}]}
            """.trimIndent()
        }
    }
}
