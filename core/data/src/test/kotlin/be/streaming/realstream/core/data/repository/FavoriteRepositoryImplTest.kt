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
import org.junit.Test

class FavoriteRepositoryImplTest {

    private val dao: FavoriteDao = mockk(relaxed = true)
    private val repository = FavoriteRepositoryImpl(dao)

    @Test
    fun `favorites come from the database`() = runTest {
        coEvery { dao.observeAll() } returns flowOf(listOf(FavoriteEntity(torrentId = "t1", filename = "f.mkv", addedAt = 100L)))
        assertEquals(listOf(Favorite(torrentId = "t1", filename = "f.mkv", addedAt = 100L)), repository.observeFavorites().first())
    }

    @Test
    fun `adding and removing reach the database`() = runTest {
        repository.add("t1", "f.mkv")
        coVerify { dao.insert(match { it.torrentId == "t1" && it.filename == "f.mkv" }) }

        repository.remove(listOf("t1", "t2"))
        coVerify { dao.delete(listOf("t1", "t2")) }
    }
}
