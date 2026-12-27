package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.fake.FakeFavorites
import be.streaming.realstream.core.domain.fake.FakeHistory
import be.streaming.realstream.core.domain.fake.FakeTorrents
import be.streaming.realstream.core.domain.fake.season
import be.streaming.realstream.core.domain.fake.torrent
import be.streaming.realstream.core.domain.fake.watched
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.library.toLibrary
import be.streaming.realstream.core.domain.model.Favorite
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeleteTitleUseCaseTest {

    private val dune = torrent("dune", "Dune.2021.mkv")
    private val seasonOne = season("s1", "Foundation", number = 1, episodes = 2)
    private val seasonTwo = season("s2", "Foundation", number = 2, episodes = 2)
    private val torrents = FakeTorrents(dune, seasonOne, seasonTwo)
    private val history = FakeHistory(watched("lien-dune", minutes = 20), watched("lien-s1-1", minutes = 60), watched("lien-s2-1", minutes = 20))
    private val favorites = FakeFavorites(
        Favorite("dune", dune.filename, addedAt = 1),
        // Devenue favorite par un épisode qui a quitté le compte
        Favorite("parti", "Foundation.S03E01.mkv", addedAt = 2)
    )
    private val delete = DeleteTitleUseCase(torrents, history, favorites)

    private suspend fun titles() = torrents.observeTorrents().first().toLibrary()
    private suspend fun foundation() = titles().first { it is LibraryTitle.Show }

    @Test
    fun `a series goes with all its torrents, and what was known of it`() = runBlocking {
        assertTrue(delete(foundation()).isSuccess)
        assertEquals(listOf("dune"), titles().flatMap { it.torrents }.map { it.id })
        assertNull(history.get("lien-s1-1"))
        assertNull(history.get("lien-s2-1"))
        assertEquals("Le reste ne bouge pas", listOf("dune"), favorites.observeFavorites().first().map { it.torrentId })
        assertNotNull(history.get("lien-dune"))
    }

    @Test
    fun `what Real-Debrid refuses to delete stays, and can be asked again`() = runBlocking {
        torrents.undeletable += "s2"
        assertTrue(delete(foundation()).isFailure)
        assertEquals(listOf("s2"), foundation().torrents.map { it.id })
        assertNotNull("La position dans ce qui reste", history.get("lien-s2-1"))
        assertEquals("Elle reste favorite", 2, favorites.observeFavorites().first().size)

        torrents.undeletable.clear()
        assertTrue(delete(foundation()).isSuccess)
        assertEquals(1, titles().size)
    }
}
