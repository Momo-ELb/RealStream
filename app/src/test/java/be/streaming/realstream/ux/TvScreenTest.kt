package be.streaming.realstream.ux

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import be.streaming.realstream.core.designsystem.theme.RealStreamTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment

/**
 * Base des tests UX : l'écran est rendu comme sur un téléviseur 1080p (960 × 540 dp) dans la langue [language], et on
 * le pilote à la télécommande. L'application Hilt est remplacée : chaque test fournit ses ViewModels.
 */
abstract class TvScreenTest(protected val language: String) {

    @get:Rule(order = 0)
    val television = object : ExternalResource() {
        override fun before() {
            RuntimeEnvironment.setQualifiers("$language-w960dp-h540dp-land-television-xhdpi")
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    protected fun show(content: @Composable () -> Unit) = compose.setContent { RealStreamTheme { content() } }

    protected fun string(id: Int, vararg args: Any): String =
        ApplicationProvider.getApplicationContext<Application>().getString(id, *args)

    /** Appuie sur [key] ; la touche va à la fenêtre du dessus, donc au dialogue s'il y en a un. */
    protected fun press(key: Key) {
        compose.onAllNodes(isRoot()).onLast().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    /** Appuie sur [key] jusqu'à ce que [text] ait le focus ; renvoie le nombre d'appuis. */
    protected fun pressUntilFocused(key: Key, text: String): Int {
        var presses = 0
        while (compose.onAllNodes(hasText(text) and isFocused()).fetchSemanticsNodes().isEmpty()) {
            press(key)
            check(++presses < 100) { "« $text » n'est jamais atteint à la télécommande" }
        }
        return presses
    }

    /** Règles communes à tous les écrans ; [screen] sert au message d'erreur. */
    protected fun assertUsable(screen: String) {
        val problems = clickables().mapNotNull { node ->
            val height = node.size.height / node.layoutInfo.density.density
            val width = node.size.width / node.layoutInfo.density.density
            when {
                node.label().none { it.isLetter() } -> "« ${node.label()} » cliquable sans vrai nom pour TalkBack, $width × $height dp"
                height < MIN_TARGET_DP || width < MIN_TARGET_DP -> "« ${node.label()} » trop petit : $width × $height dp"
                else -> null
            }
        } + texts().mapNotNull { node ->
            val layout = node.textLayout() ?: return@mapNotNull null
            when {
                layout.didOverflowHeight -> "« ${node.label()} » coupé en hauteur"
                node.size.height == 0 -> "« ${node.label()} » écrasé : hauteur nulle"
                else -> null
            }
        }
        assertTrue("$screen [$language] :\n${problems.joinToString("\n")}", problems.isEmpty())
    }

    protected fun SemanticsNode.isFocused(): Boolean = config.getOrNull(SemanticsProperties.Focused) == true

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

    companion object {
        /** WCAG 2.2 AA (2.5.8). Les 48 dp de Material visent le doigt ; un téléviseur se pilote à la télécommande. */
        const val MIN_TARGET_DP = 24

        /** Les 8 langues de l'app. */
        val LANGUAGES = listOf("fr", "en", "nl", "es", "it", "tr", "ru", "ar")
    }
}
