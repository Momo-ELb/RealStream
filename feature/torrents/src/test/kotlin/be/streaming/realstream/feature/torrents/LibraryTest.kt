package be.streaming.realstream.feature.torrents

import be.streaming.realstream.core.domain.fake.torrent
import be.streaming.realstream.core.domain.fake.watched
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.library.normalized
import be.streaming.realstream.core.domain.library.toLibrary
import be.streaming.realstream.core.domain.model.Favorite
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.domain.model.WatchHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {

    private val dune = torrent("1", "Dune.2021.2160p.mkv", bytes = 30)
    private val amelie = torrent("2", "Amélie.2001.1080p.mkv", bytes = 10)
    private val zodiac = torrent("3", "zodiac.2007.mkv", bytes = 20)
    private val foundation1 = torrent("4", "Foundation.S01.1080p", links = listOf("f1", "f2", "f3"))
    private val foundation2 = torrent("5", "Foundation.S02E01.1080p.mkv")

    private fun library(
        vararg torrents: Torrent,
        history: List<WatchHistory> = emptyList(),
        favorites: List<Favorite> = emptyList(),
        sort: LibrarySort = LibrarySort.RECENT
    ) = libraryOf(torrents.toList().toLibrary(), history, favorites, sort)

    private fun List<LibraryTitle>.names() = map { it.name }

    // ── Reprendre ─────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `a series is resumed once, at the episode left last`() {
        val library = library(
            dune, foundation1, foundation2,
            history = listOf(
                watched("f2", minutes = 20, filename = "Foundation.S01E02.mkv", at = 9),
                watched("f1", minutes = 10, filename = "Foundation.S01E01.mkv", at = 5),
                watched("lien-1", minutes = 30, at = 1)
            )
        )
        assertEquals(listOf("Foundation", "Dune 2021"), library.started.map { it.title.name })
        assertEquals("S1 É2", library.started[0].let { "S${it.season} É${it.episode}" })
        assertNull("Un film n'a pas d'épisode", library.started[1].episode)
        assertEquals(library.started[1], library.started(library.movies.single()))
    }

    @Test
    fun `videos seen, barely opened or gone from the account are not to resume`() {
        val history = listOf(watched("lien-1", minutes = 59), watched("lien-2", minutes = 1), watched("parti", minutes = 30))
        assertEquals(emptyList<StartedTitle>(), library(dune, amelie, history = history).started)
    }

    // ── Favoris ───────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `the last favorite added comes first`() {
        val library = library(dune, amelie, favorites = listOf(Favorite("1", dune.filename, 20), Favorite("2", amelie.filename, 10)))
        assertEquals(listOf("Dune 2021", "Amélie 2001"), library.favorites.names())
    }

    /** La saison par laquelle elle était devenue favorite a quitté le compte, une autre est arrivée. */
    @Test
    fun `a series stays a favorite when its torrents change`() {
        val library = library(foundation2, favorites = listOf(Favorite("parti", "Foundation.S01E03.mkv", 1), Favorite("5", foundation2.filename, 2)))
        assertEquals(listOf("Foundation"), library.favorites.names())
        assertEquals("Tout ce qu'il faut retirer", listOf("parti", "5"), library.favoriteRows.values.single())
    }

    @Test
    fun `a movie gone from the account is not listed among favorites`() {
        val library = library(amelie, favorites = listOf(Favorite("1", dune.filename, 1)))
        assertEquals(emptyList<LibraryTitle>(), library.favorites)
        assertFalse(library.isFavorite(library.movies.single()))
    }

    // ── Vu ou pas ─────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `a movie is unseen until its end, a series until its first episode`() {
        val history = listOf(
            watched("lien-1", minutes = 20),
            watched("lien-2", minutes = 60),
            watched("f1", minutes = 60, filename = "Foundation.S01E01.mkv")
        )
        val library = library(dune, amelie, zodiac, foundation1, torrent("6", "Andor.S01E01.mkv"), history = history)
        assertEquals(listOf("zodiac 2007", "Dune 2021"), library.movies.filter(library::isUnseen).names())
        assertEquals(listOf("Andor"), library.shows.filter(library::isUnseen).names())
    }

    // ── Rangées et tri ────────────────────────────────────────────────────────────────────────────

    @Test
    fun `titles are sorted by arrival, name or size`() {
        fun names(sort: LibrarySort) = library(dune, amelie, zodiac, sort = sort).movies.names()
        assertEquals(listOf("zodiac 2007", "Amélie 2001", "Dune 2021"), names(LibrarySort.RECENT))
        assertEquals(listOf("Amélie 2001", "Dune 2021", "zodiac 2007"), names(LibrarySort.NAME))
        assertEquals(listOf("Dune 2021", "zodiac 2007", "Amélie 2001"), names(LibrarySort.SIZE))
    }

    /** L'accueil montre toujours ce qui vient d'arriver, quel que soit le tri choisi dans un onglet. */
    @Test
    fun `sorting a tab does not touch the home rows`() {
        val library = library(dune, amelie, foundation2, sort = LibrarySort.NAME)
        assertEquals(listOf("Foundation", "Amélie 2001", "Dune 2021"), library.recent.names())
        assertEquals(listOf("Foundation"), library.recentShows.names())
    }

    @Test
    fun `an unfinished download is noticed`() {
        assertFalse(library(dune).isSomethingArriving)
        assertTrue(library(dune, torrent("9", "Alien.mkv", status = TorrentStatus.DOWNLOADING)).isSomethingArriving)
    }

    // ── Recherche ─────────────────────────────────────────────────────────────────────────────────

    private fun search(query: String, vararg torrents: Torrent, translated: Map<String, String> = emptyMap()) =
        torrents.toList().toLibrary().matching(query.normalized()) { translated[it.filename] }.names()

    @Test
    fun `search ignores case, accents and the order of the words`() {
        assertEquals(listOf("Amélie 2001"), search("AMELIE", dune, amelie))
        assertEquals(listOf("Dune 2021"), search("2160p dune", dune, amelie))
        assertEquals(emptyList<String>(), search("dune amelie", dune, amelie))
    }

    @Test
    fun `titles that start with the words come first`() {
        val list = arrayOf(torrent("1", "The.Last.of.Dunes.mkv"), torrent("2", "Into.Dune.mkv"), torrent("3", "Dune.mkv"))
        assertEquals("Dune", search("dune", *list).first())
    }

    @Test
    fun `a title is found by the name shown, and by its file name`() {
        val spirited = torrent("1", "Spirited.Away.mkv")
        val translated = mapOf(spirited.filename to "Le Voyage de Chihiro")
        assertEquals(1, search("chihiro", spirited, translated = translated).size)
        assertEquals(1, search("spirited", spirited, translated = translated).size)
    }

    @Test
    fun `nothing typed shows everything, the latest first`() {
        assertEquals(listOf("Amélie 2001", "Dune 2021"), search("  ", dune, amelie))
    }
}
