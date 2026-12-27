package be.streaming.realstream.ux

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.SurfaceView
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.view.allViews
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import be.streaming.realstream.core.designsystem.theme.RealStreamTheme
import be.streaming.realstream.core.domain.model.UpdateFailure
import be.streaming.realstream.core.domain.model.UpdateStep
import be.streaming.realstream.feature.torrents.UpdateViewModel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.text.NumberFormat
import java.util.Locale
import be.streaming.realstream.feature.player.R as PlayerR

/**
 * Appareil sur lequel un écran est rendu.
 *
 * @property minTargetDp taille minimale de ce qu'on choisit : 24 dp suffisent à une télécommande (WCAG 2.2 AA, 2.5.8), un doigt en
 *   demande 48 (Material)
 */
enum class Device(internal val qualifiers: String, internal val minTargetDp: Int) {
    TELEVISION("w960dp-h540dp-land-television-xhdpi", minTargetDp = 24),
    PHONE("sw360dp-w360dp-h740dp-port-xhdpi", minTargetDp = 48),
    TABLET("sw800dp-w800dp-h1280dp-port-mdpi", minTargetDp = 48),
    WIDE_TABLET("sw800dp-w1280dp-h800dp-land-mdpi", minTargetDp = 48)
}

/**
 * Base des tests UX : l'écran est rendu comme sur [device], dans la langue [language]. L'application Hilt est remplacée : chaque
 * test fournit ses ViewModels.
 *
 * `NATIVE` : les textes sont mesurés avec leur vraie police. Sans cela, chaque lettre fait un pixel de large et rien n'est
 * jamais coupé.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class ScreenTest(protected val language: String, protected val device: Device) {

    @get:Rule(order = 0)
    val simulatedDevice = object : ExternalResource() {
        override fun before() {
            RuntimeEnvironment.setQualifiers("$language-${device.qualifiers}")
            // L'appareil, lui, est en anglais : un nombre écrit dans sa langue plutôt que dans celle de l'app se verrait
            Locale.setDefault(Locale.ENGLISH)
        }
    }

    /** Un téléviseur n'a pas d'écran tactile : en mode tactile, un bouton ne prend pas le focus. */
    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>(
        ComposeUiTestConfig(inputMode = if (device == Device.TELEVISION) InputMode.Keyboard else InputMode.Touch)
    )

    protected fun show(content: @Composable () -> Unit) = compose.setContent {
        RealStreamTheme { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() } }
    }

    protected fun string(id: Int, vararg args: Any): String =
        ApplicationProvider.getApplicationContext<Application>().getString(id, *args)

    /** « 1:14:20 », avec les chiffres de la langue. */
    protected fun positionText(hours: Int, minutes: Int, seconds: Int): String =
        "%d:%02d:%02d".format(Locale.forLanguageTag(language), hours, minutes, seconds)

    /** « 30:00 », avec les chiffres de la langue. */
    protected fun positionText(minutes: Int, seconds: Int): String = "%d:%02d".format(Locale.forLanguageTag(language), minutes, seconds)

    /** Ce qui ouvre le choix de la vitesse : « Vitesse, 1,25× ». */
    protected fun speedButton(speed: Double): String = "${string(PlayerR.string.player_speed)}, ${speedText(speed)}"

    protected fun speedText(speed: Double): String = NumberFormat.getInstance(Locale.forLanguageTag(language)).format(speed) + "×"

    /** Élément écrit [name] ou, si c'est une image, lu ainsi par TalkBack. */
    protected fun named(name: String): SemanticsMatcher = hasText(name) or hasContentDescription(name)

    protected fun isShown(name: String): Boolean = compose.onAllNodes(named(name)).fetchSemanticsNodes().isNotEmpty()

    /** Les listes sont préparées hors du fil de l'écran : on attend que [name] s'affiche. */
    protected fun waitFor(name: String) = compose.waitUntil("« $name » ne s'affiche pas", WAIT_MS) { isShown(name) }

    /** Attend [condition], qui ne se voit pas à l'écran, en le laissant avancer : un ViewModel ne reçoit ce qu'il a chargé qu'à ce moment-là. */
    protected fun waitForState(message: String, condition: () -> Boolean) = compose.waitUntil(message, WAIT_MS) {
        compose.waitForIdle()
        condition()
    }

    /** Retour ; il ferme d'abord le panneau ouvert. */
    protected fun back() {
        compose.runOnUiThread {
            val panel = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }
            if (panel != null) panel.onBackPressed() else compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()
    }

    /**
     * Les couleurs des quatre coins de l'écran quand la vidéo n'y va pas : celles des bandes d'un film plus large que l'écran. La vidéo
     * est retirée le temps de les lire, car rien ne la lit ici.
     */
    protected fun colorsAroundTheVideo(): Set<String> {
        compose.waitForIdle()
        val screen = compose.activity.window.decorView
        val image = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread {
            val video = screen.allViews.first { it is SurfaceView }.parent as View
            video.visibility = View.INVISIBLE
            screen.draw(Canvas(image))
            video.visibility = View.VISIBLE
        }
        val corners = listOf(4, image.width - 5).flatMap { x -> listOf(4, image.height - 5).map { y -> image.getPixel(x, y) } }
        return corners.map { "#%08X".format(Locale.ROOT, it) }.toSet()
    }

    /** Un autre écran, celui des réglages d'Android par exemple, passe devant l'app, puis elle revient. */
    protected fun comeBackToTheApp() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED).moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }

    /** Passe par toutes les étapes d'une mise à jour, et appelle [check] à chacune. */
    internal fun goThroughUpdate(app: SampleApp, viewModel: UpdateViewModel, check: (screen: String) -> Unit) {
        check("Mise à jour proposée")
        compose.runOnUiThread {
            app.updates.isAllowed = false
            viewModel.start()
        }
        check("Mise à jour, autorisation demandée")
        compose.runOnUiThread {
            app.updates.isAllowed = true
            viewModel.start()
        }
        val steps = mapOf(
            "téléchargement" to UpdateStep.Downloading(received = 7_400_000),
            "installation" to UpdateStep.Installing,
            "question d'Android" to UpdateStep.Confirming {}
        ) + UpdateFailure.entries.associate { "échec $it" to UpdateStep.Failed(it) }
        for ((name, step) in steps) {
            compose.runOnUiThread { app.updates.advance(step) }
            check("Mise à jour, $name")
        }
    }

    /**
     * Règles communes à tous les écrans : ce qu'on peut choisir a un nom et une taille, et aucun texte de l'app n'est coupé.
     *
     * @param screen pour le message d'erreur
     * @param names textes venus des fichiers ou de TMDB : trop longs, ils peuvent finir par « … »
     */
    protected fun assertUsable(screen: String, names: Collection<String> = emptyList()) {
        compose.waitForIdle()
        val problems = clickables().mapNotNull { node ->
            val height = node.size.height / node.layoutInfo.density.density
            val width = node.size.width / node.layoutInfo.density.density
            when {
                node.label().none { it.isLetter() } -> "« ${node.label()} » cliquable sans vrai nom pour TalkBack, $width × $height dp"
                height < device.minTargetDp || width < device.minTargetDp -> "« ${node.label()} » trop petit : $width × $height dp"
                else -> null
            }
        } + texts().filter { it.label().isNotBlank() }.mapNotNull { node ->
            val layout = node.textLayout() ?: return@mapNotNull null
            val isCut = layout.didOverflowHeight || layout.isLineEllipsized(layout.lineCount - 1)
            when {
                node.size.height == 0 || node.size.width == 0 -> "« ${node.label()} » écrasé : il n'a plus de place"
                names.any { it in node.label() } -> null
                isCut -> "« ${node.label()} » coupé"
                layout.breaksAWord() -> "« ${node.label()} » : un mot est trop long pour sa ligne"
                else -> null
            }
        }
        assertTrue("$screen [$language, $device] :\n${problems.joinToString("\n")}", problems.isEmpty())
    }

    private fun clickables(): List<SemanticsNode> = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()

    private fun texts(): List<SemanticsNode> =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes()

    protected fun SemanticsNode.label(): String =
        (config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            listOfNotNull(config.getOrNull(SemanticsProperties.EditableText)?.text)).joinToString(" ")

    private fun SemanticsNode.textLayout(): TextLayoutResult? {
        val results = mutableListOf<TextLayoutResult>()
        config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.firstOrNull()
    }

    /** Un mot plus long que sa ligne est coupé n'importe où. */
    private fun TextLayoutResult.breaksAWord(): Boolean {
        val text = layoutInput.text
        return (0 until lineCount - 1).map { getLineEnd(it) }
            .any { it in 1 until text.length && text[it - 1].isLetterOrDigit() && text[it].isLetterOrDigit() }
    }

    companion object {
        const val WAIT_MS = 10_000L

        /** Les 8 langues de l'app. */
        val LANGUAGES = listOf("fr", "en", "nl", "es", "it", "tr", "ru", "ar")
    }
}
