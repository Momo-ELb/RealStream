package be.streaming.realstream.core.data.repository

import be.streaming.realstream.core.data.local.dao.TorrentDao
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.network.api.RealDebridApiService
import be.streaming.realstream.core.network.dto.FileDto
import be.streaming.realstream.core.network.dto.TorrentInfoDto
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    /** Un état ajouté par Real-Debrid ne doit pas empêcher d'ouvrir la fiche. */
    @Test
    fun `an unknown status does not break the detail`() = runTest {
        coEvery { api.getTorrentInfo(any()) } returns Response.success(fakeTorrentInfoDto.copy(status = "teleporting"))
        assertEquals(TorrentStatus.ERROR, repository.getTorrentInfo("torrent_abc").getOrThrow().status)
    }

    // ─── Ce qui est une vidéo ──────────────────────────────────────────────────

    @Test
    fun `videos and folders are kept, other files are not`() {
        listOf("Film.2010.1080p.mp4", "Movie.MKV", "Breaking.Bad.S01.COMPLETE.1080p.BluRay", "Game.of.Thrones.Season.3", "Vacances")
            .forEach { assertTrue(it, isLikelyVideoTorrent(it)) }
        listOf("Livre.epub", "Notice.PDF", "Photoshop.exe", "Ubuntu.22.04.iso", "Album.mp3", "Photos.zip", "Film.srt")
            .forEach { assertFalse(it, isLikelyVideoTorrent(it)) }
    }
}
