package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SaveWatchProgressUseCaseTest {

    private val repository: WatchHistoryRepository = mockk(relaxed = true)
    private val useCase = SaveWatchProgressUseCase(repository)

    private fun entry(positionMs: Long, durationMs: Long) = WatchHistory(
        fileLink = "https://link",
        torrentId = "t1",
        filename = "f.mkv",
        positionMs = positionMs,
        durationMs = durationMs,
        watchedAt = 0L
    )

    @Test
    fun `save called when progress is below 95 percent`() = runTest {
        val e = entry(positionMs = 1_000L, durationMs = 10_000L) // 10%
        useCase(e)
        coVerify(exactly = 1) { repository.save(e) }
        coVerify(exactly = 0) { repository.delete(any()) }
    }

    @Test
    fun `delete called when progress reaches 95 percent threshold`() = runTest {
        val e = entry(positionMs = 9_500L, durationMs = 10_000L) // 95%
        useCase(e)
        coVerify(exactly = 1) { repository.delete("https://link") }
        coVerify(exactly = 0) { repository.save(any()) }
    }

    @Test
    fun `delete called when progress is above 95 percent`() = runTest {
        val e = entry(positionMs = 9_900L, durationMs = 10_000L) // 99%
        useCase(e)
        coVerify(exactly = 1) { repository.delete("https://link") }
    }

    @Test
    fun `no-op when positionMs is zero`() = runTest {
        val e = entry(positionMs = 0L, durationMs = 10_000L)
        useCase(e)
        coVerify(exactly = 0) { repository.save(any()) }
        coVerify(exactly = 0) { repository.delete(any()) }
    }

    @Test
    fun `no-op when positionMs is negative`() = runTest {
        val e = entry(positionMs = -1L, durationMs = 10_000L)
        useCase(e)
        coVerify(exactly = 0) { repository.save(any()) }
        coVerify(exactly = 0) { repository.delete(any()) }
    }
}
