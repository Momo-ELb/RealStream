package be.streaming.realstream.feature.torrents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Carte qui a le focus en arrivant sur l'accueil. */
class EntryCardTest {

    private val sections = listOf(listOf("favori:1"), listOf("en_cours:2"), listOf("torrent:1", "torrent:2"))

    @Test
    fun `the first card at first, the last opened one afterwards`() {
        assertEquals("favori:1", entryCard(last = null, sections))
        assertEquals("torrent:2", entryCard(last = "torrent:2", sections))
    }

    @Test
    fun `a card that is gone gives way to the first one`() {
        assertEquals("favori:1", entryCard(last = "en_cours:9", sections))
        assertEquals("torrent:1", entryCard(last = "favori:1", listOf(emptyList(), emptyList(), listOf("torrent:1"))))
    }

    @Test
    fun `nothing until every section is read`() {
        assertNull(entryCard(last = null, listOf(listOf("favori:1"), null, emptyList())))
        assertNull(entryCard(last = null, listOf(emptyList(), emptyList(), emptyList())))
    }
}
