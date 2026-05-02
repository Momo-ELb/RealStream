package be.streaming.realstream.core.data.paging

import android.util.Log
import androidx.paging.PagingSource
import androidx.paging.PagingState
import be.streaming.realstream.core.data.local.dao.TorrentDao
import be.streaming.realstream.core.data.local.entity.toEntity
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.network.api.RealDebridApiService

private const val TAG = "TorrentPagingSource"

class TorrentPagingSource(
    private val api: RealDebridApiService,
    private val dao: TorrentDao
) : PagingSource<Int, Torrent>() {

    override fun getRefreshKey(state: PagingState<Int, Torrent>): Int? =
        state.anchorPosition?.let { state.closestPageToPosition(it)?.prevKey?.plus(1) }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Torrent> {
        val offset = params.key ?: 0
        Log.d(TAG, "load(offset=$offset, limit=${params.loadSize})")
        return try {
            val response = api.getTorrents(offset = offset, limit = params.loadSize)
            Log.d(TAG, "/torrents → HTTP ${response.code()}")

            if (!response.isSuccessful) {
                val err = response.errorBody()?.string() ?: "HTTP ${response.code()}"
                Log.w(TAG, "Erreur HTTP : $err")
                return LoadResult.Error(Exception(err))
            }

            // Real-Debrid renvoie 204 No Content quand la liste est vide → fin de pagination
            if (response.code() == 204) {
                Log.d(TAG, "204 No Content — aucun torrent sur ce compte")
                return LoadResult.Page(emptyList(), prevKey = null, nextKey = null)
            }

            val dtos = response.body() ?: emptyList()
            Log.d(TAG, "Reçu ${dtos.size} torrents depuis l'API")
            if (dtos.isEmpty() && offset == 0) {
                Log.w(TAG, "Body vide alors que HTTP 200 — cas inhabituel, vérifier le compte RD")
            }

            val torrents = dtos.map { dto ->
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
            dao.insertAll(torrents.map { it.toEntity() })

            // Si la page reçue est partielle (< loadSize), c'est la dernière → pas de nextKey
            val nextKey = if (torrents.size < params.loadSize) null else offset + torrents.size
            LoadResult.Page(
                data = torrents,
                prevKey = if (offset == 0) null else (offset - params.loadSize).coerceAtLeast(0),
                nextKey = nextKey
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception pendant load", e)
            LoadResult.Error(e)
        }
    }
}
