package be.streaming.realstream.core.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import be.streaming.realstream.core.data.local.dao.TorrentDao
import be.streaming.realstream.core.data.local.entity.toDomain
import be.streaming.realstream.core.data.paging.TorrentPagingSource
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentSort
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.network.api.RealDebridApiService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private const val TORRENTS_PAGE_SIZE = 50

@Singleton
class TorrentRepositoryImpl @Inject constructor(
    private val api: RealDebridApiService,
    private val torrentDao: TorrentDao
) : TorrentRepository {

    override fun getTorrents(sort: TorrentSort): Flow<PagingData<Torrent>> =
        Pager(
            // initialLoadSize = pageSize : l'API pagine par numéro de page. Avec la valeur par défaut (3 × pageSize),
            // « page 2, limit 50 » redonnait des torrents déjà reçus dans « page 1, limit 150 ».
            config = PagingConfig(
                pageSize = TORRENTS_PAGE_SIZE,
                initialLoadSize = TORRENTS_PAGE_SIZE,
                enablePlaceholders = false
            ),
            pagingSourceFactory = { TorrentPagingSource(api, torrentDao, sort) }
        ).flow

    override suspend fun getTorrentInfo(id: String): Result<Torrent> = runCatching {
        val response = api.getTorrentInfo(id)
        val body = response.body() ?: error("Not found: ${response.code()}")
        Torrent(
            id = body.id,
            hash = body.hash,
            filename = body.filename,
            bytes = body.bytes,
            status = be.streaming.realstream.core.domain.model.TorrentStatus.valueOf(body.status.uppercase()),
            progress = body.progress,
            seeders = body.seeders,
            speed = body.speed,
            added = body.added,
            links = body.links,
            files = body.files.map { f ->
                be.streaming.realstream.core.domain.model.TorrentFile(
                    id = f.id,
                    path = f.path,
                    bytes = f.bytes,
                    selected = f.selected == 1
                )
            }
        )
    }

    override suspend fun deleteTorrent(id: String): Result<Unit> = Result.success(Unit)

    override suspend fun getUserInfo(): Result<Triple<String, String, String>> = runCatching {
        val response = api.getUser()
        val body = response.body() ?: error("getUser HTTP ${response.code()}")
        Triple(body.username, body.email, body.type)
    }

    override suspend fun checkDownloads(): Result<Int> = runCatching {
        val response = api.getDownloads(offset = 0, limit = 50)
        if (response.code() == 204) return@runCatching 0
        val body = response.body() ?: error("getDownloads HTTP ${response.code()}")
        body.size
    }
}
