package be.streaming.realstream.core.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import be.streaming.realstream.core.domain.model.PreferredPlayer
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val KEY_PLAYER   = stringPreferencesKey("preferred_player")
private val KEY_LANGUAGE = stringPreferencesKey("app_language")
private val KEY_SUBTITLE = stringPreferencesKey("subtitle_language")
private val KEY_TERMS    = booleanPreferencesKey("terms_accepted")

// Keep in sync with MainActivity.LOCALE_PREFS / LOCALE_KEY
private const val LOCALE_PREFS = "realstream_locale"
private const val LOCALE_KEY   = "language"

// Sync prefs for terms (readable before DataStore emits)
private const val TERMS_PREFS = "realstream_terms"
private const val TERMS_KEY   = "terms_accepted"

@Singleton
class PlayerPreferenceRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @ApplicationContext private val context: Context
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
        // Dual-write to SharedPreferences so attachBaseContext can read synchronously
        context.getSharedPreferences(LOCALE_PREFS, Context.MODE_PRIVATE)
            .edit().putString(LOCALE_KEY, code).apply()
    }

    override fun getSubtitleLanguage(): Flow<String?> =
        dataStore.data.map { it[KEY_SUBTITLE] }

    override suspend fun setSubtitleLanguage(lang: String?) {
        dataStore.edit { prefs ->
            if (lang == null) prefs.remove(KEY_SUBTITLE) else prefs[KEY_SUBTITLE] = lang
        }
    }

    override fun hasAcceptedTerms(): Boolean =
        context.getSharedPreferences(TERMS_PREFS, Context.MODE_PRIVATE)
            .getBoolean(TERMS_KEY, false)

    override suspend fun setTermsAccepted() {
        dataStore.edit { it[KEY_TERMS] = true }
        context.getSharedPreferences(TERMS_PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(TERMS_KEY, true).apply()
    }
}
