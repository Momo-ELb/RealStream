package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.core.domain.model.SubtitleStyle
import kotlinx.coroutines.flow.Flow

interface PlayerPreferenceRepository {
    fun getPreferredPlayer(): Flow<PreferredPlayer>
    suspend fun setPreferredPlayer(player: PreferredPlayer)
    fun getLanguage(): Flow<String>
    suspend fun setLanguage(code: String)
    fun getSubtitleLanguage(): Flow<String?>
    suspend fun setSubtitleLanguage(lang: String?)
    fun getSubtitleStyle(): Flow<SubtitleStyle>
    suspend fun setSubtitleStyle(style: SubtitleStyle)

    /** Le téléviseur affiche-t-il autant d'images par seconde que le film ? Oui, tant qu'on n'a pas dit non. */
    fun matchesFrameRate(): Flow<Boolean>
    suspend fun setMatchesFrameRate(matches: Boolean)
    fun hasAcceptedTerms(): Boolean
    suspend fun setTermsAccepted()
}
