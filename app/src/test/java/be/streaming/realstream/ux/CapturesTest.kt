package be.streaming.realstream.ux

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.ui.input.key.Key
import androidx.test.core.app.ApplicationProvider
import be.streaming.realstream.feature.player.PlayerScreen
import be.streaming.realstream.feature.torrents.DetailScreen
import be.streaming.realstream.feature.torrents.LibraryScreen
import be.streaming.realstream.feature.torrents.SettingsScreen
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.SuccessResult
import androidx.compose.ui.test.performScrollTo
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.shadows.ShadowDialog
import java.io.File
import kotlin.math.abs
import be.streaming.realstream.feature.player.R as PlayerR
import be.streaming.realstream.feature.torrents.R as TorrentsR

@OptIn(DelicateCoilApi::class)
internal object Photos {
    fun install() {
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components {
                add(Interceptor { chain ->
                    SuccessResult(picture(chain.request.data.toString()).asImage(), chain.request, DataSource.MEMORY) as ImageResult
                })
            }.build()
        )
    }

    private fun picture(url: String): Bitmap {
        val wide = "/large" in url
        val (w, h) = if (wide) 1280 to 720 else 342 to 513
        val hue = (abs(url.substringAfterLast('/').hashCode()) % 360).toFloat()
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), Color.HSVToColor(floatArrayOf(hue, 0.55f, 0.75f)), Color.HSVToColor(floatArrayOf((hue + 50) % 360, 0.45f, 0.98f)), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        paint.color = Color.argb(235, 255, 244, 214)
        canvas.drawCircle(w * 0.66f, h * 0.36f, h * 0.11f, paint)
        listOf(0.62f to 0.42f, 0.74f to 0.3f, 0.86f to 0.18f).forEachIndexed { i, (top, value) ->
            paint.color = Color.HSVToColor(floatArrayOf((hue + 200) % 360, 0.5f, value))
            canvas.drawPath(Path().apply {
                moveTo(0f, h.toFloat()); lineTo(0f, h * top)
                quadTo(w * (0.25f + i * 0.1f), h * (top - 0.18f), w * 0.5f, h * (top + 0.02f))
                quadTo(w * 0.8f, h * (top + 0.14f), w.toFloat(), h * (top - 0.08f)); lineTo(w.toFloat(), h.toFloat()); close()
            }, paint)
        }
        return bitmap
    }


    fun take(test: ScreenTest, compose: androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, out androidx.activity.ComponentActivity>, name: String) {
        repeat(3) {
            compose.waitForIdle()
            Thread.sleep(200)
            compose.mainClock.advanceTimeBy(600)
        }
        compose.waitForIdle()
        val screen = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(70, 95, 80))
        compose.runOnUiThread {
            val canvas = Canvas(bitmap)
            screen.draw(canvas)
            ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView?.draw(canvas)
        }
        val folder = File("build/captures").apply { mkdirs() }
        val scale = 1000f / maxOf(bitmap.width, bitmap.height)
        File(folder, "$name.jpg").outputStream().use {
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true).compress(Bitmap.CompressFormat.JPEG, 82, it)
        }
    }
}

