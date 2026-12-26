package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.streaming.realstream.core.designsystem.component.imageFocus
import be.streaming.realstream.core.designsystem.theme.Apricot
import be.streaming.realstream.core.designsystem.theme.Blue
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Panel
import kotlinx.coroutines.launch

/** Un appui sur ↓ : un peu moins que la hauteur visible, pour ne pas perdre sa ligne. */
private val ScrollStep = 260.dp
private val Corner = 9.dp
private val HEADING = Regex("""^(\d+\. |v\d)""")

/** Un morceau de texte légal ou de notes de version ; [isImportant] : ce que les textes placent entre `{red}` et `{/red}`. */
internal data class TextBlock(val kind: Kind, val text: String, val isImportant: Boolean = false) {
    enum class Kind { DATE, HEADING, PARAGRAPH, ITEM }
}

/** @param isDated la première ligne est une date */
internal fun textBlocks(raw: String, isDated: Boolean = true): List<TextBlock> {
    var important = false
    val blocks = mutableListOf<TextBlock>()
    for (line in raw.lines()) {
        if ("{red}" in line) important = true
        val text = line.replace("{red}", "").replace("{/red}", "").trim()
        val kind = when {
            HEADING.containsMatchIn(text) -> TextBlock.Kind.HEADING
            text.startsWith("— ") || text.startsWith("• ") -> TextBlock.Kind.ITEM
            isDated && blocks.isEmpty() -> TextBlock.Kind.DATE
            else -> TextBlock.Kind.PARAGRAPH
        }
        if (text.isNotEmpty()) blocks += TextBlock(kind, if (kind == TextBlock.Kind.ITEM) text.drop(2) else text, important)
        if ("{/red}" in line) important = false
    }
    return blocks
}

/** Un texte et son titre ; null quand la page le porte déjà. */
internal class TextSection(val title: String?, val blocks: List<TextBlock>)

/**
 * Long texte qu'on fait défiler avec ↑ et ↓ tant qu'il a le focus. S'il tient en entier, la télécommande ne s'y arrête pas.
 *
 * @param onLeaveDown ↓ alors qu'on est déjà tout en bas
 */
@Composable
internal fun TextPanel(sections: List<TextSection>, scroll: ScrollState, modifier: Modifier = Modifier, onLeaveDown: () -> Unit = {}) {
    var focused by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val step = with(LocalDensity.current) { ScrollStep.roundToPx() }
    var target by remember { mutableIntStateOf(0) }

    /** Touche maintenue : les pas s'additionnent, au lieu que chacun interrompe le précédent. Faux si l'on est déjà au bout. */
    fun scrollBy(pixels: Int): Boolean {
        val from = if (scroll.isScrollInProgress) target else scroll.value
        target = (from + pixels).coerceIn(0, scroll.maxValue)
        if (target == from) return false
        scope.launch { scroll.animateScrollTo(target) }
        return true
    }

    Box(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .imageFocus(focused, Corner)
            .clip(RoundedCornerShape(Corner))
            .background(Panel)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionDown -> if (!scrollBy(step)) onLeaveDown()
                    Key.DirectionUp -> if (!scrollBy(-step)) return@onKeyEvent false
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable(enabled = scroll.maxValue > 0)
    ) {
        Column(
            modifier = Modifier.verticalScroll(scroll).padding(start = 28.dp, end = 48.dp, top = 24.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(40.dp)
        ) {
            sections.forEach { Section(it) }
        }
        if (scroll.canScrollForward) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(55.dp)
                    .background(Brush.verticalGradient(listOf(Panel.copy(alpha = 0f), Panel)))
            )
        }
        if (scroll.maxValue > 0) Box(Modifier.matchParentSize()) { ScrollProgress(scroll) }
    }
}

/** Un texte entier, avec ses titres et ses listes. */
@Composable
internal fun Section(section: TextSection) {
    Column {
        if (section.title != null) {
            Text(section.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            val first = section.blocks.firstOrNull()?.kind
            if (first == TextBlock.Kind.PARAGRAPH || first == TextBlock.Kind.ITEM) Spacer(Modifier.height(6.dp))
        }
        section.blocks.forEach { block ->
            val text = MaterialTheme.typography.bodyMedium.copy(lineHeight = 24.sp)
            val color = if (block.isImportant) Apricot else Mist
            when (block.kind) {
                TextBlock.Kind.DATE -> Text(block.text, style = text, color = color, modifier = Modifier.padding(top = 2.dp))
                TextBlock.Kind.PARAGRAPH -> Text(block.text, style = text, color = color, modifier = Modifier.padding(top = 7.dp))
                TextBlock.Kind.ITEM -> Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("—", style = text, color = color)
                    Text(block.text, style = text, color = color)
                }
                TextBlock.Kind.HEADING -> Text(
                    text = block.text,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 18.sp, lineHeight = 23.sp),
                    color = if (block.isImportant) Apricot else Color.White,
                    modifier = Modifier.padding(top = 17.dp).semantics { heading() }
                )
            }
        }
    }
}

/** Trait bleu qui s'allonge à mesure qu'on lit. */
@Composable
private fun BoxScope.ScrollProgress(scroll: ScrollState) {
    val read = if (scroll.maxValue == 0) 1f else 0.16f + 0.84f * scroll.value / scroll.maxValue
    Box(
        Modifier
            .align(Alignment.CenterEnd)
            .padding(end = 18.dp, top = 28.dp, bottom = 28.dp)
            .fillMaxHeight()
            .width(4.dp)
            .background(Color.White.copy(alpha = 0.2f), CircleShape)
    ) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(read).background(Blue, CircleShape))
    }
}
