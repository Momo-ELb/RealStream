package be.streaming.realstream.core.designsystem.component

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.streaming.realstream.core.designsystem.theme.Blue
import be.streaming.realstream.core.designsystem.theme.BrightBlue
import be.streaming.realstream.core.designsystem.theme.SlateOutline

// Dessin du logo, dans son repère d'origine : 710 × 590 à partir de (50, 90).
private const val TRIANGLE = "M310 222V190A62 62 0 0 1 408 138L690 326A70 70 0 0 1 690 440L408 632A62 62 0 0 1 306 580V545"
private const val WIDTH = 710f
private const val HEIGHT = 590f
private val Origin = Offset(50f, 90f)
private const val STROKE = 42f

/** Un trait bleu, à la hauteur [y]. */
private class Line(val y: Float, val start: Float, val end: Float)

private val Lines = listOf(Line(303f, 176f, 328f), Line(384f, 80f, 420f), Line(465f, 174f, 328f))

/** Traits qui n'arrivent pas jusqu'au triangle : la connexion est coupée. */
private val BrokenLines = listOf(Line(303f, 60f, 128f), Line(384f, -40f, 60f), Line(384f, 150f, 168f), Line(465f, 58f, 108f))

/** Triangle et traits du logo ; [moving] les fait aller et venir pendant une attente. */
@Composable
fun Logo(modifier: Modifier = Modifier, moving: Boolean = false) {
    val shifts = if (moving) rememberShifts(-46f, 26f) else null
    LogoCanvas(modifier) { triangle ->
        triangle(Color.White)
        Lines.forEachIndexed { index, line -> line(line, shifts?.get(index)?.value ?: 0f) }
    }
}

/** Le logo quand la connexion ne passe pas. */
@Composable
fun BrokenLogo(modifier: Modifier = Modifier) = LogoCanvas(modifier) { triangle ->
    triangle(Color.White)
    BrokenLines.forEach { line(it, 0f) }
}

/** Le triangle seul et éteint : il n'y a rien à lire. */
@Composable
fun EmptyLogo(modifier: Modifier = Modifier) = LogoCanvas(modifier) { triangle -> triangle(SlateOutline) }

/** Les trois traits du logo, seuls et en mouvement : une attente qui laisse la place au reste. */
@Composable
fun WaitingLines(modifier: Modifier = Modifier) {
    val shifts = rememberShifts(-4.5f, 4.5f)
    Canvas(modifier.size(32.dp, 22.dp)) {
        fun line(index: Int, start: Float, end: Float, y: Float) {
            val shift = shifts[index].value
            drawLine(Blue, Offset((start + shift).dp.toPx(), y.dp.toPx()), Offset((end + shift).dp.toPx(), y.dp.toPx()), 3.5.dp.toPx(), StrokeCap.Round)
        }
        line(0, start = 9f, end = 23f, y = 3f)
        line(1, start = 3f, end = 29f, y = 11f)
        line(2, start = 9f, end = 23f, y = 19f)
    }
}

/**
 * Logo et nom de l'app. Un nom ne se retourne pas : même en arabe, il se lit de gauche à droite.
 *
 * @param size hauteur des lettres ; le logo suit
 */
@Composable
fun Wordmark(modifier: Modifier = Modifier, size: TextUnit = 19.sp) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier.clearAndSetSemantics { contentDescription = "RealStream" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Logo(Modifier.width((size.value * 1.75f).dp))
            Text(
                text = buildAnnotatedString {
                    append("Real")
                    withStyle(SpanStyle(color = BrightBlue)) { append("Stream") }
                },
                style = MaterialTheme.typography.titleMedium.copy(fontSize = size)
            )
        }
    }
}

@Composable
private fun LogoCanvas(modifier: Modifier, draw: DrawScope.(triangle: (Color) -> Unit) -> Unit) {
    val triangle = remember { PathParser().parsePathString(TRIANGLE).toPath() }
    Canvas(modifier.aspectRatio(WIDTH / HEIGHT)) {
        withTransform({
            scale(size.width / WIDTH, size.width / WIDTH, pivot = Offset.Zero)
            translate(-Origin.x, -Origin.y)
        }) {
            draw { color -> drawPath(triangle, color, style = Stroke(STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        }
    }
}

private fun DrawScope.line(line: Line, shift: Float) =
    drawLine(Blue, Offset(line.start + shift, line.y), Offset(line.end + shift, line.y), STROKE, StrokeCap.Round)

/** Va-et-vient de chaque trait, l'un après l'autre. */
@Composable
private fun rememberShifts(from: Float, to: Float): List<State<Float>> {
    val transition = rememberInfiniteTransition(label = "logo")
    return Lines.indices.map { index ->
        transition.animateFloat(
            initialValue = from,
            targetValue = to,
            animationSpec = infiniteRepeatable(tween(650, easing = EaseInOut), RepeatMode.Reverse, StartOffset(120 * index)),
            label = "trait"
        )
    }
}
