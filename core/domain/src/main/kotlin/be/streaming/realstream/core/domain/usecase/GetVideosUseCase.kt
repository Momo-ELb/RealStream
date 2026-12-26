package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.library.Video
import be.streaming.realstream.core.domain.library.inViewingOrder
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.repository.TorrentRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Une longue série peut compter des dizaines de torrents, et Real-Debrid refuse les rafales. */
private const val PARALLEL_REQUESTS = 4
private const val HTTP_NOT_FOUND = 404

/** Les vidéos d'un titre, dans l'ordre où on les regarde. */
class GetVideosUseCase(private val repository: TorrentRepository) {

    suspend operator fun invoke(title: LibraryTitle): Result<List<Video>> = try {
        val gate = Semaphore(PARALLEL_REQUESTS)
        val videos = coroutineScope {
            title.torrents.filter { it.status.isPlayable }
                .map { torrent -> async { gate.withPermit { videosOf(torrent) } } }
                .awaitAll()
        }
        Result.success(videos.flatten().inViewingOrder())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun videosOf(torrent: Torrent): List<Video> {
        // Un seul fichier : la liste en dit assez, inutile d'interroger Real-Debrid.
        torrent.links.singleOrNull()?.let { link ->
            return listOf(Video.of(torrent.id, torrent.filename, link, torrent.filename, torrent.bytes))
        }
        val detailed = repository.getTorrentInfo(torrent.id).getOrElse { error ->
            if (error is ApiException && error.code == HTTP_NOT_FOUND) return emptyList() // supprimé entre-temps
            throw error
        }
        return detailed.videos.map { (file, link) -> Video.of(torrent.id, torrent.filename, link, file.name, file.bytes) }
    }
}
