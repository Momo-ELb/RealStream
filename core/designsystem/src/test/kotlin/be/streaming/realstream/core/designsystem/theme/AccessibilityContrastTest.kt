package be.streaming.realstream.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/** Couleurs et tailles du thème : ce qui est écrit se lit à trois mètres, avec les contrastes de WCAG 2.1 AA. */
class AccessibilityContrastTest {

    @Test
    fun `text is readable on every background`() {
        val texts = mapOf("White" to Color.White, "Chalk" to Chalk, "Mist" to Mist, "Apricot" to Apricot)
        val backgrounds = mapOf("Night" to Night, "Panel" to Panel, "Slate" to Slate, "SlateLight" to SlateLight)
        texts.forEach { (textName, text) ->
            backgrounds.forEach { (backgroundName, background) -> assertContrast("$textName sur $backgroundName", text, background, 4.5) }
        }
    }

    /** Ce qui a le focus devient blanc : son texte passe en foncé. */
    @Test
    fun `what has focus is as readable as the rest`() = assertContrast("Night sur White", Night, Color.White, 4.5)

    @Test
    fun `the name of the app is readable`() = assertContrast("BrightBlue sur Night", BrightBlue, Night, 4.5)

    /** Progression et onglet actif : des formes, pas du texte. L'onglet qui a le focus est blanc. */
    @Test
    fun `progress and selected tab stand out`() {
        assertContrast("Blue sur Night", Blue, Night, 3.0)
        assertContrast("Blue sur White", Blue, Color.White, 3.0)
    }

    @Test
    fun `no text is smaller than 16 sp`() {
        listOf(realStreamTypography(tight = true), realStreamTypography(tight = false)).forEach { typography ->
            listOf(
                typography.displayLarge, typography.displayMedium, typography.displaySmall,
                typography.headlineLarge, typography.headlineMedium, typography.headlineSmall,
                typography.titleLarge, typography.titleMedium, typography.titleSmall,
                typography.bodyLarge, typography.bodyMedium, typography.bodySmall,
                typography.labelLarge, typography.labelMedium, typography.labelSmall
            ).forEach { assertTrue("${it.fontSize}", it.fontSize.value >= 16f) }
        }
    }

    private fun assertContrast(name: String, first: Color, second: Color, atLeast: Double) {
        val (darker, lighter) = listOf(luminance(first), luminance(second)).sorted()
        val ratio = (lighter + 0.05) / (darker + 0.05)
        assertTrue("$name : contraste de $ratio, il en faut $atLeast", ratio >= atLeast)
    }

    private fun luminance(color: Color): Double =
        0.2126 * linear(color.red.toDouble()) + 0.7152 * linear(color.green.toDouble()) + 0.0722 * linear(color.blue.toDouble())

    private fun linear(channel: Double): Double = if (channel <= 0.03928) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
}
