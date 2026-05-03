package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.PreferredPlayer
import kotlinx.coroutines.flow.Flow

interface PlayerPreferenceRepository {
    fun getPreferredPlayer(): Flow<PreferredPlayer>
    suspend fun setPreferredPlayer(player: PreferredPlayer)
}
