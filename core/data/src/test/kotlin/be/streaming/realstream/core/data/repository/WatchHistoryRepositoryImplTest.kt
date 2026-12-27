package be.streaming.realstream.core.data.repository

import be.streaming.realstream.core.data.local.dao.WatchHistoryDao
import be.streaming.realstream.core.data.local.entity.WatchHistoryEntity
import be.streaming.realstream.core.data.tv.WatchNextManager
import be.streaming.realstream.core.domain.model.WatchHistory
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchHistoryRepositoryImplTest {

    private val dao: WatchHistoryDao = mockk(relaxed = true)
    private val watchNext: WatchNextManager = mockk(relaxed = true)
    private val repository = WatchHistoryRepositoryImpl(dao, watchNext)

    @Test
    fun `get maps entity to domain`() = runTest {
        coEvery { dao.getByLink("link") } returns WatchHistoryEntity(
            fileLink = "link",
            torrentId = "t1",
            filename = "f.mkv",
            positionMs = 1_000L,
            durationMs = 10_000L,
            watchedAt = 42L
        )
        val result = repository.get("link")
        assertEquals("link", result!!.fileLink)
        assertEquals(1_000L, result.positionMs)
        assertEquals(10_000L, result.durationMs)
        assertEquals(42L, result.watchedAt)
    }

    @Test
    fun `get returns null when DAO returns null`() = runTest {
        coEvery { dao.getByLink("missing") } returns null
        assertNull(repository.get("missing"))
    }

    @Test
    fun `save maps domain to entity and calls upsert`() = runTest {
        val domain = WatchHistory(
            fileLink = "link", torrentId = "t1", filename = "f.mkv",
            positionMs = 500L, durationMs = 1_000L, watchedAt = 99L
        )
        repository.save(domain)
        coVerify {
            dao.upsert(match { e ->
                e.fileLink == "link" && e.positionMs == 500L && e.watchedAt == 99L
            })
        }
    }

    @Test
    fun `save syncs to Watch Next`() = runTest {
        val domain = WatchHistory(
            fileLink = "link", torrentId = "t1", filename = "f.mkv",
            positionMs = 500L, durationMs = 1_000L, watchedAt = 99L
        )
        repository.save(domain)
        coVerify { watchNext.upsert(domain) }
    }

    @Test
    fun `finished video stays in the database but leaves Watch Next`() = runTest {
        val finished = WatchHistory(
            fileLink = "link", torrentId = "t1", filename = "f.mkv",
            positionMs = 1_000L, durationMs = 1_000L, watchedAt = 99L
        )
        repository.save(finished)
        coVerify { dao.upsert(match { it.fileLink == "link" && it.positionMs == 1_000L }) }
        coVerify { watchNext.remove(setOf("link")) }
        coVerify(exactly = 0) { watchNext.upsert(any()) }
    }

    @Test
    fun `delete delegates to DAO`() = runTest {
        repository.delete("link")
        coVerify { dao.deleteByLink("link") }
    }

    @Test
    fun `delete removes from Watch Next`() = runTest {
        repository.delete("link")
        coVerify { watchNext.remove(setOf("link")) }
    }

    @Test
    fun `a whole season is saved at once, and leaves Watch Next`() = runTest {
        val episodes = (1..3).map { WatchHistory("lien-$it", "t1", "e$it.mkv", positionMs = 1L, durationMs = 1L, watchedAt = 99L, subtitleDelayMs = 500L) }
        repository.saveAll(episodes)
        coVerify(exactly = 1) {
            dao.upsertAll(match { saved -> saved.map { it.fileLink } == listOf("lien-1", "lien-2", "lien-3") && saved.all { it.subtitleDelayMs == 500L } })
        }
        coVerify(exactly = 1) { watchNext.remove(setOf("lien-1", "lien-2", "lien-3")) }

        repository.deleteAll(listOf("lien-1", "lien-2"))
        coVerify(exactly = 1) { dao.deleteByLinks(listOf("lien-1", "lien-2")) }
        coVerify(exactly = 1) { watchNext.remove(setOf("lien-1", "lien-2")) }
    }
}
