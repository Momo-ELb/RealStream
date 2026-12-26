package be.streaming.realstream.feature.torrents

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.component.Backdrop
import be.streaming.realstream.core.designsystem.component.FittingTitle
import be.streaming.realstream.core.designsystem.component.KeyHint
import be.streaming.realstream.core.designsystem.component.PinFocusedItem
import be.streaming.realstream.core.designsystem.component.focusOnArrival
import be.streaming.realstream.core.designsystem.component.horizontalMovesStayInside
import be.streaming.realstream.core.designsystem.component.titleLine
import be.streaming.realstream.core.designsystem.theme.Chalk
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.model.MediaMetadata
import kotlinx.coroutines.delay

internal val ScreenEdge = 58.dp
internal val CardGap = 20.dp
private val StartedCardSize = DpSize(240.dp, 135.dp)
private val PosterSize = DpSize(118.dp, 177.dp)

/** Les rangées commencent sous le titre mis en avant. */
private val RowsTop = 289.dp
private val RowsPadding = 10.dp
private val RowTitleHeight = 24.dp
private val RowTitleGap = 14.dp

/** Le décor attend qu'on s'arrête sur un titre : en parcourant une rangée, chaque image serait chargée pour rien. */
private const val BACKDROP_DELAY_MS = 200L

private class HomeCard(val key: String, val title: LibraryTitle, val started: StartedTitle? = null)

private class HomeRow(val id: String, @StringRes val label: Int, val cardSize: DpSize, val cards: List<HomeCard>)

private fun homeRows(library: Library): List<HomeRow> {
    fun posters(id: String, @StringRes label: Int, titles: List<LibraryTitle>) =
        HomeRow(id, label, PosterSize, titles.map { HomeCard("$id/${it.key}", it) })
    return listOf(
        HomeRow("reprendre", R.string.home_continue, StartedCardSize, library.started.map { HomeCard("reprendre/${it.title.key}", it.title, it) }),
        posters("ajouts", R.string.home_recent, library.recent),
        posters("series", R.string.tab_shows, library.recentShows)
    ).filter { it.cards.isNotEmpty() }
}

/** Accueil : le titre sur lequel on est, en grand, et trois rangées pour en changer. */
@Composable
internal fun HomeTab(library: Library, metadata: Map<String, MediaMetadata>, content: TabContent, actions: TitleActions) {
    val rows = remember(library) { homeRows(library) }
    val keys = remember(rows) { rows.flatMap { row -> row.cards.map { it.key } } }
    val memory = content.memory
    TakeFocus(content, keys)

    val card = rows.firstNotNullOfOrNull { row -> row.cards.find { it.key == memory.last } } ?: rows.first().cards.first()
    val currentRow = rows.indexOfFirst { card in it.cards }

    val list = rememberLazyListState()
    LaunchedEffect(memory.awaited) { list.show(rows.indexOfFirst { row -> row.cards.any { it.key == memory.awaited } }) }

    Box(Modifier.fillMaxSize()) {
        Highlight(card, metadata[card.title.filename])
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = maxWidth
            PinFocusedItem(RowsPadding + RowTitleHeight + RowTitleGap, horizontal = false) {
                LazyColumn(
                    state = list,
                    modifier = Modifier
                        .padding(top = RowsTop)
                        .fillMaxSize()
                        .focusOnArrival(FocusDirection.Down) { memory.restore(fallback = keys.first()) },
                    contentPadding = PaddingValues(top = RowsPadding, bottom = 60.dp)
                ) {
                    itemsIndexed(rows, key = { _, row -> row.id }) { index, row ->
                        val opacity by animateFloatAsState(if (index < currentRow) 0f else 1f, tween(250), label = "rangée")
                        CardRow(row, metadata, memory, actions, width, Modifier.alpha(opacity))
                    }
                }
            }
        }
    }
}

@Composable
private fun CardRow(
    row: HomeRow,
    metadata: Map<String, MediaMetadata>,
    memory: FocusMemory,
    actions: TitleActions,
    screenWidth: Dp,
    modifier: Modifier
) {
    Column(modifier.padding(bottom = if (row.cardSize == StartedCardSize) 24.dp else 26.dp)) {
        Text(
            text = stringResource(row.label),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = ScreenEdge).height(RowTitleHeight)
        )
        Spacer(Modifier.height(RowTitleGap))
        val list = rememberLazyListState()
        LaunchedEffect(memory.awaited) { list.show(row.cards.indexOfFirst { it.key == memory.awaited }) }
        PinFocusedItem(ScreenEdge, horizontal = true) {
            LazyRow(
                state = list,
                modifier = Modifier.horizontalMovesStayInside(),
                horizontalArrangement = Arrangement.spacedBy(CardGap),
                // La dernière carte aussi vient se placer au début
                contentPadding = PaddingValues(start = ScreenEdge, end = screenWidth - ScreenEdge - row.cardSize.width)
            ) {
                items(row.cards, key = { it.key }) { card ->
                    val fiche = metadata[card.title.filename]
                    val placed = Modifier.focusKey(card.key, memory).size(row.cardSize)
                    val onOptions = { actions.showOptions(card.title) }
                    val onDisplayed = { actions.requestMetadata(card.title) }
                    if (card.started != null) {
                        StartedCard(card.started, fiche, { actions.resume(card.started) }, onOptions, onDisplayed, placed)
                    } else {
                        PosterCard(card.title, fiche, { actions.open(card.title) }, onOptions, onDisplayed, placed)
                    }
                }
            }
        }
    }
}

/** Le titre sur lequel on est : décor, nom, résumé, et ce que fait la télécommande. */
@Composable
private fun Highlight(card: HomeCard, metadata: MediaMetadata?) {
    val backdrop by produceState(metadata?.backdropUrl, metadata?.backdropUrl) {
        delay(BACKDROP_DELAY_MS)
        value = metadata?.backdropUrl
    }
    Box(Modifier.fillMaxSize()) {
        Backdrop(backdrop, Modifier.align(Alignment.TopEnd).size(740.dp, 416.dp))
        Column(Modifier.padding(start = ScreenEdge, top = 86.dp)) {
            FittingTitle(
                text = card.title.displayName(metadata),
                style = MaterialTheme.typography.displayMedium,
                smallest = 30,
                maxLines = 1,
                modifier = Modifier.titleLine(50.dp).widthIn(max = 640.dp)
            )
            InfoRow(titleInfos(card.title, metadata, card.started), Modifier.padding(top = 11.dp))
            Text(
                text = metadata?.overview.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = Mist,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 10.dp).size(390.dp, 69.dp)
            )
            Row(Modifier.padding(top = 13.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                val action = if (card.started != null) playText(card.started.history) else stringResource(R.string.open_details)
                KeyHint(stringResource(R.string.key_ok), action, main = true)
                KeyHint(stringResource(R.string.key_hold_ok), stringResource(R.string.options))
            }
        }
    }
}

/** Année, durée, genre… côte à côte. */
@Composable
internal fun InfoRow(infos: List<String>, modifier: Modifier = Modifier) {
    Row(modifier.height(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        infos.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Chalk, maxLines = 1) }
    }
}
