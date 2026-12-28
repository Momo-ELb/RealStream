package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.library.toLibrary
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentFile
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.domain.repository.TorrentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class GetVideosUseCaseTest {

    private val repository = FakeTorrents()
    private val library = GetLibraryUseCase(repository, Dispatchers.Unconfined)
    private val videos = GetVideosUseCase(repository)

    private fun torrent(filename: String, links: List<String>, status: TorrentStatus = TorrentStatus.DOWNLOADED, files: List<TorrentFile> = emptyList()) =
        Torrent(filename, "", filename, 10, status, 100, 0, 0, "2026", links, files)

    @Test
    fun `episodes of every torrent are gathered, and single files need no request`() = runBlocking {
        val pack = torrent("Serie.S01.1080p", listOf("l1", "l2"))
        repository.list.value = listOf(torrent("Serie.S02E01.mkv", listOf("l3")), pack, torrent("Serie.S02E02.mkv", emptyList(), TorrentStatus.DOWNLOADING))
        repository.details[pack.id] = Result.success(
            pack.copy(files = listOf(TorrentFile(1, "/S/Serie.S01E01.mkv", 5, true), TorrentFile(2, "/S/Serie.S01E02.mkv", 6, true)))
        )

        val title = library.titleOf("Serie.S02E01.mkv").getOrThrow()!!
        assertEquals(listOf("l1", "l2", "l3"), videos(title).getOrThrow().map { it.link })
        assertEquals(listOf(pack.id), repository.asked)
    }

    @Test
    fun `a deleted torrent is skipped, a failure is reported`() = runBlocking {
        val gone = torrent("Serie.S01.1080p", listOf("l1", "l2"))
        repository.list.value = listOf(torrent("Serie.S02E01.mkv", listOf("l3")), gone)
        val title = repository.list.value.toLibrary().single()

        repository.details[gone.id] = Result.failure(ApiException(404))
        assertEquals(listOf("l3"), videos(title).getOrThrow().map { it.link })

        repository.details[gone.id] = Result.failure(IOException("hors ligne"))
        assertTrue(videos(title).isFailure)
    }

    /** Carte de l'accueil du téléviseur ouverte avant que la liste soit reçue. */
    @Test
    fun `a title is found before the list is known`() = runBlocking {
        repository.details["t9"] = Result.success(torrent("Film.2020.mkv", listOf("l1")).copy(id = "t9"))
        assertEquals("Film 2020", library.titleOf("t9").getOrThrow()?.name)
    }
}

private class FakeTorrents : TorrentRepository {
    val list = MutableStateFlow(emptyList<Torrent>())
    val details = mutableMapOf<String, Result<Torrent>>()
    val asked = mutableListOf<String>()

    override fun observeTorrents() = list
    override suspend fun refresh() = Result.success(Unit)
    override suspend fun forget() = Unit
    override suspend fun getTorrentInfo(id: String): Result<Torrent> {
        asked += id
        return details.getValue(id)
    }

    override suspend fun delete(id: String) = Result.success(Unit)
}
