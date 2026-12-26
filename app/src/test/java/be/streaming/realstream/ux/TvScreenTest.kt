package be.streaming.realstream.ux

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.KeyInjectionScope
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import be.streaming.realstream.core.designsystem.theme.RealStreamTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.util.Locale

/**
 * Base des tests UX : l'écran est rendu comme sur un téléviseur 1080p (960 × 540 dp) dans la langue [language], et on
 * le pilote à la télécommande. L'application Hilt est remplacée : chaque test fournit ses ViewModels.
 *
 * `NATIVE` : les textes sont mesurés avec leur vraie police. Sans cela, chaque lettre fait un pixel de large et rien n'est
 * jamais coupé.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class TvScreenTest(protected val language: String) {

    @get:Rule(order = 0)
    val television = object : ExternalResource() {
        override fun before() {
            RuntimeEnvironment.setQualifiers("$language-w960dp-h540dp-land-television-xhdpi")
            // Le téléviseur, lui, est en anglais : un nombre écrit dans sa langue plutôt que dans celle de l'app se verrait
            Locale.setDefault(Locale.ENGLISH)
        }
    }

    /** Un téléviseur n'a pas d'écran tactile : en mode tactile, le réglage par défaut, un bouton ne prend pas le focus. */
    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>(ComposeUiTestConfig(inputMode = InputMode.Keyboard))

    /** Flèche qui va dans le sens de la lecture : vers la droite, sauf en arabe. */
    protected val forward = if (language == "ar") Key.DirectionLeft else Key.DirectionRight
    protected val backward = if (language == "ar") Key.DirectionRight else Key.DirectionLeft

    protected fun show(content: @Composable () -> Unit) = compose.setContent {
        RealStreamTheme { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() } }
    }

    protected fun string(id: Int, vararg args: Any): String =
        ApplicationProvider.getApplicationContext<Application>().getString(id, *args)

    /** « 1:14:20 », avec les chiffres de la langue. */
    protected fun positionText(hours: Int, minutes: Int, seconds: Int): String =
        "%d:%02d:%02d".format(Locale.forLanguageTag(language), hours, minutes, seconds)

    /** Élément écrit [name] ou, si c'est une image, lu ainsi par TalkBack. */
    protected fun named(name: String): SemanticsMatcher = hasText(name) or hasContentDescription(name)

    protected fun isShown(name: String): Boolean = compose.onAllNodes(named(name)).fetchSemanticsNodes().isNotEmpty()

    /** Les listes sont préparées hors du fil de l'écran : on attend que [name] s'affiche. */
    protected fun waitFor(name: String) = compose.waitUntil("« $name » ne s'affiche pas", WAIT_MS) { isShown(name) }

    /** Appuie sur [key] ; la touche va à la fenêtre du dessus, donc au panneau s'il y en a un. */
    protected fun press(key: Key, times: Int = 1) = repeat(times) { sendKeys { pressKey(key) } }

    /** Maintient OK : le menu d'une carte. */
    protected fun holdOk() = sendKeys {
        keyDown(Key.DirectionCenter)
        advanceEventTime(HOLD_MS)
        keyUp(Key.DirectionCenter)
    }

    private fun sendKeys(keys: KeyInjectionScope.() -> Unit) {
        compose.onAllNodes(isRoot()).onLast().performKeyInput(keys)
        compose.waitForIdle()
    }

    /** Touche Retour ; elle ferme d'abord le panneau ouvert. */
    protected fun back() {
        compose.runOnUiThread {
            val panel = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }
            if (panel != null) panel.onBackPressed() else compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()
    }

    protected fun assertFocused(name: String, message: String = "") {
        compose.waitForIdle()
        val focused = compose.onAllNodes(isFocused()).fetchSemanticsNodes()
        assertTrue("$message Le focus est sur ${focused.map { it.label() }}, pas sur « $name »", focused.any { named(name).matches(it) })
    }

    /** Appuie sur [key] jusqu'à ce que [name] ait le focus ; renvoie le nombre d'appuis. */
    protected fun pressUntilFocused(key: Key, name: String): Int = pressUntil(key, "« $name » n'est jamais atteint à la télécommande") {
        compose.onAllNodes(named(name) and isFocused()).fetchSemanticsNodes().isNotEmpty()
    }

    protected fun pressUntil(key: Key, failure: String, condition: () -> Boolean): Int {
        var presses = 0
        while (!condition()) {
            press(key)
            check(++presses < 100) { failure }
        }
        return presses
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
                height < MIN_TARGET_DP || width < MIN_TARGET_DP -> "« ${node.label()} » trop petit : $width × $height dp"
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
        assertTrue("$screen [$language] :\n${problems.joinToString("\n")}", problems.isEmpty())
    }

    /**
     * L'élément qui a le focus est dessiné sur fond blanc. Le lire dans l'image, et pas seulement dans l'arbre d'accessibilité :
     * un menu s'est déjà ouvert sans montrer sur quelle ligne on était.
     */
    protected fun assertHighlighted(name: String) {
        val node = compose.onNode(named(name) and isFocused()).fetchSemanticsNode()
        val view = (node.root as ViewRootForTest).view
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(image)) }
        // Au bout de la ligne, il n'y a que le fond
        val x = node.boundsInRoot.run { if (language == "ar") left + LINE_END_PX else right - LINE_END_PX }
        val color = image.getPixel(x.toInt(), node.boundsInRoot.center.y.toInt())
        assertEquals("« $name » a le focus, mais rien ne le montre", Color.WHITE, color)
    }

    private fun clickables(): List<SemanticsNode> = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()

    private fun texts(): List<SemanticsNode> =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes()

    private fun SemanticsNode.label(): String =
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
        /** WCAG 2.2 AA (2.5.8). Les 48 dp de Material visent le doigt ; un téléviseur se pilote à la télécommande. */
        const val MIN_TARGET_DP = 24

        private const val WAIT_MS = 10_000L
        private const val HOLD_MS = 800L
        private const val LINE_END_PX = 30f

        /** Les 8 langues de l'app. */
        val LANGUAGES = listOf("fr", "en", "nl", "es", "it", "tr", "ru", "ar")
    }
}
