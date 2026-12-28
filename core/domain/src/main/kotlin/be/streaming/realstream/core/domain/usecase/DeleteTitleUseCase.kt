package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.library.showKeyOf
import be.streaming.realstream.core.domain.repository.FavoriteRepository
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Une longue série peut compter des dizaines de torrents, et Real-Debrid refuse les rafales. */
private const val PARALLEL_REQUESTS = 4

/** Supprime un titre du compte Real-Debrid, et ce que l'appareil en savait : où l'on en était, et s'il était favori. */
class DeleteTitleUseCase(
    private val torrents: TorrentRepository,
    private val history: WatchHistoryRepository,
    private val favorites: FavoriteRepository
) {
    /** @return un échec si Real-Debrid a refusé une partie du titre : elle est encore dans la bibliothèque */
    suspend operator fun invoke(title: LibraryTitle): Result<Unit> {
        val gate = Semaphore(PARALLEL_REQUESTS)
        val answers = coroutineScope {
            title.torrents.map { torrent ->
                async { gate.withPermit { torrents.delete(torrent.id).onSuccess { history.deleteAll(torrent.links) } } }
            }.awaitAll()
        }
        answers.firstOrNull { it.isFailure }?.let { return it }
        val ids = title.torrents.map { it.id }.toSet()
        val rows = favorites.observeFavorites().first().filter { it.torrentId in ids || showKeyOf(it.filename) == title.key }
        favorites.remove(rows.map { it.torrentId })
        return Result.success(Unit)
    }
}
