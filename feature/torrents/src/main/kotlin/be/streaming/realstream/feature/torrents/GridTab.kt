package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.streaming.realstream.core.designsystem.component.KeepFocusedItemVisible
import be.streaming.realstream.core.designsystem.component.TvTab
import be.streaming.realstream.core.designsystem.component.focusOnArrival
import be.streaming.realstream.core.designsystem.component.focusOnDeparture
import be.streaming.realstream.core.designsystem.component.horizontalMovesStayInside
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.model.MediaMetadata
import kotlinx.coroutines.launch

private const val COLUMNS = 6
private val PosterSize = DpSize(120.dp, 180.dp)
private val RowGap = 22.dp

/** Place du contour du focus au-dessus de la première rangée. */
private val GridTopPadding = 14.dp
private val GridBottomPadding = 18.dp

/** Films, séries ou favoris : toutes les affiches, et le tri. */
@Composable
internal fun GridTab(
    titles: List<LibraryTitle>,
    sort: LibrarySort,
    metadata: Map<String, MediaMetadata>,
    content: TabContent,
    actions: TitleActions,
    onSort: (LibrarySort) -> Unit
) {
    val memory = content.memory
    val keys = remember(titles) { titles.map { it.key } }
    val rows = remember(titles) { titles.chunked(COLUMNS) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var isSorting by remember { mutableStateOf(false) }
    val sortFocus = remember { FocusRequester() }
    val toCards = { memory.restore(fallback = keys.first()) }
    TakeFocus(content, keys, isFocusElsewhere = content.isFocusElsewhere || isSorting)
    LaunchedEffect(memory.awaited) { list.show(rows.indexOfFirst { row -> row.any { it.key == memory.awaited } }) }

    val current = titles.find { it.key == memory.last } ?: titles.first()
    // Du menu, ↓ mène droit aux affiches ; de la première rangée, ↑ passe par le tri, où qu'on soit dans la rangée
    Column(Modifier.padding(top = 66.dp).fillMaxSize().focusOnArrival(FocusDirection.Down, toCards)) {
        Row(Modifier.padding(start = ScreenEdge, end = ScreenEdge - 14.dp).height(60.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 24.dp)) {
                val fiche = metadata[current.filename]
                Text(
                    text = current.displayName(fiche),
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 25.sp, lineHeight = 30.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(shortInfos(current, fiche, withSize = true), style = MaterialTheme.typography.bodySmall, color = Mist, maxLines = 1)
            }
            SortChoice(
                sort = sort,
                onSort = { choice ->
                    if (choice != sort) {
                        memory.forget()
                        scope.launch { list.scrollToItem(0) }
                        onSort(choice)
                    }
                },
                selectedFocus = sortFocus,
                modifier = Modifier.onFocusChanged { isSorting = it.hasFocus }
            )
        }
        BoxWithConstraints {
            val gap = (maxWidth - ScreenEdge * 2 - PosterSize.width * COLUMNS) / (COLUMNS - 1)
            KeepFocusedItemVisible(before = GridTopPadding, after = GridBottomPadding) {
                LazyColumn(
                    state = list,
                    modifier = Modifier
                        .fillMaxSize()
                        .focusOnDeparture(FocusDirection.Up) { sortFocus.requestFocus() }
                        .focusOnArrival(FocusDirection.Down, toCards),
                    verticalArrangement = Arrangement.spacedBy(RowGap),
                    contentPadding = PaddingValues(top = GridTopPadding, bottom = GridBottomPadding)
                ) {
                    itemsIndexed(rows) { _, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenEdge).horizontalMovesStayInside(),
                            horizontalArrangement = Arrangement.spacedBy(gap)
                        ) {
                            row.forEach { title ->
                                key(title.key) {
                                    PosterCard(
                                        title = title,
                                        metadata = metadata[title.filename],
                                        onOpen = { actions.open(title) },
                                        onOptions = { actions.showOptions(title) },
                                        onDisplayed = { actions.requestMetadata(title) },
                                        modifier = Modifier.focusKey(title.key, memory).size(PosterSize)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SortChoice(sort: LibrarySort, onSort: (LibrarySort) -> Unit, selectedFocus: FocusRequester, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.sort_label), Modifier.padding(end = 8.dp), color = Mist, style = MaterialTheme.typography.bodySmall)
        LibrarySort.entries.forEach { choice ->
            val label = when (choice) {
                LibrarySort.RECENT -> R.string.sort_recent
                LibrarySort.NAME -> R.string.sort_name
                LibrarySort.SIZE -> R.string.sort_size
            }
            TvTab(
                text = stringResource(label),
                selected = choice == sort,
                onClick = { onSort(choice) },
                modifier = if (choice == sort) Modifier.focusRequester(selectedFocus) else Modifier
            )
        }
    }
}
