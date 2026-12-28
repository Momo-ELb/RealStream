package be.streaming.realstream.e2e

import androidx.test.platform.app.InstrumentationRegistry
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet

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

    /** Liens dont la vidéo répond 404. */
    val brokenLinks = CopyOnWriteArraySet<String>()

    /** Liens que l'app a demandé à lire, dans l'ordre. */
    val requestedLinks = CopyOnWriteArrayList<String>()

    /** Torrents que l'app a supprimés. */
    val deletedTorrents = CopyOnWriteArraySet<String>()

    /**
     * Ce que contiennent toutes les vidéos : des mires de 60 s (H.264, AAC) générées par ffmpeg. `video.mp4` a deux pistes audio et
     * deux de sous-titres, français et anglais ; `intro.mkv` a des chapitres, dont un générique de 0:03 à 0:40.
     */
    var videoAsset = "video.mp4"
    private val video by lazy {
        InstrumentationRegistry.getInstrumentation().context.assets.open(videoAsset).use { it.readBytes() }
    }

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
                    path.startsWith("/video/") ->
                        if (brokenLinks.any { path == videoPath(it) }) MockResponse().setResponseCode(404)
                        else video(request.getHeader("Range"))
                    validToken != null && request.getHeader("Authorization") != "Bearer $validToken" ->
                        MockResponse().setResponseCode(401).setBody("""{"error":"bad_token","error_code":8}""")
                    path == "/rest/1.0/user" -> json(USER)
                    path == "/rest/1.0/torrents" -> json((TORRENTS - deletedTorrents).values.joinToString(",", "[", "]"))
                    path.startsWith("/rest/1.0/torrents/delete/") && request.method == "DELETE" -> {
                        deletedTorrents += path.substringAfterLast('/')
                        MockResponse().setResponseCode(204)
                    }
                    path.startsWith("/rest/1.0/torrents/info/") -> json(torrentInfo(path.substringAfterLast('/')))
                    path == "/rest/1.0/unrestrict/link" -> {
                        val link = URLDecoder.decode(request.body.readUtf8().substringAfter("link="), "UTF-8")
                        requestedLinks += link
                        json(unrestricted(link))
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

    private fun unrestricted(link: String) = """
        {"id":"u1","filename":"${FILENAMES[link]}","mimeType":"video/mp4","filesize":${video.size},
         "link":"$link","host":"real-debrid.com","download":"${server.url(videoPath(link))}"}
    """.trimIndent()

    /** Adresse à laquelle l'app lira [link]. */
    fun videoPath(link: String) = "/video/${link.substringAfterLast('/')}.mp4"

    /** Sert la vidéo comme un vrai hébergeur : un déplacement dans le film demande la suite à partir d'un octet donné. */
    private fun video(range: String?): MockResponse {
        val start = range?.substringAfter("bytes=")?.substringBefore('-')?.toInt() ?: 0
        val response = MockResponse()
            .setHeader("Content-Type", "video/mp4")
            .setBody(Buffer().write(video, start, video.size - start))
        return if (range == null) response
        else response.setResponseCode(206).setHeader("Content-Range", "bytes $start-${video.lastIndex}/${video.size}")
    }

    private fun json(body: String) = MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(body)

    companion object {
        const val USER_CODE = "ABCD1234"
        const val USERNAME = "e2e_tester"
        const val RENEWED_TOKEN = "e2e-token-2"
        const val MOVIE_ID = "T1"
        const val MOVIE_FILENAME = "Big.Buck.Bunny.2008.1080p.mkv"

        /** Nom que l'app en tire, tant que TMDB n'en donne pas un meilleur. */
        const val MOVIE = "Big Buck Bunny 2008"
        const val MOVIE_LINK = "https://real-debrid.com/d/1"
        const val SERIES_ID = "T2"
        const val SERIES_FILENAME = "Sintel.S01.1080p"
        const val SERIES = "Sintel"
        const val EPISODE_1 = "Sintel.S01E01.1080p.mkv"
        const val EPISODE_1_LINK = "https://real-debrid.com/d/2"
        const val EPISODE_2 = "Sintel.S01E02.1080p.mkv"
        const val EPISODE_2_LINK = "https://real-debrid.com/d/3"

        private val FILENAMES = mapOf(MOVIE_LINK to MOVIE_FILENAME, EPISODE_1_LINK to EPISODE_1, EPISODE_2_LINK to EPISODE_2)

        private val DEVICE_CODE = """
            {"device_code":"DEVICE","user_code":"$USER_CODE","verification_url":"https://real-debrid.com/device",
             "expires_in":600,"interval":5}
        """.trimIndent()
        private val TOKEN = """{"access_token":"e2e-token","expires_in":3600,"refresh_token":"refresh","token_type":"Bearer"}"""
        private val USER = """
            {"id":1,"username":"$USERNAME","email":"e2e@example.com","type":"premium","premium":864000,
             "expiration":"2030-01-01T00:00:00.000Z","avatar":null}
        """.trimIndent()
        private val TORRENTS = mapOf(
            MOVIE_ID to """
                {"id":"$MOVIE_ID","hash":"aaa","filename":"$MOVIE_FILENAME","bytes":1500000000,"status":"downloaded",
                 "progress":100,"seeders":10,"speed":0,"added":"2026-05-01T10:00:00.000Z","links":["$MOVIE_LINK"]}
            """.trimIndent(),
            SERIES_ID to """
                {"id":"$SERIES_ID","hash":"bbb","filename":"$SERIES_FILENAME","bytes":4200000000,"status":"downloaded",
                 "progress":100,"seeders":4,"speed":0,"added":"2026-05-02T10:00:00.000Z",
                 "links":["$EPISODE_1_LINK","$EPISODE_2_LINK"]}
            """.trimIndent()
        )

        private fun torrentInfo(id: String): String = when (id) {
            SERIES_ID -> """
                {"id":"$SERIES_ID","hash":"bbb","filename":"$SERIES_FILENAME","bytes":4200000000,"status":"downloaded",
                 "progress":100,"seeders":4,"speed":0,"added":"2026-05-02T10:00:00.000Z",
                 "links":["$EPISODE_1_LINK","$EPISODE_2_LINK"],
                 "files":[{"id":1,"path":"/Lisez-moi.nfo","bytes":1000,"selected":0},
                          {"id":2,"path":"/$EPISODE_1","bytes":2100000000,"selected":1},
                          {"id":3,"path":"/$EPISODE_2","bytes":2100000000,"selected":1}]}
            """.trimIndent()
            else -> """
                {"id":"$MOVIE_ID","hash":"aaa","filename":"$MOVIE_FILENAME","bytes":1500000000,"status":"downloaded",
                 "progress":100,"seeders":10,"speed":0,"added":"2026-05-01T10:00:00.000Z",
                 "links":["$MOVIE_LINK"],
                 "files":[{"id":1,"path":"/Sample/sample.mkv","bytes":1000000,"selected":0},
                          {"id":2,"path":"/$MOVIE_FILENAME","bytes":1500000000,"selected":1}]}
            """.trimIndent()
        }
    }
}
