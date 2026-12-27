package be.streaming.realstream.e2e

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import be.streaming.realstream.MainActivity
import be.streaming.realstream.core.designsystem.device.isTelevision
import be.streaming.realstream.core.domain.model.SubtitleStyle
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import dagger.hilt.android.testing.HiltAndroidRule
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import javax.inject.Inject
import kotlin.time.Duration

/**
 * Base des parcours de bout en bout : la vraie app (Hilt, Room, DataStore, Compose TV), un faux Real-Debrid
 * ([FakeRealDebrid]) et un faux TMDB ([FakeTmdb]) locaux, remis à zéro avant chaque test. Rien ne sort de l'appareil.
 *
 * @param onTelevision vrai pour un parcours à la télécommande, faux pour un parcours au doigt : il est ignoré sur l'autre appareil
 */
abstract class E2ETest(private val onTelevision: Boolean) {

    @get:Rule(order = 0) val rightDevice = object : ExternalResource() {
        override fun before() = assumeTrue("Parcours d'un autre appareil", context.isTelevision() == onTelevision)
    }
    @get:Rule(order = 1) val hiltRule = HiltAndroidRule(this)
    /** Au clavier, comme une télécommande : en mode tactile, un bouton ne prend pas le focus. */
    @get:Rule(order = 2) val compose = createEmptyComposeRule(
        ComposeUiTestConfig(inputMode = if (onTelevision) InputMode.Keyboard else InputMode.Touch, testTimeout = Duration.INFINITE)
    )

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
        runBlocking {
            preferences.setSubtitleLanguage(null)
            preferences.setSubtitleStyle(SubtitleStyle())
        }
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

    /** Interroge l'écran affiché ; null s'il n'y en a pas. */
    protected fun <T> onActivity(read: (Activity) -> T): T? {
        var result: T? = null
        scenario?.onActivity { result = read(it) }
        return result
    }

    /** Élément écrit [name] ou, si c'est une image, lu ainsi par TalkBack. */
    protected fun named(name: String, substring: Boolean = false): SemanticsMatcher =
        hasText(name, substring) or hasContentDescription(name, substring)

    protected fun isShown(name: String, substring: Boolean = false): Boolean =
        compose.onAllNodes(named(name, substring)).fetchSemanticsNodes().isNotEmpty()

    protected fun waitFor(name: String, substring: Boolean = false, timeoutMs: Long = 15_000) =
        compose.waitUntil("« $name » ne s'affiche pas", timeoutMs) { isShown(name, substring) }

    protected fun waitUntilFocused(name: String, timeoutMs: Long = 5_000) = compose.waitUntil("« $name » n'a pas le focus", timeoutMs) {
        compose.onAllNodes(named(name) and isFocused()).fetchSemanticsNodes().isNotEmpty()
    }

    /** Choisit [name] ; s'il y en a plusieurs, le dernier est celui du dessus (un dialogue, par exemple). */
    protected fun choose(name: String) = compose.onAllNodes(named(name) and hasClickAction()).onLast().performClick()

    /** Appuie sur une touche de la télécommande (constantes de [android.view.KeyEvent]). */
    protected fun press(keyCode: Int) {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(keyCode)
        compose.waitForIdle()
    }

    /** Appuie sur [keyCode] jusqu'à ce que [name] ait le focus. */
    protected fun pressUntilFocused(keyCode: Int, name: String) {
        var presses = 0
        while (compose.onAllNodes(named(name) and isFocused()).fetchSemanticsNodes().isEmpty()) {
            check(presses++ < 100) { "« $name » n'est jamais atteint à la télécommande" }
            press(keyCode)
        }
    }

    /** Garde OK enfoncé : comme pour une vraie télécommande, le système répète la touche. L'horloge de Compose est celle du test. */
    protected fun holdOk() {
        val downAt = SystemClock.uptimeMillis()
        fun send(action: Int) = InstrumentationRegistry.getInstrumentation().uiAutomation
            .injectInputEvent(KeyEvent(downAt, SystemClock.uptimeMillis(), action, KeyEvent.KEYCODE_DPAD_CENTER, 0), true)
        send(KeyEvent.ACTION_DOWN)
        repeat(10) {
            SystemClock.sleep(100)
            compose.mainClock.advanceTimeBy(100)
        }
        send(KeyEvent.ACTION_UP)
        compose.waitForIdle()
    }
}
