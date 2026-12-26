package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.library.toLibrary
import be.streaming.realstream.core.domain.repository.TorrentRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** La bibliothèque rangée par titre, la dernière arrivée d'abord. */
class GetLibraryUseCase(
    private val repository: TorrentRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default // des milliers de noms à lire, hors du fil de l'écran
) {
    operator fun invoke(): Flow<List<LibraryTitle>> =
        repository.observeTorrents().map { it.toLibrary() }.flowOn(dispatcher)

    /** Le titre dont fait partie [torrentId], même si la liste n'a pas encore été reçue. */
    suspend fun titleOf(torrentId: String): Result<LibraryTitle> {
        val known = invoke().first().firstOrNull { title -> title.torrents.any { it.id == torrentId } }
        return if (known != null) Result.success(known) else repository.getTorrentInfo(torrentId).map { listOf(it).toLibrary().single() }
    }
}
