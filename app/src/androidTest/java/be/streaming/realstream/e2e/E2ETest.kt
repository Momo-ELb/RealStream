package be.streaming.realstream.e2e

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import be.streaming.realstream.MainActivity
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import dagger.hilt.android.testing.HiltAndroidRule
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import javax.inject.Inject

/**
 * Base des parcours de bout en bout : la vraie app (Hilt, Room, DataStore, Compose TV), un faux Real-Debrid
 * ([FakeRealDebrid]) et un faux TMDB ([FakeTmdb]) locaux, remis à zéro avant chaque test. Rien ne sort de l'appareil.
 */
abstract class E2ETest {

    @get:Rule(order = 0) val hiltRule = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    /** EncryptedSharedPreferences de l'app (jeton Real-Debrid), fourni par AppModule. */
    @Inject lateinit var securePrefs: SharedPreferences
    @Inject lateinit var preferences: PlayerPreferenceRepository

    protected val context: Context get() = ApplicationProvider.getApplicationContext()
    protected val fake = FakeRealDebrid()
    protected val tmdb = FakeTmdb()
    protected var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        fake.start()
        FakeNetworkModule.baseUrl = fake.baseUrl
        tmdb.start()
        FakeMetadataModule.baseUrl = tmdb.baseUrl
        context.deleteDatabase("realstream.db") // fiches TMDB et historique d'un test précédent
        hiltRule.inject()
        resetAppState()
    }

    @After
    fun tearDown() {
        scenario?.close()
        resetAppState()
        fake.shutdown()
        tmdb.shutdown()
    }

    private fun resetAppState() {
        securePrefs.edit().clear().commit()
        context.getSharedPreferences("realstream_terms", Context.MODE_PRIVATE).edit().clear().commit()
        language("system")
        runBlocking { preferences.setSubtitleLanguage(null) }
    }

    protected fun acceptedTerms() {
        context.getSharedPreferences("realstream_terms", Context.MODE_PRIVATE).edit().putBoolean("terms_accepted", true).commit()
    }

    protected fun loggedIn() {
        securePrefs.edit()
            .putString("access_token", "e2e-token").putString("refresh_token", "refresh")
            .putString("oauth_client_id", "CID").putString("oauth_client_secret", "SECRET")
            .commit()
    }

    protected fun language(code: String) = runBlocking { preferences.setLanguage(code) }

    protected fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    protected fun waitForText(text: String, substring: Boolean = false, timeoutMs: Long = 15_000) {
        compose.waitUntil(timeoutMs) {
            compose.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Appuie sur une touche de la télécommande (constantes de [android.view.KeyEvent]). */
    protected fun press(keyCode: Int) {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(keyCode)
        compose.waitForIdle()
    }
}
