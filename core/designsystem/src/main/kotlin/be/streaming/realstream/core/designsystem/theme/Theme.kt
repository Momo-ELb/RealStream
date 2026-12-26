package be.streaming.realstream.core.designsystem.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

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

private val LeftToRightTypography = realStreamTypography(tight = true)
private val RightToLeftTypography = realStreamTypography(tight = false)

@Composable
fun RealStreamTheme(content: @Composable () -> Unit) {
    val leftToRight = LocalLayoutDirection.current == LayoutDirection.Ltr
    MaterialTheme(
        colorScheme = RealStreamColorScheme,
        typography = if (leftToRight) LeftToRightTypography else RightToLeftTypography,
        shapes = RealStreamShapes
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White, content = content)
    }
}
