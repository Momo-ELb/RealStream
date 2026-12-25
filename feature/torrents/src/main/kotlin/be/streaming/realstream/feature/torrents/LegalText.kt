package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.launch

private const val SCROLL_STEP = 320f
private const val BOTTOM_TOLERANCE = 8

/** Met en [redColor] ce que les textes légaux placent entre `{red}` et `{/red}`. */
internal fun parseStyledText(text: String, redColor: Color): AnnotatedString = buildAnnotatedString {
    var remaining = text
    while (remaining.isNotEmpty()) {
        val start = remaining.indexOf("{red}")
        if (start == -1) { append(remaining); break }
        append(remaining.substring(0, start))
        remaining = remaining.substring(start + 5)
        val end = remaining.indexOf("{/red}")
        if (end == -1) { withStyle(SpanStyle(color = redColor)) { append(remaining) }; break }
        withStyle(SpanStyle(color = redColor)) { append(remaining.substring(0, end)) }
        remaining = remaining.substring(end + 6)
    }
}

/** Fait défiler [state] avec ↑ et ↓ tant que la zone a le focus. Une fois en bas, ↓ appelle [onLeaveDown]. */
@Composable
internal fun Modifier.scrollWithRemote(state: ScrollState, onLeaveDown: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    return onKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
        when (event.key) {
            Key.DirectionDown ->
                if (state.value >= state.maxValue - BOTTOM_TOLERANCE) onLeaveDown()
                else scope.launch { state.scrollBy(SCROLL_STEP) }
            Key.DirectionUp -> scope.launch { state.scrollBy(-SCROLL_STEP) }
            else -> return@onKeyEvent false
        }
        true
    }
}
