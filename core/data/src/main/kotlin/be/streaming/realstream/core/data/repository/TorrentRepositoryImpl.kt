package be.streaming.realstream.core.data.repository

import android.util.Log
import be.streaming.realstream.core.data.local.dao.TorrentDao
import be.streaming.realstream.core.data.local.entity.toDomain
import be.streaming.realstream.core.data.local.entity.toEntity
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentFile
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.network.api.RealDebridApiService
import be.streaming.realstream.core.network.dto.TorrentDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "TorrentRepository"

/** Assez petit pour que la première page arrive vite, assez grand pour rester loin des 250 appels par minute. */
private const val PAGE_SIZE = 250
private const val HTTP_NOT_FOUND = 404

/** Abandonnés par Real-Debrid, ou en attente d'un choix à faire sur son site : ils n'arriveront pas tout seuls. */
private val STUCK_STATUSES = setOf(
    TorrentStatus.MAGNET_ERROR, TorrentStatus.ERROR, TorrentStatus.VIRUS, TorrentStatus.DEAD, TorrentStatus.WAITING_FILES_SELECTION
)

private val NON_VIDEO_EXTENSIONS = setOf(
    "pdf", "epub", "mobi", "azw", "djvu",
    "doc", "docx", "xls", "xlsx", "ppt", "pptx",
    "zip", "rar", "7z", "tar", "gz", "bz2",
    "exe", "msi", "dmg", "deb", "rpm", "apk",
    "mp3", "flac", "wav", "ogg", "aac", "m4a", "wma",
    "jpg", "jpeg", "png", "gif", "bmp", "webp",
    "nfo", "txt", "srt", "sub", "idx", "ssa", "ass",
    "iso", "img", "bin", "cue"
)

internal fun isLikelyVideoTorrent(filename: String): Boolean {
    val ext = filename.substringAfterLast(".", "").lowercase().trim()
    return ext.isEmpty() || ext !in NON_VIDEO_EXTENSIONS
}

@Singleton
class TorrentRepositoryImpl @Inject constructor(
    private val api: RealDebridApiService,
    private val dao: TorrentDao
) : TorrentRepository {

    private val refreshing = Mutex()

    /** Ce qu'on a supprimé : une mise à jour en cours l'a peut-être encore reçu. */
    private val deleted: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override fun observeTorrents(): Flow<List<Torrent>> =
        dao.observeAll().map { torrents -> torrents.map { it.toDomain() } }.distinctUntilChanged()

    /** Chaque page est écrite dès qu'elle arrive : au premier lancement, l'accueil n'attend pas la dernière. */
    override suspend fun refresh(): Result<Unit> = refreshing.withLock {
        val startedAt = System.currentTimeMillis()
        try {
            var page = 1
            do {
                val received = fetch(page++)
                dao.insertAll(received.mapNotNull { it.toVideo() }.filter { it.id !in deleted }.map { it.toEntity(cachedAt = startedAt) })
            } while (received.size == PAGE_SIZE)
            dao.deleteCachedBefore(startedAt)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Bibliothèque non mise à jour", e)
            Result.failure(e)
        }
    }

    /** Après une mise à jour en cours, qui réécrirait la liste qu'on vient d'effacer. */
    override suspend fun forget() = refreshing.withLock { dao.clearAll() }

    override suspend fun getTorrentInfo(id: String): Result<Torrent> = runCatching {
        val body = api.getTorrentInfo(id).bodyOrThrow()
        Torrent(
            id = body.id,
            hash = body.hash,
            filename = body.filename,
            bytes = body.bytes,
            status = statusOf(body.status) ?: TorrentStatus.ERROR,
            progress = body.progress,
            seeders = body.seeders,
            speed = body.speed,
            added = body.added,
            links = body.links,
            files = body.files.map { TorrentFile(id = it.id, path = it.path, bytes = it.bytes, selected = it.selected == 1) }
        )
    }

    override suspend fun delete(id: String): Result<Unit> = try {
        deleted += id
        val response = api.deleteTorrent(id)
        // Déjà supprimé, depuis le site ou un autre appareil : c'est ce qu'on voulait
        if (!response.isSuccessful && response.code() != HTTP_NOT_FOUND) throw ApiException(response.code(), response.errorBody()?.string())
        dao.delete(id)
        Result.success(Unit)
    } catch (e: Exception) {
        deleted -= id
        if (e is CancellationException) throw e
        Log.w(TAG, "Torrent non supprimé", e)
        Result.failure(e)
    }

    /**
     * Une page de la liste ; vide après la dernière (Real-Debrid répond alors 204, sans corps). Il faut `page`, qui commence
     * à 1 : avec `offset=0`, l'API renvoie 204 même quand le compte contient des torrents.
     */
    private suspend fun fetch(page: Int): List<TorrentDto> {
        val response = api.getTorrents(page = page, limit = PAGE_SIZE)
        Log.d(TAG, "/torrents page=$page → HTTP ${response.code()}, ${response.body()?.size ?: 0} torrents")
        if (!response.isSuccessful) throw ApiException(response.code(), response.errorBody()?.string())
        return response.body().orEmpty()
    }

    private fun TorrentDto.toVideo(): Torrent? {
        val status = statusOf(status)?.takeUnless { it in STUCK_STATUSES } ?: return null
        if (!isLikelyVideoTorrent(filename)) return null
        return Torrent(id, hash, filename, bytes, status, progress, seeders, speed, added, links)
    }

    /** Null pour un état que l'app ne connaît pas encore. */
    private fun statusOf(name: String): TorrentStatus? = TorrentStatus.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
}