/** TEMPORAIRE : images des écrans, à regarder avant de finir. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class CapturesTvTest(language: String) : TvScreenTest(language) {
    @Before fun photos() = Photos.install()
    private fun capture(name: String) = Photos.take(this, compose, "tv-$language-$name")
    private val filter get() = string(TorrentsR.string.filter)

    @Test
    fun filtres() {
        val viewModel = SampleApp(Sample.more, favorites = listOf(Sample.dune), images = true).library()
        show { LibraryScreen({}, { _, _, _ -> }, {}, {}, null, viewModel) }
        waitFor(Sample.DUNE)
        pressUntilFocused(Key.DirectionUp, string(TorrentsR.string.tab_home))
        press(forward)
        press(Key.DirectionDown)
        capture("01-films")
        press(Key.DirectionUp)
        pressUntilFocused(forward, filter)
        capture("02-filtrer")
        press(Key.DirectionCenter)
        waitFor("Comédie")
        capture("03-panneau")
        pressUntilFocused(Key.DirectionDown, "Science-Fiction")
        press(Key.DirectionCenter)
        press(Key.DirectionDown)
        capture("04-un-genre")
        press(Key.DirectionUp)
        pressUntilFocused(forward, "$filter, Science-Fiction")
        press(Key.DirectionCenter)
        press(Key.DirectionCenter)
        back()
        capture("05-deux-filtres")
        pressUntilFocused(Key.DirectionUp, string(TorrentsR.string.tab_movies))
        press(forward)
        press(Key.DirectionDown)
        press(Key.DirectionUp)
        pressUntilFocused(forward, filter)
        press(Key.DirectionCenter)
        press(Key.DirectionCenter)
        back()
        capture("06-series")
    }

    @Test
    fun suppression() {
        val app = SampleApp(Sample.more, images = true).apply { torrents.undeletable += Sample.dune.id }
        val viewModel = app.library()
        show { LibraryScreen({}, { _, _, _ -> }, {}, {}, null, viewModel) }
        waitFor(Sample.DUNE)
        press(Key.DirectionDown)
        holdOk()
        pressUntilFocused(Key.DirectionDown, string(TorrentsR.string.delete))
        capture("07-menu")
        press(Key.DirectionCenter)
        capture("08-question")
        press(forward)
        press(Key.DirectionCenter)
        capture("09-impossible")
        app.torrents.beforeDeleting = { kotlinx.coroutines.awaitCancellation() }
        press(forward)
        press(Key.DirectionCenter)
        capture("10-en-cours")
    }

    @Test
    fun serie() {
        val viewModel = SampleApp(images = true).detail()
        show { DetailScreen(Sample.seasonOne.id, { _, _, _ -> }, {}, viewModel) }
        waitFor(Sample.FOUNDATION)
        press(Key.DirectionUp)
        pressUntilFocused(forward, string(TorrentsR.string.options))
        press(Key.DirectionCenter)
        capture("11-menu-serie")
    }

    @Test
    fun generique() {
        val history = listOf(Sample.started("lien-dune", Sample.dune, positionMs = 10_000L, minutes = 1, at = 1))
        val viewModel = SampleApp(history = history, video = Sample.videoWithIntro).player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = {}, viewModel = viewModel) }
        waitFor(string(PlayerR.string.player_skip_intro))
        press(Key.DirectionDown)
        capture("12-commandes")
        back()
        capture("13-generique")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = listOf(arrayOf("fr"), arrayOf("ar"), arrayOf("ru"))
    }
}

/** TEMPORAIRE : pareil, au doigt. */
@RunWith(ParameterizedRobolectricTestRunner::class)
internal class CapturesTouchTest(language: String, device: Device) : TouchScreenTest(language, device) {
    @Before fun photos() = Photos.install()
    private fun capture(name: String) = Photos.take(this, compose, "${device.name.lowercase()}-$language-$name")

    @Test
    fun filtres() {
        val library = TouchLibrary(SampleApp(Sample.more, images = true))
        waitFor(Sample.STRANGELOVE)
        compose.runOnUiThread { library.page = be.streaming.realstream.feature.torrents.touch.LibraryPage.MOVIES }
        capture("01-films")
        tap(string(TorrentsR.string.filter_genre))
        waitFor("Comédie")
        capture("02-genres")
        tap("Science-Fiction")
        tap(string(TorrentsR.string.filter_unseen_movies))
        capture("03-deux-filtres")
        compose.runOnUiThread { library.page = be.streaming.realstream.feature.torrents.touch.LibraryPage.SHOWS }
        tap(string(TorrentsR.string.filter_genre))
        waitFor("Science-Fiction & Fantastique")
        tap("Science-Fiction & Fantastique")
        tap(string(TorrentsR.string.filter_unseen_shows))
        capture("04-plus-rien")
    }

    @Test
    fun suppression() {
        val app = SampleApp(images = true).apply { torrents.undeletable += Sample.strangelove.id }
        val viewModel = app.detail()
        show { DetailScreen(Sample.strangelove.id, { _, _, _ -> }, {}, viewModel) }
        waitFor(Sample.STRANGELOVE)
        tap(string(TorrentsR.string.options))
        capture("05-menu")
        button(string(TorrentsR.string.delete)).performScrollTo()
        tap(string(TorrentsR.string.delete))
        capture("06-question")
        tap(string(TorrentsR.string.delete_confirm))
        capture("07-impossible")
    }

    @Test
    fun generique() {
        val history = listOf(Sample.started("lien-dune", Sample.dune, positionMs = 10_000L, minutes = 1, at = 1))
        val viewModel = SampleApp(history = history, video = Sample.videoWithIntro).player()
        show { PlayerScreen("lien-dune", Sample.DUNE, Sample.dune.id, onBack = {}, viewModel = viewModel) }
        waitFor(string(PlayerR.string.player_skip_intro))
        tap(string(PlayerR.string.player_pause))
        capture("08-commandes")
        tap(Sample.DUNE)
        compose.mainClock.advanceTimeBy(1_000)
        capture("09-generique")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}, {1}")
        fun screens(): List<Array<Any>> = listOf(
            arrayOf("fr", Device.PHONE), arrayOf("ar", Device.PHONE), arrayOf("ru", Device.PHONE), arrayOf("fr", Device.TABLET), arrayOf("fr", Device.WIDE_TABLET)
        )
    }
}
