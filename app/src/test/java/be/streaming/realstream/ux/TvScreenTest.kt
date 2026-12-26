package be.streaming.realstream.ux

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.KeyInjectionScope
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** Base des tests sur un téléviseur 1080p, qu'on pilote à la télécommande. */
abstract class TvScreenTest(language: String) : ScreenTest(language, Device.TELEVISION) {

    /** Flèche qui va dans le sens de la lecture : vers la droite, sauf en arabe. */
    protected val forward = if (language == "ar") Key.DirectionLeft else Key.DirectionRight
    protected val backward = if (language == "ar") Key.DirectionRight else Key.DirectionLeft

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

    private companion object {
        const val HOLD_MS = 800L
        const val LINE_END_PX = 30f
    }
}
