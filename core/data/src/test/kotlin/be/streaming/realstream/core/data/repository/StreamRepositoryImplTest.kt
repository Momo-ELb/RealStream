package be.streaming.realstream.core.data.repository

import be.streaming.realstream.core.network.api.RealDebridApiService
import be.streaming.realstream.core.network.dto.UnrestrictedLinkDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

class StreamRepositoryImplTest {

    private val api: RealDebridApiService = mockk()
    private lateinit var repository: StreamRepositoryImpl

    // ─── Fixture ───────────────────────────────────────────────────────────────

    private val fakeUnrestrictedLinkDto = UnrestrictedLinkDto(
        id = "stream_001",
        filename = "big_buck_bunny.mp4",
        mimeType = "video/mp4",
        fileSize = 734_003_200L,
        link = "https://real-debrid.com/d/XXXXXX",
        host = "real-debrid.com",
        download = "https://download.real-debrid.com/stream/big_buck_bunny.mp4"
    )

    @Before
    fun setUp() {
        repository = StreamRepositoryImpl(api)
    }

    // ─── unrestrictLink ────────────────────────────────────────────────────────

    @Test
    fun `given valid link when unrestrictLink succeeds then StreamLink contains download URL`() = runTest {
        val inputLink = "https://real-debrid.com/d/XXXXXX"
        coEvery { api.unrestrictLink(inputLink) } returns Response.success(fakeUnrestrictedLinkDto)

        val result = repository.unrestrictLink(inputLink)

        assertTrue(result.isSuccess)
        val streamLink = result.getOrThrow()
        assertEquals("stream_001", streamLink.id)
        assertEquals("big_buck_bunny.mp4", streamLink.filename)
        assertEquals("video/mp4", streamLink.mimeType)
        assertEquals(734_003_200L, streamLink.fileSize)
        assertEquals("https://download.real-debrid.com/stream/big_buck_bunny.mp4", streamLink.download)
        assertEquals("real-debrid.com", streamLink.host)
    }

    @Test
    fun `given valid link when unrestrictLink succeeds then api is called with that exact link`() = runTest {
        val inputLink = "https://real-debrid.com/d/XXXXXX"
        coEvery { api.unrestrictLink(inputLink) } returns Response.success(fakeUnrestrictedLinkDto)

        repository.unrestrictLink(inputLink)

        // Verifie que le lien est passe tel quel au service sans modification
        coVerify(exactly = 1) { api.unrestrictLink(inputLink) }
    }

    @Test
    fun `given api returns 401 when unrestrictLink called then Result is failure`() = runTest {
        coEvery { api.unrestrictLink(any()) } returns
            Response.error(401, "unauthorized".toResponseBody())

        val result = repository.unrestrictLink("https://some.link/file")

        assertTrue(result.isFailure)
    }

    @Test
    fun `given api returns 403 when unrestrictLink called then Result is failure`() = runTest {
        // 403 = token valide mais pas premium ou lien non supporte
        coEvery { api.unrestrictLink(any()) } returns
            Response.error(403, "forbidden".toResponseBody())

        val result = repository.unrestrictLink("https://some.link/file")

        assertTrue(result.isFailure)
    }

    @Test
    fun `given api returns null body with 200 when unrestrictLink called then Result is failure`() = runTest {
        // Corps null malgre HTTP 200 — ne doit pas provoquer de NPE mais un echec propre
        coEvery { api.unrestrictLink(any()) } returns Response.success(null)

        val result = repository.unrestrictLink("https://some.link/file")

        assertTrue(result.isFailure)
    }

    @Test
    fun `given api throws exception when unrestrictLink called then Result is failure`() = runTest {
        // Simule une perte de connexion reseau
        coEvery { api.unrestrictLink(any()) } throws java.io.IOException("Network unreachable")

        val result = repository.unrestrictLink("https://some.link/file")

        assertTrue(result.isFailure)
    }
}
