package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.StreamLink
import be.streaming.realstream.core.domain.model.User

interface StreamRepository {
    suspend fun unrestrictLink(link: String): Result<StreamLink>
    suspend fun getUser(): Result<User>
}
