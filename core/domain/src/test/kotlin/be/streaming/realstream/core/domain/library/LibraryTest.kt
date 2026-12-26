package be.streaming.realstream.core.domain.library

import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.domain.model.WatchHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {

    private var day = 0

    /** Chaque torrent est plus ancien que le précédent, comme dans la liste de Real-Debrid. */
    private fun torrent(filename: String, bytes: Long = 1, status: TorrentStatus = TorrentStatus.DOWNLOADED) = Torrent(
        id = filename, hash = "", filename = filename, bytes = bytes, status = status, progress = 100, seeders = 0, speed = 0,
        added = "2026-12-%02dT10:00:00.000Z".format(28 - day++), links = listOf("lien:$filename")
    )

    private fun video(name: String) = Video.of("t", "Série.S01.1080p", "lien:$name", name, 1)

    private fun watched(link: String, percent: Int, at: Long = 0) = WatchHistory(link, "t", "f", percent * 60_000L, 6_000_000L, at)

    // ── Titres ─────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `a show split over several torrents is one title`() {
        val library = listOf(
            torrent("Haute.Ardenne.S02E03.1080p.WEB.mkv", bytes = 3),
            torrent("Un.Film.2024.2160p.mkv"),
            torrent("haute ardenne - S02E02 - VOSTFR.mkv", bytes = 2),
            torrent("Haute.Ardenne.S01.COMPLETE.1080p", bytes = 10)
        ).toLibrary()

        assertEquals(listOf("Haute Ardenne", "Un Film 2024"), library.map { it.name })
        val show = library.first() as LibraryTitle.Show
        assertEquals(setOf(1, 2), show.seasons)
        assertEquals(15L, show.bytes)
        assertEquals("Haute.Ardenne.S02E03.1080p.WEB.mkv", show.filename)
    }

    @Test
    fun `accents and case do not split a show, the year of a remake does`() {
        val library = listOf(
            torrent("Élite.S01E01.mkv"), torrent("ELITE.S01E02.mkv"),
            torrent("Doctor.Who.1963.S01E01.mkv"), torrent("Doctor.Who.2005.S01E01.mkv")
        ).toLibrary()
        assertEquals(listOf("Élite", "Doctor Who", "Doctor Who"), library.map { it.name })
    }

    @Test
    fun `the latest arrival comes first, and a new episode brings its show back up`() {
        val names = listOf(torrent("Serie.S01E02.mkv"), torrent("Film.2020.mkv"), torrent("Serie.S01E01.mkv")).toLibrary().map { it.name }
        assertEquals(listOf("Serie", "Film 2020"), names)
    }

    @Test
    fun `a home video keeps a readable name`() {
        assertEquals("Mariage Karim et Lina 2019", listOf(torrent("Mariage_Karim-et-Lina_2019.mp4")).toLibrary().single().name)
        assertEquals("2160p.mkv", listOf(torrent("2160p.mkv")).toLibrary().single().name)
    }

    @Test
    fun `a title is ready as soon as one of its torrents is`() {
        val library = listOf(
            torrent("Serie.S01E02.mkv", status = TorrentStatus.DOWNLOADING), torrent("Serie.S01E01.mkv"),
            torrent("Film.2020.mkv", status = TorrentStatus.DOWNLOADING)
        ).toLibrary()
        assertTrue(library[0].isReady)
        assertFalse(library[1].isReady)
    }

    @Test
    fun `quality comes from the file name`() {
        assertEquals(VideoQuality.UHD, VideoQuality.of("Film.2024.UHD.BluRay.mkv"))
        assertEquals(VideoQuality.FULL_HD, VideoQuality.of("Film.2024.1080p.mkv"))
        assertNull(VideoQuality.of("Mariage.mp4"))
    }

    // ── Vidéos d'un titre ──────────────────────────────────────────────────────────────────────

    @Test
    fun `episodes are read from the many ways to number them`() {
        fun numbers(name: String) = video(name).let { it.season to it.episode }
        assertEquals(1 to 2, numbers("Serie.S01E02.mkv"))
        assertEquals(3 to 4, numbers("Serie 3x04.mkv"))
        assertEquals("La saison vient du torrent", 1 to 5, numbers("05 - Le Clocher.mkv"))
        assertEquals(1 to 6, numbers("Episode 6.mkv"))
        assertEquals("Un bonus n'est pas un épisode", null to null, numbers("Making of.mkv"))
        assertEquals(null to null, Video.of("t", "Film.2020.1920x1080", "l", "12 hommes en colère.mkv", 1).let { it.season to it.episode })
    }

    @Test
    fun `videos follow the seasons, extras last, and a second copy is ignored`() {
        val videos = listOf("Bonus.mkv", "S.S01E10.mkv", "S.S02E01.mkv", "S.S01E02.mkv", "S.S01E02.2160p.mkv").map(::video).inViewingOrder()
        assertEquals(listOf("S.S01E02.mkv", "S.S01E10.mkv", "S.S02E01.mkv", "Bonus.mkv"), videos.map { it.filename })
    }

    @Test
    fun `next is the last one left unfinished, then the one after the last watched`() {
        val videos = (1..4).map { video("S.S01E0$it.mkv") }
        fun next(vararg history: WatchHistory) = videos.nextToWatch { link -> history.find { it.fileLink == link } }?.let { it.video.episode to it.alreadyWatched }

        assertEquals("Rien de vu", 1 to false, next())
        assertEquals(3 to false, next(watched("lien:S.S01E01.mkv", 100), watched("lien:S.S01E02.mkv", 100)))
        assertEquals(
            "La plus récente des vidéos commencées", 2 to false,
            next(watched("lien:S.S01E01.mkv", 40, at = 1), watched("lien:S.S01E02.mkv", 20, at = 2), watched("lien:S.S01E03.mkv", 100, at = 3))
        )
        assertEquals("À peine ouverte : pas commencée", 1 to false, next(watched("lien:S.S01E02.mkv", 0)))
        assertEquals("Tout vu : on recommence", 1 to true, next(watched("lien:S.S01E04.mkv", 100)))
        assertNull(emptyList<Video>().nextToWatch { null })
    }

    @Test
    fun `resuming starts where the video stopped`() {
        assertEquals(2_400_000L, listOf(video("S.S01E01.mkv")).nextToWatch { watched(it, 40) }?.resumeAtMs)
    }
}
