package be.streaming.realstream.core.data.paging

import android.util.Log
import androidx.paging.PagingSource
import androidx.paging.PagingState
import be.streaming.realstream.core.data.local.dao.TorrentDao
import be.streaming.realstream.core.data.local.entity.toEntity
import be.streaming.realstream.core.domain.model.ApiException
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentSort
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.network.api.RealDebridApiService
import be.streaming.realstream.core.network.dto.TorrentDto
import kotlinx.coroutines.CancellationException

private const val TAG = "TorrentPagingSource"
private const val FIRST_PAGE = 1

/** Pour les tris qui demandent toute la liste ; Real-Debrid accepte jusqu'à 5000. */
private const val WHOLE_LIST_PAGE_SIZE = 1000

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

class TorrentPagingSource(
    private val api: RealDebridApiService,
    private val dao: TorrentDao,
    private val sort: TorrentSort = TorrentSort.DATE_DESC
) : PagingSource<Int, Torrent>() {

    // Real-Debrid utilise une pagination par `page` (1-indexed). offset=0 déclenche un bug
    // côté API qui renvoie 204 No Content même si la liste contient des torrents.
    override fun getRefreshKey(state: PagingState<Int, Torrent>): Int? =
        state.anchorPosition?.let { state.closestPageToPosition(it)?.prevKey?.plus(1) }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Torrent> = try {
        when (sort) {
            TorrentSort.DATE_DESC -> loadPage(params.key ?: FIRST_PAGE, params.loadSize)
            TorrentSort.NAME_ASC -> loadWholeList { videos -> videos.sortedBy { it.filename.lowercase() } }
            TorrentSort.SIZE_DESC -> loadWholeList { videos -> videos.sortedByDescending { it.bytes } }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Exception pendant load", e)
        LoadResult.Error(e)
    }

    /** Real-Debrid donne sa liste du plus récent au plus ancien : une page suffit pour commencer à afficher. */
    private suspend fun loadPage(page: Int, size: Int): LoadResult<Int, Torrent> {
        val received = fetch(page, size)
        return LoadResult.Page(
            data = received.toVideos().also { store(it) },
            prevKey = if (page == FIRST_PAGE) null else page - 1,
            // Page partielle = la dernière. On compte ce que l'API a renvoyé, pas ce qui reste après filtrage :
            // un seul PDF dans une page pleine cachait sinon toutes les pages suivantes.
            nextKey = if (received.size < size) null else page + 1
        )
    }

    /** Les autres tris portent sur toute la liste : triées une à une, les pages se suivraient sans ordre entre elles. */
    private suspend fun loadWholeList(sorted: (List<Torrent>) -> List<Torrent>): LoadResult<Int, Torrent> {
        val all = mutableListOf<TorrentDto>()
        var page = FIRST_PAGE
        do {
            val received = fetch(page++, WHOLE_LIST_PAGE_SIZE)
            all += received
        } while (received.size == WHOLE_LIST_PAGE_SIZE)
        return LoadResult.Page(data = sorted(all.toVideos()).also { store(it) }, prevKey = null, nextKey = null)
    }

    /** Une page de la liste ; vide après la dernière (Real-Debrid répond alors 204, sans corps). */
    private suspend fun fetch(page: Int, limit: Int): List<TorrentDto> {
        val response = api.getTorrents(page = page, limit = limit)
        Log.d(TAG, "/torrents page=$page limit=$limit → HTTP ${response.code()}, ${response.body()?.size ?: 0} torrents")
        if (!response.isSuccessful) throw ApiException(response.code(), response.errorBody()?.string())
        return response.body().orEmpty()
    }

    private suspend fun store(torrents: List<Torrent>) = dao.insertAll(torrents.map { it.toEntity() })

    private fun List<TorrentDto>.toVideos(): List<Torrent> =
        filter { it.status.equals("downloaded", ignoreCase = true) && isLikelyVideoTorrent(it.filename) }.map { dto ->
            Torrent(
                id = dto.id,
                hash = dto.hash,
                filename = dto.filename,
                bytes = dto.bytes,
                status = TorrentStatus.DOWNLOADED,
                progress = dto.progress,
                seeders = dto.seeders,
                speed = dto.speed,
                added = dto.added,
                links = dto.links
            )
        }
}
