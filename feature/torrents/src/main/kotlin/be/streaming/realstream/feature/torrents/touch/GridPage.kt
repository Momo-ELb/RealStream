package be.streaming.realstream.feature.torrents.touch

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.component.TouchTab
import be.streaming.realstream.core.designsystem.device.TouchWindow
import be.streaming.realstream.core.designsystem.device.touchWindow
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.feature.torrents.LibrarySort
import be.streaming.realstream.feature.torrents.PosterCard
import be.streaming.realstream.feature.torrents.TitleActions
import kotlinx.coroutines.launch

/** Films, séries ou favoris : toutes les affiches, et le tri. */
@Composable
internal fun GridPage(
    page: LibraryPage,
    titles: List<LibraryTitle>,
    sort: LibrarySort,
    metadata: Map<String, MediaMetadata>,
    actions: TitleActions,
    onSort: (LibrarySort) -> Unit,
    onScrolled: (Boolean) -> Unit
) {
    val window = touchWindow()
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    ReportScroll(grid, onScrolled)
    PosterGrid(grid, window, top = statusBarHeight() + if (window.isTablet) TabletMenuHeight + 18.dp else 24.dp) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Header(page, sort, window) {
                onSort(it)
                scope.launch { grid.scrollToItem(0) }
            }
        }
        items(titles, key = { it.key }) { title ->
            PosterCard(
                title = title,
                metadata = metadata[title.filename],
                onOpen = { actions.open(title) },
                onOptions = { actions.showOptions(title) },
                onDisplayed = { actions.requestMetadata(title) },
                modifier = Modifier.fillMaxWidth().aspectRatio(2 / 3f)
            )
        }
    }
}

/** Grille d'affiches : autant de colonnes que la largeur en permet. */
@Composable
internal fun PosterGrid(
    grid: LazyGridState,
    window: TouchWindow,
    top: Dp,
    content: LazyGridScope.() -> Unit
) = LazyVerticalGrid(
    columns = GridCells.Adaptive(if (window.isTablet) 152.dp else 96.dp),
    state = grid,
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = window.edge, end = window.edge, top = top, bottom = window.bottomSpace()),
    verticalArrangement = Arrangement.spacedBy(window.gap + 2.dp),
    horizontalArrangement = Arrangement.spacedBy(window.gap),
    content = content
)

/** Le nom de la page et le tri : l'un sous l'autre sur un téléphone, côte à côte sur une tablette. */
@Composable
private fun Header(page: LibraryPage, sort: LibrarySort, window: TouchWindow, onSort: (LibrarySort) -> Unit) {
    if (window.isTablet) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Heading(page, Modifier.weight(1f))
            SortTabs(sort, onSort, Modifier.offset(x = 12.dp))
        }
    } else {
        Column {
            Heading(page)
            SortTabs(sort, onSort, Modifier.padding(top = 8.dp).offset(x = (-12).dp))
        }
    }
}

@Composable
private fun Heading(page: LibraryPage, modifier: Modifier = Modifier) =
    Text(stringResource(page.label), modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)

@Composable
private fun SortTabs(sort: LibrarySort, onSort: (LibrarySort) -> Unit, modifier: Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()).selectableGroup()) {
        LibrarySort.entries.forEach { choice -> TouchTab(stringResource(choice.label), choice == sort, { onSort(choice) }) }
    }
}
