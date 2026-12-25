package be.streaming.realstream.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Vérifie que les couleurs du Design System respectent les ratios de contraste WCAG 2.1 AA
 * pour le texte et les éléments visuels critiques. Empêche toute régression accessibilité
 * lors d'un changement de palette.
 */
class AccessibilityContrastTest {

    @Test
    fun `OnSurface contrast on Background meets WCAG AA (4_5)`() {
        val ratio = contrastRatio(OnSurface, Background)
        assertTrue("OnSurface/Background contrast = $ratio, must be >= 4.5", ratio >= 4.5)
    }

    @Test
    fun `OnSurfaceVariant contrast on Background meets WCAG AA (4_5)`() {
        val ratio = contrastRatio(OnSurfaceVariant, Background)
        assertTrue("OnSurfaceVariant/Background contrast = $ratio, must be >= 4.5", ratio >= 4.5)
    }

    @Test
    fun `Primary contrast on Background meets WCAG AA (3_0 for large UI)`() {
        val ratio = contrastRatio(Primary, Background)
        assertTrue("Primary/Background contrast = $ratio, must be >= 3.0", ratio >= 3.0)
    }

    @Test
    fun `Error contrast on Background meets WCAG AA (4_5)`() {
        val ratio = contrastRatio(Error, Background)
        assertTrue("Error/Background contrast = $ratio, must be >= 4.5", ratio >= 4.5)
    }

    @Test
    fun `OnPrimary contrast on Primary meets WCAG AA (4_5)`() {
        val ratio = contrastRatio(OnPrimary, Primary)
        assertTrue("OnPrimary/Primary contrast = $ratio, must be >= 4.5", ratio >= 4.5)
    }

    /** Le bouton qui a le focus est celui qu'on lit : son texte doit rester aussi lisible que les autres. */
    @Test
    fun `button text meets WCAG AA (4_5), focused or not`() {
        val buttons = mapOf(
            "Primary focused" to (OnPrimaryFocused to PrimaryFocused),
            "Secondary" to (OnSecondary to Secondary),
            "Secondary focused" to (OnSecondary to SecondaryFocused)
        )
        buttons.forEach { (name, colors) ->
            val ratio = contrastRatio(colors.first, colors.second)
            assertTrue("$name contrast = $ratio, must be >= 4.5", ratio >= 4.5)
        }
    }

    @Test
    fun `Success contrast on Background meets WCAG AA (3_0 for large UI)`() {
        val ratio = contrastRatio(Success, Background)
        assertTrue("Success/Background contrast = $ratio, must be >= 3.0", ratio >= 3.0)
    }

    @Test
    fun `Warning contrast on Background meets WCAG AA (3_0 for large UI)`() {
        val ratio = contrastRatio(Warning, Background)
        assertTrue("Warning/Background contrast = $ratio, must be >= 3.0", ratio >= 3.0)
    }

    @Test
    fun `OnSurface contrast on Surface meets WCAG AA (4_5)`() {
        val ratio = contrastRatio(OnSurface, Surface)
        assertTrue("OnSurface/Surface contrast = $ratio, must be >= 4.5", ratio >= 4.5)
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val (lighter, darker) = if (l1 > l2) l1 to l2 else l2 to l1
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        val r = linearize(color.red.toDouble())
        val g = linearize(color.green.toDouble())
        val b = linearize(color.blue.toDouble())
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun linearize(channel: Double): Double =
        if (channel <= 0.03928) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
}
