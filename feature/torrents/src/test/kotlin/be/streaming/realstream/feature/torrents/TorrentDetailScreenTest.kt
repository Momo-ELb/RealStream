package be.streaming.realstream.feature.torrents

import be.streaming.realstream.core.domain.model.TorrentFile
import be.streaming.realstream.core.domain.model.WatchHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TorrentDetailScreenTest {

    // Stub PlayStrings used throughout tests — content only needs to be distinguishable
    private val testStrings = PlayStrings(
        play = "▶ Lire",
        rewatch = "▶ Revoir",
        resumeAt = "▶ Reprendre %s",
        resumeEpisodeAt = "▶ Reprendre %1\$s à %2\$s",
        playEpisode = "▶ Lire %s",
        rewatchEpisode = "▶ Revoir %s"
    )

    // ── extractEpisodeLabel ────────────────────────────────────────────────────

    @Test
    fun `extractEpisodeLabel extracts S01E01 from standard filename`() {
        assertEquals("S01E01", extractEpisodeLabel("Show.S01E01.1080p.mkv"))
    }

    @Test
    fun `extractEpisodeLabel pads single digit season and episode`() {
        assertEquals("S02E09", extractEpisodeLabel("Series.s2e9.WEB.mkv"))
    }

    @Test
    fun `extractEpisodeLabel returns filename without extension when no SxEx pattern`() {
        assertEquals("Dune.Part.Two.2024.MULTI.2160p", extractEpisodeLabel("Dune.Part.Two.2024.MULTI.2160p.mkv"))
    }

    // ── formatDuration ────────────────────────────────────────────────────────

    @Test
    fun `formatDuration formats under one hour as MM_SS`() {
        assertEquals("45:30", formatDuration(45 * 60 * 1000L + 30 * 1000L))
    }

    @Test
    fun `formatDuration formats one hour and beyond as H_MM_SS`() {
        assertEquals("1:23:45", formatDuration(1 * 3600 * 1000L + 23 * 60 * 1000L + 45 * 1000L))
    }

    @Test
    fun `formatDuration zero returns 0_00`() {
        assertEquals("0:00", formatDuration(0L))
    }

    // ── computeSmartPlayAction — film ─────────────────────────────────────────

    private fun makeFile(id: Int, name: String) = TorrentFile(
        id = id, path = "/$name", bytes = 1_000_000_000L, selected = true
    )

    private fun makeHistory(link: String, positionMs: Long, durationMs: Long) = WatchHistory(
        fileLink = link, torrentId = "t1", filename = "file.mkv",
        positionMs = positionMs, durationMs = durationMs, watchedAt = 0L
    )

    @Test
    fun `computeSmartPlayAction film not started returns Lire`() {
        val files = listOf(makeFile(1, "Dune.2021.mkv"))
        val action = computeSmartPlayAction(files, listOf("link1"), emptyMap(), null, testStrings)
        assertTrue(action!!.label.startsWith("▶ Lire"))
        assertEquals("link1", action.link)
        assertEquals(false, action.canRestart)
    }

    @Test
    fun `computeSmartPlayAction film in progress returns Reprendre with timestamp`() {
        val files = listOf(makeFile(1, "Dune.2021.mkv"))
        val history = mapOf("link1" to makeHistory("link1", 83 * 60 * 1000L, 166 * 60 * 1000L))
        val action = computeSmartPlayAction(files, listOf("link1"), history, null, testStrings)
        assertTrue(action!!.label.startsWith("▶ Reprendre"))
        assertTrue(action.label.contains("1:23:00"))
        assertEquals(true, action.canRestart)
    }

    @Test
    fun `computeSmartPlayAction film finished returns Revoir`() {
        val files = listOf(makeFile(1, "Dune.2021.mkv"))
        val history = mapOf("link1" to makeHistory("link1", 160 * 60 * 1000L, 166 * 60 * 1000L))
        val action = computeSmartPlayAction(files, listOf("link1"), history, null, testStrings)
        assertEquals("▶ Revoir", action!!.label)
        assertEquals(false, action.canRestart)
    }

    // ── computeSmartPlayAction — série ────────────────────────────────────────

    @Test
    fun `computeSmartPlayAction series nothing watched returns Lire first episode`() {
        val files = listOf(
            makeFile(1, "Show.S01E01.mkv"),
            makeFile(2, "Show.S01E02.mkv")
        )
        val action = computeSmartPlayAction(files, listOf("l1", "l2"), emptyMap(), null, testStrings)
        assertTrue(action!!.label.contains("S01E01"))
        assertTrue(action.label.startsWith("▶ Lire"))
        assertEquals("l1", action.link)
    }

    @Test
    fun `computeSmartPlayAction series episode in progress returns Reprendre that episode`() {
        val files = listOf(
            makeFile(1, "Show.S01E01.mkv"),
            makeFile(2, "Show.S01E02.mkv"),
            makeFile(3, "Show.S01E03.mkv")
        )
        val history = mapOf(
            "l1" to makeHistory("l1", 46 * 60 * 1000L, 48 * 60 * 1000L),  // 95% → finished
            "l2" to makeHistory("l2", 22 * 60 * 1000L, 48 * 60 * 1000L)   // 45% → in progress
        )
        val action = computeSmartPlayAction(files, listOf("l1", "l2", "l3"), history, null, testStrings)
        assertTrue(action!!.label.contains("S01E02"))
        assertTrue(action.label.startsWith("▶ Reprendre"))
        assertEquals(true, action.canRestart)
    }

    @Test
    fun `computeSmartPlayAction series last done picks next episode`() {
        val files = listOf(
            makeFile(1, "Show.S01E01.mkv"),
            makeFile(2, "Show.S01E02.mkv"),
            makeFile(3, "Show.S01E03.mkv")
        )
        val history = mapOf(
            "l1" to makeHistory("l1", 46 * 60 * 1000L, 48 * 60 * 1000L),  // 95% → finished
            "l2" to makeHistory("l2", 46 * 60 * 1000L, 48 * 60 * 1000L)   // 95% → finished
        )
        val action = computeSmartPlayAction(files, listOf("l1", "l2", "l3"), history, null, testStrings)
        assertTrue(action!!.label.contains("S01E03"))
        assertTrue(action.label.startsWith("▶ Lire"))
    }

    @Test
    fun `computeSmartPlayAction series all watched returns Revoir first episode`() {
        val files = listOf(
            makeFile(1, "Show.S01E01.mkv"),
            makeFile(2, "Show.S01E02.mkv")
        )
        val history = mapOf(
            "l1" to makeHistory("l1", 46 * 60 * 1000L, 48 * 60 * 1000L),
            "l2" to makeHistory("l2", 46 * 60 * 1000L, 48 * 60 * 1000L)
        )
        val action = computeSmartPlayAction(files, listOf("l1", "l2"), history, null, testStrings)
        assertTrue(action!!.label.contains("S01E01"))
        assertTrue(action.label.startsWith("▶ Revoir"))
    }

    @Test
    fun `computeSmartPlayAction returns null when videoFiles empty`() {
        assertNull(computeSmartPlayAction(emptyList(), listOf("l1"), emptyMap(), null, testStrings))
    }

    @Test
    fun `computeSmartPlayAction returns null when no link available`() {
        val files = listOf(makeFile(1, "Dune.mkv"))
        assertNull(computeSmartPlayAction(files, emptyList(), emptyMap(), null, testStrings))
    }
}
