package be.streaming.realstream.ux

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollTo
import be.streaming.realstream.core.domain.fake.appUpdate
import be.streaming.realstream.feature.torrents.LibraryScreen
import be.streaming.realstream.feature.torrents.SettingsScreen
import be.streaming.realstream.feature.torrents.UpdateScreen
import be.streaming.realstream.feature.torrents.touch.LibraryBar
import be.streaming.realstream.feature.torrents.touch.LibraryPage
import be.streaming.realstream.feature.torrents.touch.TouchLibraryScreen
import be.streaming.realstream.navigation.LoginScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import java.io.File
import java.net.UnknownHostException
import be.streaming.realstream.feature.torrents.R as TorrentsR

/** TEMPORAIRE : images des écrans, à regarder avant de finir. */
@RunWith(ParameterizedRobolectricTestRunner::class)
internal class CapturesTest(language: String, device: Device) : ScreenTest(language, device) {

    private fun capture(name: String) {
        repeat(2) {
            compose.waitForIdle()
            Thread.sleep(150)
            compose.mainClock.advanceTimeBy(600)
        }
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        val scale = if (device == Device.TELEVISION) 2f / 3 else if (device == Device.PHONE) 0.7f else 0.75f
        val folder = File("build/captures").apply { mkdirs() }
        File(folder, "${device.name.lowercase()}-$language-$name.jpg").outputStream().use {
            Bitmap.createScaledBitmap(bitmap, (view.width * scale).toInt(), (view.height * scale).toInt(), true).compress(Bitmap.CompressFormat.JPEG, 82, it)
        }
    }

    private fun news() = string(TorrentsR.string.changelog_content).substringAfter("\n").substringBefore("\nv1.").trim()

    @Test
    fun update() {
        val app = SampleApp(update = appUpdate("1.4.1", news()))
        val viewModel = app.update()
        show { UpdateScreen({}, viewModel) }
        var index = 0
        goThroughUpdate(app, viewModel) { capture("maj-${index++}") }
    }

    @Test
    fun upToDate() {
        val viewModel = SampleApp().update()
        show { UpdateScreen({}, viewModel) }
        capture("a-jour")
    }

    @Test
    fun checkFailed() {
        val viewModel = SampleApp().apply { updates.latest = Result.failure(UnknownHostException()) }.update()
        show { UpdateScreen({}, viewModel) }
        capture("recherche-ratee")
    }

    private fun library(app: SampleApp) {
        val viewModel = app.library()
        show {
            if (device == Device.TELEVISION) LibraryScreen({}, { _, _, _ -> }, {}, {}, {}, viewModel)
            else Column {
                Box(Modifier.weight(1f)) { TouchLibraryScreen(LibraryPage.HOME, {}, {}, { _, _, _ -> }, {}, {}, viewModel) }
                if (device == Device.PHONE) LibraryBar(LibraryPage.HOME, {})
            }
        }
    }

    @Test
    fun home() {
        library(SampleApp())
        waitFor(Sample.STRANGELOVE)
        capture("accueil")
    }

    @Test
    fun emptyHome() {
        library(SampleApp(emptyList(), history = emptyList()))
        waitFor(string(TorrentsR.string.library_empty))
        capture("accueil-vide")
    }

    @Test
    fun login() {
        val viewModel = SampleApp().login()
        show { LoginScreen({}, {}, viewModel) }
        capture("connexion")
    }

    @Test
    fun settings() {
        val viewModel = SampleApp(update = appUpdate("1.4.1")).settings()
        show { SettingsScreen({}, {}, {}, viewModel) }
        waitFor("mohamed")
        if (device == Device.TELEVISION) {
            compose.onAllNodes(named(string(TorrentsR.string.settings_section_about)) and hasClickAction()).onLast().let { node ->
                node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action?.let { compose.runOnUiThread { it() } }
            }
        } else {
            compose.onAllNodes(named(string(TorrentsR.string.update_label)) and hasClickAction()).onLast().performScrollTo()
        }
        capture("parametres")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}, {1}")
        fun screens(): List<Array<Any>> = listOf("fr", "ru", "ar", "it").flatMap { l -> Device.entries.map { arrayOf<Any>(l, it) } }
            .filter { (l, d) -> d == Device.TELEVISION || d == Device.PHONE || l == "fr" || l == "ru" }
    }
}
