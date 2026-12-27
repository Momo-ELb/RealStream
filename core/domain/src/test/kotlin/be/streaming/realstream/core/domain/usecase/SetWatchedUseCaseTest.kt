package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.fake.FakeHistory
import be.streaming.realstream.core.domain.fake.watched
import be.streaming.realstream.core.domain.library.Video
import be.streaming.realstream.core.domain.library.nextToWatch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetWatchedUseCaseTest {

    private val episodes = (1..3).map { Video("t1", "lien-$it", "Foundation.S01E0$it.mkv", bytes = 1, season = 1, episode = it) }

    @Test
    fun `videos never opened become watched, the last one last`() = runBlocking {
        val history = FakeHistory()
        SetWatchedUseCase(history)(episodes, watched = true, now = 1_000)
        val entries = episodes.map { history.get(it.link)!! }
        assertTrue(entries.all { it.isFinished && !it.isInProgress })
        assertEquals(listOf(998L, 999L, 1_000L), entries.map { it.watchedAt })
        assertNull("Une durée inconnue ne s'affiche pas", entries.first().knownDurationMs)
        assertEquals(true, episodes.nextToWatch { link -> entries.find { it.fileLink == link } }?.alreadyWatched)
    }

    @Test
    fun `what was already known is kept`() = runBlocking {
        val started = watched("lien-1", minutes = 20, at = 5).copy(subtitleDelayMs = 750)
        val finished = watched("lien-2", minutes = 60, at = 7)
        val history = FakeHistory(started, finished)
        SetWatchedUseCase(history)(episodes.take(2), watched = true, now = 1_000)
        val first = history.get("lien-1")!!
        assertTrue(first.isFinished)
        assertEquals(started.durationMs, first.knownDurationMs)
        assertEquals(750L, first.subtitleDelayMs)
        assertEquals("Vue avant : la date ne change pas", finished, history.get("lien-2"))
    }

    @Test
    fun `unwatched means never opened`() = runBlocking {
        val history = FakeHistory(watched("lien-1", minutes = 60), watched("lien-3", minutes = 60))
        SetWatchedUseCase(history)(episodes.take(2), watched = false)
        assertNull(history.get("lien-1"))
        assertTrue(history.get("lien-3")!!.isFinished)
    }
}
