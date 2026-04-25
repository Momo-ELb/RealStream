package be.streaming.realstream.core.data.repository

import be.streaming.realstream.core.domain.model.StreamLink
import be.streaming.realstream.core.domain.model.User
import be.streaming.realstream.core.domain.repository.StreamRepository
import be.streaming.realstream.core.network.api.RealDebridApiService
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StreamRepositoryImpl @Inject constructor(
    private val api: RealDebridApiService
) : StreamRepository {

    override suspend fun unrestrictLink(link: String): Result<StreamLink> = runCatching {
        val response = api.unrestrictLink(link)
        val body = response.body() ?: error("Unrestrict failed: ${response.code()}")
        StreamLink(
            id = body.id,
            filename = body.filename,
            mimeType = body.mimeType,
            fileSize = body.fileSize,
            link = body.link,
            host = body.host,
            download = body.download
        )
    }

    override suspend fun getUser(): Result<User> = runCatching {
        val response = api.getUser()
        val body = response.body() ?: error("User fetch failed: ${response.code()}")
        User(
            id = body.id,
            username = body.username,
            email = body.email,
            type = body.type,
            premium = body.premium,
            expiration = body.expiration,
            avatar = body.avatar
        )
    }
}
