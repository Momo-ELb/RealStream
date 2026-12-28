package be.streaming.realstream.feature.torrents

import be.streaming.realstream.core.domain.fake.torrent
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.library.toLibrary
import be.streaming.realstream.core.domain.model.MediaMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.Locale

class TitleFilterTest {

    /** Ajoutés dans cet ordre ; le dernier est inconnu de TMDB. */
    private val titles = listOf("Dune", "Zodiac", "Alien", "Vacances")
        .mapIndexed { i, name -> torrent("${9 - i}", "$name.mkv") }.toLibrary()
    private val metadata = mapOf(
        "Dune.mkv" to movie("Science-Fiction", "Aventure"),
        "Zodiac.mkv" to movie("Thriller", "Épouvante"),
        "Alien.mkv" to movie("Science-Fiction", "Thriller")
    )

    private fun movie(vararg genres: String) = MediaMetadata.Movie("", null, null, null, null, null, genres.toList(), null)

    private fun filtered(filter: TitleFilter, areGenresKnown: Boolean = true, metadata: Map<String, MediaMetadata> = this.metadata) =
        titles.filteredBy(filter, isUnseen = { it.name != "Alien" }, metadata, areGenresKnown, Locale.FRENCH)

    private fun List<LibraryTitle>.names() = map { it.name }

    @Test
    fun `without a filter, everything stays in its order`() {
        val all = filtered(TitleFilter())
        assertEquals(titles, all.titles)
        assertEquals(3, all.unseenCount)
        assertEquals(4, all.allGenresCount)
        // É avant S : l'ordre de la langue, pas celui des codes
        assertEquals(listOf("Aventure" to 1, "Épouvante" to 1, "Science-Fiction" to 2, "Thriller" to 2), all.genres)
    }

    @Test
    fun `both filters combine, and each number says what would be left`() {
        val thrillers = filtered(TitleFilter(genre = "Thriller"))
        assertEquals(listOf("Zodiac", "Alien"), thrillers.titles.names())
        assertEquals("Un thriller pas encore vu", 1, thrillers.unseenCount)

        val unseen = filtered(TitleFilter(onlyUnseen = true, genre = "Thriller"))
        assertEquals(listOf("Zodiac"), unseen.titles.names())
        assertEquals(3, unseen.allGenresCount)
        assertEquals(listOf("Aventure" to 1, "Épouvante" to 1, "Science-Fiction" to 1, "Thriller" to 1), unseen.genres)
    }

    @Test
    fun `the chosen genre stays in the list even with nothing left`() {
        val onlyAlien = titles.filter { it.name == "Alien" }
        val filtered = onlyAlien.filteredBy(TitleFilter(true, "Thriller"), { false }, metadata, areGenresKnown = true, Locale.FRENCH)
        assertEquals(emptyList<LibraryTitle>(), filtered.titles)
        assertEquals(listOf("Thriller" to 0), filtered.genres)
    }

    /** La langue a changé, ou le dernier titre de ce genre a été supprimé. */
    @Test
    fun `a genre nobody has any more is dropped, once TMDB has answered for all`() {
        val asked = TitleFilter(genre = "Western")
        assertEquals("TMDB n'a pas fini de répondre", 0, filtered(asked, areGenresKnown = false).titles.size)
        val known = filtered(asked)
        assertEquals(titles, known.titles)
        assertFalse(known.filter.isActive)
    }
}
