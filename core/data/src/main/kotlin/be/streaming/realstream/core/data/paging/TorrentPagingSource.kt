package be.streaming.realstream.core.data.paging

import androidx.paging.PagingSource
import androidx.paging.PagingState
import be.streaming.realstream.core.data.local.dao.TorrentDao
import be.streaming.realstream.core.data.local.entity.toEntity
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentStatus
import be.streaming.realstream.core.network.api.RealDebridApiService

class TorrentPagingSource(
    private val api: RealDebridApiService,
    private val dao: TorrentDao
) : PagingSource<Int, Torrent>() {

    override fun getRefreshKey(state: PagingState<Int, Torrent>): Int? =
        state.anchorPosition?.let { state.closestPageToPosition(it)?.prevKey?.plus(1) }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Torrent> {
        val offset = params.key ?: 0
        return try {
            val response = api.getTorrents(offset = offset, limit = params.loadSize)
            if (!response.isSuccessful) {
                val err = response.errorBody()?.string() ?: "HTTP ${response.code()}"
                return LoadResult.Error(Exception(err))
            }
            val dtos = response.body() ?: emptyList()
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
            dao.insertAll(torrents.map { torrent -> torrent.toEntity() })
            LoadResult.Page(
                data = torrents,
                prevKey = if (offset == 0) null else offset - params.loadSize,
                nextKey = if (torrents.isEmpty()) null else offset + params.loadSize
            )
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }
}
