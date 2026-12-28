package be.streaming.realstream.feature.torrents

import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MetadataLoaderTest {

    private val language = MutableStateFlow("fr")
    private val repository = mockk<MetadataRepository>()
    private val preferences = mockk<PlayerPreferenceRepository> { every { getLanguage() } returns language }

    private fun movie(title: String) = Result.success(MediaMetadata.Movie(title, null, null, null, 2021, null, emptyList(), null))

    @Test
    fun `a title is asked for once, however often its card is shown`() = runTest(UnconfinedTestDispatcher()) {
        coEvery { repository.resolveMetadata("Dune.mkv") } returns movie("Dune")
        val loader = MetadataLoader(backgroundScope, repository, preferences)
        repeat(3) { loader.request("Dune.mkv") }
        assertEquals("Dune", loader.found.value["Dune.mkv"]?.title)
        coVerify(exactly = 1) { repository.resolveMetadata("Dune.mkv") }
    }

    @Test
    fun `an unreachable TMDB is asked again next time, an unknown title is not`() = runTest(UnconfinedTestDispatcher()) {
        coEvery { repository.resolveMetadata("Dune.mkv") } returns Result.failure(Exception("hors ligne"))
        coEvery { repository.resolveMetadata("Vacances.mkv") } returns Result.success(null)
        val loader = MetadataLoader(backgroundScope, repository, preferences)
        repeat(2) {
            loader.request("Dune.mkv")
            loader.request("Vacances.mkv")
        }
        coVerify(exactly = 2) { repository.resolveMetadata("Dune.mkv") }
        coVerify(exactly = 1) { repository.resolveMetadata("Vacances.mkv") }
    }

    /** Sans cela, la liste des genres s'afficherait incomplète, et TMDB recevrait mille demandes d'un coup. */
    @Test
    fun `asking for everything waits for every answer, a few at a time`() = runTest(UnconfinedTestDispatcher()) {
        val answers = (1..10).associate { "Film.$it.mkv" to CompletableDeferred<Result<MediaMetadata?>>() }
        coEvery { repository.resolveMetadata(any()) } coAnswers { answers.getValue(firstArg()).await() }
        val loader = MetadataLoader(backgroundScope, repository, preferences)
        loader.request("Film.10.mkv") // déjà demandée par son affiche
        val all = launch { loader.requestAll(answers.keys.toList()) }
        coVerify(exactly = 5) { repository.resolveMetadata(any()) }

        answers.entries.take(9).forEach { it.value.complete(movie(it.key)) }
        assertTrue("Il manque une réponse", all.isActive)
        answers.getValue("Film.10.mkv").complete(movie("Film.10.mkv"))
        assertFalse(all.isActive)
        assertEquals(10, loader.found.value.size)
        coVerify(exactly = 10) { repository.resolveMetadata(any()) }
    }

    /** Une réponse partie dans l'ancienne langue peut arriver après le changement. */
    @Test
    fun `changing the language replaces every title, even those still awaited`() = runTest(UnconfinedTestDispatcher()) {
        val slow = CompletableDeferred<Result<MediaMetadata?>>()
        coEvery { repository.resolveMetadata("Dune.mkv") } coAnswers { slow.await() } andThen movie("Дюна")
        val loader = MetadataLoader(backgroundScope, repository, preferences)
        loader.request("Dune.mkv")
        assertNull(loader.found.value["Dune.mkv"])

        language.value = "ru"
        assertEquals("Дюна", loader.found.value["Dune.mkv"]?.title)
        slow.complete(movie("Dune"))
        assertEquals("Дюна", loader.found.value["Dune.mkv"]?.title)
    }
}
