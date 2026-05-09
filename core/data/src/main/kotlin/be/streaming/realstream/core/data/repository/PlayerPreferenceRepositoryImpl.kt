package be.streaming.realstream.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val KEY_PLAYER    = stringPreferencesKey("preferred_player")
private val KEY_LANGUAGE  = stringPreferencesKey("app_language")

@Singleton
class PlayerPreferenceRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : PlayerPreferenceRepository {

    override fun getPreferredPlayer(): Flow<PreferredPlayer> =
        dataStore.data.map { prefs ->
            prefs[KEY_PLAYER]?.let { runCatching { PreferredPlayer.valueOf(it) }.getOrNull() }
                ?: PreferredPlayer.EXOPLAYER
        }

    override suspend fun setPreferredPlayer(player: PreferredPlayer) {
        dataStore.edit { it[KEY_PLAYER] = player.name }
    }

    override fun getLanguage(): Flow<String> =
        dataStore.data.map { prefs -> prefs[KEY_LANGUAGE] ?: "system" }

    override suspend fun setLanguage(code: String) {
        dataStore.edit { it[KEY_LANGUAGE] = code }
    }
}
