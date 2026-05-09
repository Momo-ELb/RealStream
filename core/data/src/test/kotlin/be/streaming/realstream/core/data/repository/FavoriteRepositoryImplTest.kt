package be.streaming.realstream.core.data.repository

import be.streaming.realstream.core.data.local.dao.FavoriteDao
import be.streaming.realstream.core.data.local.entity.FavoriteEntity
import be.streaming.realstream.core.domain.model.Favorite
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteRepositoryImplTest {

    private val dao: FavoriteDao = mockk(relaxed = true)
    private val repository = FavoriteRepositoryImpl(dao)

    @Test
    fun `observeFavorites maps entity list to Favorite domain list`() = runTest {
        coEvery { dao.observeAll() } returns flowOf(
            listOf(FavoriteEntity(torrentId = "t1", filename = "f.mkv", addedAt = 100L))
        )

        val result = repository.observeFavorites().first()

        assertEquals(1, result.size)
        assertEquals(Favorite(torrentId = "t1", filename = "f.mkv", addedAt = 100L), result[0])
    }

    @Test
    fun `observeFavoriteIds returns set of torrentIds`() = runTest {
        coEvery { dao.observeIds() } returns flowOf(listOf("t1", "t2"))

        val result = repository.observeFavoriteIds().first()

        assertEquals(setOf("t1", "t2"), result)
    }

    @Test
    fun `toggle inserts when torrentId not present`() = runTest {
        coEvery { dao.exists("t1") } returns 0

        repository.toggle("t1", "f.mkv")

        coVerify { dao.insert(match { it.torrentId == "t1" && it.filename == "f.mkv" }) }
        coVerify(exactly = 0) { dao.delete(any()) }
    }

    @Test
    fun `toggle deletes when torrentId already present`() = runTest {
        coEvery { dao.exists("t1") } returns 1

        repository.toggle("t1", "f.mkv")

        coVerify { dao.delete("t1") }
        coVerify(exactly = 0) { dao.insert(any()) }
    }

    @Test
    fun `observeFavorites empty when dao emits empty list`() = runTest {
        coEvery { dao.observeAll() } returns flowOf(emptyList())

        val result = repository.observeFavorites().first()

        assertTrue(result.isEmpty())
    }
}
