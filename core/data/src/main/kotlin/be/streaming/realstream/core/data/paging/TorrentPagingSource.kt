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

private const val TAG = "TorrentPagingSource"
private const val FIRST_PAGE = 1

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

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Torrent> {
        val page = params.key ?: FIRST_PAGE
        Log.d(TAG, "load(page=$page, limit=${params.loadSize})")
        return try {
            val response = api.getTorrents(page = page, limit = params.loadSize)
            Log.d(TAG, "/torrents → HTTP ${response.code()}")

            if (!response.isSuccessful) {
                val error = ApiException(response.code(), response.errorBody()?.string())
                Log.w(TAG, "Erreur de /torrents : ${error.message}")
                return LoadResult.Error(error)
            }

            // 204 = vraiment 0 torrent sur ce compte (à ne plus confondre avec le bug offset=0)
            if (response.code() == 204) {
                Log.d(TAG, "204 No Content — fin de pagination (page=$page)")
                return LoadResult.Page(emptyList(), prevKey = null, nextKey = null)
            }

            val dtos = response.body() ?: emptyList()
            Log.d(TAG, "Reçu ${dtos.size} torrents (page=$page)")

            val torrents = dtos
                .filter { it.status.uppercase() == "DOWNLOADED" }
                .filter { isLikelyVideoTorrent(it.filename) }
                .map { dto ->
                    Torrent(
                        id = dto.id,
                        hash = dto.hash,
                        filename = dto.filename,
                        bytes = dto.bytes,
                        status = runCatching { TorrentStatus.valueOf(dto.status.uppercase()) }
                            .getOrDefault(TorrentStatus.ERROR),
                        progress = dto.progress,
                        seeders = dto.seeders,
                        speed = dto.speed,
                        added = dto.added,
                        links = dto.links
                    )
                }
            val sorted = when (sort) {
                TorrentSort.DATE_DESC -> torrents  // ordre API = newest first
                TorrentSort.NAME_ASC  -> torrents.sortedBy { it.filename.lowercase() }
                TorrentSort.SIZE_DESC -> torrents.sortedByDescending { it.bytes }
            }
            dao.insertAll(sorted.map { it.toEntity() })

            // Page partielle (< loadSize) = la dernière. On compte ce que l'API a renvoyé, pas ce qui reste
            // après filtrage : un seul PDF dans une page pleine cachait sinon toutes les pages suivantes.
            val nextKey = if (dtos.size < params.loadSize) null else page + 1
            LoadResult.Page(
                data = sorted,
                prevKey = if (page == FIRST_PAGE) null else page - 1,
                nextKey = nextKey
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception pendant load", e)
            LoadResult.Error(e)
        }
    }
}
