package be.streaming.realstream.core.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** Chaque vidéo d'un torrent ouvre le bon lien Real-Debrid, quels que soient les fichiers laissés de côté. */
class TorrentTest {

    private fun file(id: Int, name: String, selected: Boolean = true) =
        TorrentFile(id = id, path = "/Dossier/$name", bytes = 1L, selected = selected)

    private fun torrent(files: List<TorrentFile>, links: List<String>) = Torrent(
        id = "T1", hash = "h", filename = "Show.S01", bytes = 1L, status = TorrentStatus.DOWNLOADED, progress = 100,
        seeders = 0, speed = 0L, added = "", links = links, files = files
    )

    private fun Torrent.linkByName() = videos.associate { it.file.name to it.link }

    @Test
    fun `an unselected file does not shift the links of the next ones`() {
        val torrent = torrent(
            files = listOf(
                file(1, "Lisez-moi.nfo", selected = false),
                file(2, "Show.S01E01.mkv"),
                file(3, "Sample.mkv", selected = false),
                file(4, "Show.S01E02.mkv")
            ),
            links = listOf("lien-E01", "lien-E02")
        )
        assertEquals(mapOf("Show.S01E01.mkv" to "lien-E01", "Show.S01E02.mkv" to "lien-E02"), torrent.linkByName())
    }

    @Test
    fun `a selected subtitle keeps its own link and is not listed`() {
        val torrent = torrent(listOf(file(1, "Film.srt"), file(2, "Film.mkv")), listOf("lien-srt", "lien-film"))
        assertEquals(mapOf("Film.mkv" to "lien-film"), torrent.linkByName())
    }

    @Test
    fun `videos are sorted by name, links follow file ids`() {
        val torrent = torrent(
            files = listOf(file(3, "Show.S01E01.mkv"), file(1, "Show.S01E03.mkv"), file(2, "Show.S01E02.mkv")),
            links = listOf("lien-1", "lien-2", "lien-3")
        )
        assertEquals(
            listOf("Show.S01E01.mkv" to "lien-3", "Show.S01E02.mkv" to "lien-2", "Show.S01E03.mkv" to "lien-1"),
            torrent.videos.map { it.file.name to it.link }
        )
    }

    @Test
    fun `a video without link is not listed`() {
        val torrent = torrent(listOf(file(1, "Show.S01E01.mkv"), file(2, "Show.S01E02.mkv")), listOf("lien-E01"))
        assertEquals(mapOf("Show.S01E01.mkv" to "lien-E01"), torrent.linkByName())
    }
}
