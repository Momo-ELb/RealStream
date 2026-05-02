package be.streaming.realstream.core.designsystem.focus

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.theme.FocusBorder

const val FocusAnimDurationMs = 150
const val FocusScale = 1.05f
val FocusBorderWidth: Dp = 3.dp

/**
 * Modifier de focus TV : scale 1.05 + border 3dp de la couleur cyan, en suivant
 * la forme du composant ([shape]). Pass la même Shape que celle utilisée par
 * le composant pour que la bordure épouse la forme (pill button → pill border,
 * card 12dp → border 12dp).
 */
@Composable
fun Modifier.tvFocus(
    interactionSource: MutableInteractionSource,
    shape: Shape = RoundedCornerShape(12.dp),
    borderColor: Color = FocusBorder
): Modifier {
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) FocusScale else 1f,
        animationSpec = tween(FocusAnimDurationMs, easing = FastOutSlowInEasing),
        label = "tvFocusScale"
    )
    val border = remember(isFocused, borderColor) {
        if (isFocused) BorderStroke(FocusBorderWidth, borderColor) else null
    }
    return this
        .scale(scale)
        .let { if (border != null) it.border(border, shape) else it }
}
