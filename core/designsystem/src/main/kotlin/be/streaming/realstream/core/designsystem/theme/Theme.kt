package be.streaming.realstream.core.designsystem.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.device.isTelevision
import be.streaming.realstream.core.designsystem.device.touchWindow

private val RealStreamColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Night,
    secondary = Slate,
    onSecondary = Color.White,
    error = Apricot,
    onError = Night,
    background = Night,
    onBackground = Color.White,
    surface = Panel,
    onSurface = Color.White,
    surfaceVariant = Slate,
    onSurfaceVariant = Mist,
    outline = SlateOutline
)

/** Couleurs communes à tous les appareils ; les textes et les composants suivent l'appareil ([LocalIsTelevision], [touchWindow]). */
@Composable
fun RealStreamTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val isTelevision = remember(context) { context.isTelevision() }
    val isTablet = touchWindow().isTablet
    val isLeftToRight = LocalLayoutDirection.current == LayoutDirection.Ltr
    val typography = remember(isTelevision, isTablet, isLeftToRight) {
        when {
            isTelevision -> televisionTypography(tight = isLeftToRight)
            isTablet -> tabletTypography(tight = isLeftToRight)
            else -> phoneTypography(tight = isLeftToRight)
        }
    }
    MaterialTheme(colorScheme = RealStreamColorScheme, typography = typography, shapes = RealStreamShapes) {
        CompositionLocalProvider(LocalContentColor provides Color.White, LocalIsTelevision provides isTelevision, content = content)
    }
}
