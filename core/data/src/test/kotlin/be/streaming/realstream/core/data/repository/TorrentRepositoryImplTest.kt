package be.streaming.realstream.core.data.repository

import be.streaming.realstream.core.data.local.dao.TorrentDao
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.network.api.RealDebridApiService
import be.streaming.realstream.core.network.dto.DownloadDto
import be.streaming.realstream.core.network.dto.FileDto
import be.streaming.realstream.core.network.dto.TorrentInfoDto
import be.streaming.realstream.core.network.dto.UserDto
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

class TorrentRepositoryImplTest {

    private val api: RealDebridApiService = mockk()
    private val torrentDao: TorrentDao = mockk(relaxed = true)
    private lateinit var repository: TorrentRepositoryImpl

    // ─── Fixtures ──────────────────────────────────────────────────────────────

    private val fakeTorrentInfoDto = TorrentInfoDto(
        id = "torrent_abc",
        hash = "abc123hash",
        filename = "my_movie.mkv",
        bytes = 2_000_000_000L,
        status = "downloaded",
        progress = 100,
        seeders = 0,
        speed = 0L,
        added = "2024-01-01T00:00:00Z",
        links = listOf("https://rd.link/file1"),
        files = listOf(
            FileDto(id = 1, path = "/my_movie.mkv", bytes = 2_000_000_000L, selected = 1),
            FileDto(id = 2, path = "/subtitle.srt", bytes = 50_000L, selected = 0)
        )
    )

    private val fakeUserDto = UserDto(
        id = 42L,
        username = "john_doe",
        email = "john@example.com",
        type = "premium",
        premium = 1,
        expiration = "2025-12-31T23:59:59Z",
        avatar = "https://avatar.url"
    )

    private val fakeDownloadList = listOf(
        DownloadDto(
            id = "dl_1",
            filename = "file1.mkv",
            mimeType = "video/x-matroska",
            fileSize = 1_000_000L,
            link = "https://rd.link/dl_1",
            host = "real-debrid.com",
            download = "https://download.url/1",
            generated = "2024-01-01T00:00:00Z"
        ),
        DownloadDto(
            id = "dl_2",
            filename = "file2.mp4",
            mimeType = "video/mp4",
            fileSize = 500_000L,
            link = "https://rd.link/dl_2",
            host = "real-debrid.com",
            download = "https://download.url/2",
            generated = "2024-01-02T00:00:00Z"
        )
    )

    @Before
    fun setUp() {
        repository = TorrentRepositoryImpl(api, torrentDao)
    }

    // ─── getTorrentInfo ────────────────────────────────────────────────────────

    @Test
    fun `given valid id when getTorrentInfo succeeds then domain object is correctly mapped`() = runTest {
        coEvery { api.getTorrentInfo("torrent_abc") } returns Response.success(fakeTorrentInfoDto)

        val result = repository.getTorrentInfo("torrent_abc")

        assertTrue(result.isSuccess)
        val torrent = result.getOrThrow()
        assertEquals("torrent_abc", torrent.id)
        assertEquals("my_movie.mkv", torrent.filename)
        assertEquals(TorrentStatus.DOWNLOADED, torrent.status)
        assertEquals(2, torrent.files.size)
        // Le premier fichier est selected = 1 → true
        assertTrue(torrent.files[0].selected)
        // Le second fichier est selected = 0 → false
        assertTrue(!torrent.files[1].selected)
        assertEquals("/my_movie.mkv", torrent.files[0].path)
    }

    @Test
    fun `given api returns null body when getTorrentInfo called then Result is failure`() = runTest {
        coEvery { api.getTorrentInfo(any()) } returns Response.success(null)

        val result = repository.getTorrentInfo("torrent_abc")

        assertTrue(result.isFailure)
    }

    @Test
    fun `given api returns 404 when getTorrentInfo called then Result is failure`() = runTest {
        coEvery { api.getTorrentInfo(any()) } returns
            Response.error(404, "not found".toResponseBody())

        val result = repository.getTorrentInfo("torrent_abc")

        assertTrue(result.isFailure)
    }

    // ─── getUserInfo ───────────────────────────────────────────────────────────

    @Test
    fun `given valid token when getUserInfo succeeds then Triple contains correct values`() = runTest {
        coEvery { api.getUser() } returns Response.success(fakeUserDto)

        val result = repository.getUserInfo()

        assertTrue(result.isSuccess)
        val (username, email, type) = result.getOrThrow()
        assertEquals("john_doe", username)
        assertEquals("john@example.com", email)
        assertEquals("premium", type)
    }

    @Test
    fun `given api returns null body when getUserInfo called then Result is failure`() = runTest {
        coEvery { api.getUser() } returns Response.success(null)

        val result = repository.getUserInfo()

        assertTrue(result.isFailure)
    }

    @Test
    fun `given api returns 401 when getUserInfo called then Result is failure`() = runTest {
        coEvery { api.getUser() } returns
            Response.error(401, "unauthorized".toResponseBody())

        val result = repository.getUserInfo()

        assertTrue(result.isFailure)
    }

    // ─── checkDownloads ────────────────────────────────────────────────────────

    @Test
    fun `given downloads exist when checkDownloads called with 200 then returns list size`() = runTest {
        coEvery { api.getDownloads(offset = 0, limit = 50) } returns
            Response.success(fakeDownloadList)

        val result = repository.checkDownloads()

        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrThrow())
    }

    @Test
    fun `given no downloads when checkDownloads returns 204 No Content then returns 0`() = runTest {
        // 204 No Content — construit une vraie reponse OkHttp avec code 204
        val rawResponse = okhttp3.Response.Builder()
            .code(204)
            .message("No Content")
            .protocol(Protocol.HTTP_1_1)
            .request(okhttp3.Request.Builder().url("http://localhost/").build())
            .build()
        val response = Response.success<List<DownloadDto>>(null, rawResponse)
        coEvery { api.getDownloads(offset = 0, limit = 50) } returns response

        val result = repository.checkDownloads()

        assertTrue(result.isSuccess)
        assertEquals(0, result.getOrThrow())
    }

    @Test
    fun `given 200 with null body when checkDownloads called then Result is failure`() = runTest {
        // Code 200 mais body null — cas anormal, doit echouer proprement sans NPE
        // On passe null comme body sur un Response.success standard
        coEvery { api.getDownloads(offset = 0, limit = 50) } returns Response.success(null)

        val result = repository.checkDownloads()

        assertTrue(result.isFailure)
    }

    @Test
    fun `given api returns 500 when checkDownloads called then Result is failure`() = runTest {
        coEvery { api.getDownloads(offset = 0, limit = 50) } returns
            Response.error(500, "server error".toResponseBody())

        val result = repository.checkDownloads()

        assertTrue(result.isFailure)
    }

    // ─── deleteTorrent ─────────────────────────────────────────────────────────

    @Test
    fun `given any id when deleteTorrent called then always returns success`() = runTest {
        val result = repository.deleteTorrent("torrent_xyz")

        assertTrue(result.isSuccess)
        assertEquals(Unit, result.getOrThrow())
    }

    @Test
    fun `given empty id when deleteTorrent called then still returns success`() = runTest {
        val result = repository.deleteTorrent("")

        assertTrue(result.isSuccess)
    }
}
