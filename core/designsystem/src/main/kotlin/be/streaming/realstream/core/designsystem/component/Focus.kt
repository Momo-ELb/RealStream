package be.streaming.realstream.core.designsystem.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.theme.Blue
import be.streaming.realstream.core.designsystem.theme.ImageCorner

/** Écart entre les trois traits du logo. */
private val LineGap = 7.5.dp

/**
 * Focus d'une image : un contour blanc à 5 dp du bord, ouvert côté début, où entrent les trois traits du logo. Il se
 * dessine autour de l'élément : le conteneur ne doit pas couper ce qui dépasse.
 */
fun Modifier.imageFocus(focused: Boolean, corner: Dp = ImageCorner): Modifier = if (!focused) this else drawWithCache {
    val gap = 6.5.dp.toPx() // du bord de l'image à l'axe du contour
    val outline = openOutline(Rect(-gap, -gap, size.width + gap, size.height + gap), corner.toPx() + gap, opening = 13.5.dp.toPx())
    onDrawWithContent {
        drawContent()
        fromStart {
            drawPath(outline, Color.White, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            speedLines(outerStart = (-12).dp, outerEnd = (-1).dp, middleStart = (-17).dp, middleEnd = 8.dp)
        }
    }
}

/** Focus d'un bouton ou d'une ligne, en plus de son fond blanc : les trois traits du logo sur le bord. */
fun Modifier.edgeFocus(focused: Boolean): Modifier = if (!focused) this else drawWithCache {
    onDrawWithContent {
        drawContent()
        fromStart { speedLines(outerStart = (-4).dp, outerEnd = 9.dp, middleStart = (-9).dp, middleEnd = 16.dp) }
    }
}

/** Rectangle arrondi, ouvert de part et d'autre du milieu de son côté gauche. */
private fun openOutline(bounds: Rect, radius: Float, opening: Float) = Path().apply {
    val middle = bounds.center.y
    val corner = 2 * radius
    with(bounds) {
        moveTo(left, middle - opening)
        lineTo(left, top + radius)
        arcTo(Rect(left, top, left + corner, top + corner), 180f, 90f, forceMoveTo = false)
        lineTo(right - radius, top)
        arcTo(Rect(right - corner, top, right, top + corner), 270f, 90f, forceMoveTo = false)
        lineTo(right, bottom - radius)
        arcTo(Rect(right - corner, bottom - corner, right, bottom), 0f, 90f, forceMoveTo = false)
        lineTo(left + radius, bottom)
        arcTo(Rect(left, bottom - corner, left + corner, bottom), 90f, 90f, forceMoveTo = false)
        lineTo(left, middle + opening)
    }
}

private fun DrawScope.speedLines(outerStart: Dp, outerEnd: Dp, middleStart: Dp, middleEnd: Dp) {
    fun line(start: Dp, end: Dp, y: Float) =
        drawLine(Blue, Offset(start.toPx(), y), Offset(end.toPx(), y), strokeWidth = 3.5.dp.toPx(), cap = StrokeCap.Round)
    line(outerStart, outerEnd, center.y - LineGap.toPx())
    line(middleStart, middleEnd, center.y)
    line(outerStart, outerEnd, center.y + LineGap.toPx())
}

/** Dessine de gauche à droite, ou en miroir quand on lit de droite à gauche. */
private inline fun DrawScope.fromStart(crossinline draw: DrawScope.() -> Unit) =
    scale(scaleX = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, scaleY = 1f) { draw() }
