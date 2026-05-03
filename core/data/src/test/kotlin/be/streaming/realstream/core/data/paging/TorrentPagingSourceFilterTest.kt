package be.streaming.realstream.core.data.paging

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TorrentPagingSourceFilterTest {

    // === Torrents vidéo → doivent passer ===

    @Test
    fun `video torrent mkv passes filter`() {
        assertTrue(isLikelyVideoTorrent("Breaking.Bad.S01E01.1080p.BluRay.mkv"))
    }

    @Test
    fun `video torrent mp4 passes filter`() {
        assertTrue(isLikelyVideoTorrent("Inception.2010.1080p.WEB-DL.mp4"))
    }

    @Test
    fun `season pack folder name no extension passes filter`() {
        assertTrue(isLikelyVideoTorrent("Breaking.Bad.S01.COMPLETE.1080p.BluRay"))
    }

    @Test
    fun `torrent folder name without extension passes filter`() {
        assertTrue(isLikelyVideoTorrent("Game.of.Thrones.Season.3"))
    }

    @Test
    fun `avi extension passes filter`() {
        assertTrue(isLikelyVideoTorrent("Movie.Title.2005.avi"))
    }

    // === Torrents non-vidéo → doivent être filtrés ===

    @Test
    fun `ebook epub is filtered out`() {
        assertFalse(isLikelyVideoTorrent("Some.Book.epub"))
    }

    @Test
    fun `pdf is filtered out`() {
        assertFalse(isLikelyVideoTorrent("Document.Name.pdf"))
    }

    @Test
    fun `software exe is filtered out`() {
        assertFalse(isLikelyVideoTorrent("Adobe.Photoshop.exe"))
    }

    @Test
    fun `iso image is filtered out`() {
        assertFalse(isLikelyVideoTorrent("Ubuntu.22.04.iso"))
    }

    @Test
    fun `audio only mp3 is filtered out`() {
        assertFalse(isLikelyVideoTorrent("Album.Artist.mp3"))
    }

    @Test
    fun `zip archive is filtered out`() {
        assertFalse(isLikelyVideoTorrent("Backup.Files.zip"))
    }

    @Test
    fun `subtitle srt is filtered out`() {
        assertFalse(isLikelyVideoTorrent("Movie.Title.srt"))
    }

    @Test
    fun `extension check is case insensitive`() {
        assertFalse(isLikelyVideoTorrent("Document.PDF"))
        assertFalse(isLikelyVideoTorrent("Software.EXE"))
        assertTrue(isLikelyVideoTorrent("Movie.MKV"))
    }
}
