@file:OptIn(ExperimentalFoundationApi::class)

package be.streaming.realstream.core.designsystem.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/** Les listes de [content] amènent l'élément qui a le focus à [offset] de leur début : c'est la liste qui bouge, pas le focus. */
@Composable
fun PinFocusedItem(offset: Dp, horizontal: Boolean, content: @Composable () -> Unit) {
    val mirrored = horizontal && LocalLayoutDirection.current == LayoutDirection.Rtl
    val pinned = with(LocalDensity.current) { offset.toPx() }
    val spec = remember(pinned, mirrored) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                offset - if (mirrored) containerSize - pinned - size else pinned
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

/** Les listes de [content] ne bougent que si l'élément qui a le focus est à moins de [before] ou [after] d'un bord. */
@Composable
fun KeepFocusedItemVisible(before: Dp, after: Dp, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val spec = remember(density, before, after) {
        object : BringIntoViewSpec {
            private val start = with(density) { before.toPx() }
            private val end = with(density) { after.toPx() }

            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = when {
                offset < start -> offset - start
                offset + size > containerSize - end -> minOf(offset + size - containerSize + end, offset - start)
                else -> 0f
            }
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}
