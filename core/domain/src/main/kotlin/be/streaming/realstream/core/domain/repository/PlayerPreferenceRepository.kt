package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.PreferredPlayer
import kotlinx.coroutines.flow.Flow

interface PlayerPreferenceRepository {
    fun getPreferredPlayer(): Flow<PreferredPlayer>
    suspend fun setPreferredPlayer(player: PreferredPlayer)
    fun getLanguage(): Flow<String>
    suspend fun setLanguage(code: String)
    fun getSubtitleLanguage(): Flow<String?>
    suspend fun setSubtitleLanguage(lang: String?)
    fun hasAcceptedTerms(): Boolean
    suspend fun setTermsAccepted()
}
