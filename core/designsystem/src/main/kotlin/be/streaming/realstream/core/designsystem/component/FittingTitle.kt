package be.streaming.realstream.core.designsystem.component

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Une ligne de titre haute de [height] : un titre rétréci reste posé en bas, près de ce qui le suit. */
fun Modifier.titleLine(height: Dp): Modifier = height(height).wrapContentHeight(Alignment.Bottom, unbounded = true)

/** Grand titre qui rétrécit, jusqu'à [smallest] sp, pour tenir en [maxLines] lignes : un titre de film peut être long. */
@Composable
fun FittingTitle(text: String, style: TextStyle, smallest: Int, maxLines: Int, modifier: Modifier = Modifier) {
    BasicText(
        text = text,
        modifier = modifier.semantics { heading() },
        // L'interligne suit la taille des lettres
        style = style.copy(color = LocalContentColor.current, lineHeight = (style.lineHeight.value / style.fontSize.value).em),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = smallest.sp, maxFontSize = style.fontSize, stepSize = 1.sp)
    )
}
