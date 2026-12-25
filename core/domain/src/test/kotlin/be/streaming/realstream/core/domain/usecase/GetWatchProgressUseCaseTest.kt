package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GetWatchProgressUseCaseTest {

    private val repository: WatchHistoryRepository = mockk(relaxed = true)
    private val useCase = GetWatchProgressUseCase(repository)

    private fun entry(positionMs: Long, durationMs: Long) = WatchHistory(
        fileLink = "link",
        torrentId = "t1",
        filename = "f.mkv",
        positionMs = positionMs,
        durationMs = durationMs,
        watchedAt = 0L
    )

    @Test
    fun `returns entry when below threshold`() = runTest {
        val e = entry(positionMs = 5_000L, durationMs = 10_000L) // 50%
        coEvery { repository.get("link") } returns e
        assertEquals(e, useCase("link"))
        coVerify(exactly = 0) { repository.delete(any()) }
    }

    @Test
    fun `finished video restarts from the beginning and stays marked as watched`() = runTest {
        val e = entry(positionMs = 9_800L, durationMs = 10_000L) // 98%
        coEvery { repository.get("link") } returns e
        assertNull(useCase("link"))
        coVerify(exactly = 0) { repository.delete(any()) }
    }

    @Test
    fun `returns null when no entry exists`() = runTest {
        coEvery { repository.get("link") } returns null
        assertNull(useCase("link"))
        coVerify(exactly = 0) { repository.delete(any()) }
    }
}
