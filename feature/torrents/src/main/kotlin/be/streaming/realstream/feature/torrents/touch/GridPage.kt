package be.streaming.realstream.feature.torrents.touch

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.component.BottomSheet
import be.streaming.realstream.core.designsystem.component.TouchButton
import be.streaming.realstream.core.designsystem.component.TouchChip
import be.streaming.realstream.core.designsystem.component.TouchListItem
import be.streaming.realstream.core.designsystem.component.TouchTab
import be.streaming.realstream.core.designsystem.device.TouchWindow
import be.streaming.realstream.core.designsystem.device.touchWindow
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.feature.torrents.FilteredTab
import be.streaming.realstream.feature.torrents.FilteredTitles
import be.streaming.realstream.feature.torrents.GenresNote
import be.streaming.realstream.feature.torrents.Library
import be.streaming.realstream.feature.torrents.LibrarySort
import be.streaming.realstream.feature.torrents.PosterCard
import be.streaming.realstream.feature.torrents.R
import be.streaming.realstream.feature.torrents.TitleActions
import be.streaming.realstream.feature.torrents.TitleFilter
import be.streaming.realstream.feature.torrents.countText
import be.streaming.realstream.feature.torrents.nothingLeftText
import be.streaming.realstream.feature.torrents.rememberFiltered
import be.streaming.realstream.feature.torrents.rememberFiltering
import kotlinx.coroutines.launch
import be.streaming.realstream.core.designsystem.R as DesignR

/** Films, séries ou favoris : toutes les affiches, le tri et les filtres. */
@Composable
internal fun GridPage(
    page: LibraryPage,
    all: List<LibraryTitle>,
    library: Library,
    metadata: Map<String, MediaMetadata>,
    actions: TitleActions,
    onSort: (LibrarySort) -> Unit,
    onScrolled: (Boolean) -> Unit
) {
    val window = touchWindow()
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val tab = when (page) {
        LibraryPage.MOVIES -> FilteredTab.MOVIES
        LibraryPage.SHOWS -> FilteredTab.SHOWS
        else -> null // les favoris, on les a déjà choisis un par un
    }
    val filtering = rememberFiltering()
    val filtered = rememberFiltered(all, filtering, library, metadata, actions.requestAllMetadata)
    fun filterBy(filter: TitleFilter) {
        filtering.asked = filter
        scope.launch { grid.scrollToItem(0) }
    }
    ReportScroll(grid, onScrolled)
    PosterGrid(grid, window, top = statusBarHeight() + if (window.isTablet) TabletMenuHeight + 18.dp else 24.dp) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Header(page, library.sort, window) {
                    onSort(it)
                    scope.launch { grid.scrollToItem(0) }
                }
                if (tab != null) Filters(filtered.filter, tab, ::filterBy, onChooseGenre = { filtering.isChoosing = true })
            }
        }
        if (filtered.titles.isEmpty() && tab != null) {
            item(span = { GridItemSpan(maxLineSpan) }) { NothingLeft(filtered, tab, onClear = { filterBy(TitleFilter()) }) }
        }
        items(filtered.titles, key = { it.key }) { title ->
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
    if (filtering.isChoosing && tab != null) {
        GenreSheet(filtered, onChoose = { filterBy(filtered.filter.copy(genre = it)) }, onDismiss = { filtering.isChoosing = false })
    }
}

/** Deux filtres qui se combinent. */
@Composable
private fun Filters(filter: TitleFilter, tab: FilteredTab, onFilter: (TitleFilter) -> Unit, onChooseGenre: () -> Unit) {
    // Un genre au nom long passe à la ligne : on doit pouvoir lire ce qui filtre la page
    FlowRow(
        modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TouchChip(stringResource(tab.unseen), filter.onlyUnseen, { onFilter(filter.copy(onlyUnseen = !filter.onlyUnseen)) })
        val name = stringResource(R.string.filter_genre)
        TouchChip(
            text = filter.genre ?: name,
            isOn = filter.genre != null,
            onClick = onChooseGenre,
            icon = DesignR.drawable.ic_expand,
            modifier = Modifier.semantics { if (filter.genre != null) contentDescription = "$name, ${filter.genre}" }
        )
    }
}

@Composable
private fun GenreSheet(filtered: FilteredTitles, onChoose: (String?) -> Unit, onDismiss: () -> Unit) = BottomSheet(onDismiss) { close ->
    fun choose(genre: String?) {
        onChoose(genre)
        close()
    }
    val chosen = filtered.filter.genre
    Text(
        text = stringResource(R.string.filter_genre),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(start = 14.dp, bottom = 8.dp).semantics { heading() }
    )
    if (filtered.genres.isNotEmpty()) {
        TouchListItem(stringResource(R.string.filter_all_genres), { choose(null) }, selected = chosen == null, end = countText(filtered.allGenresCount))
    }
    filtered.genres.forEach { (genre, count) ->
        key(genre) { TouchListItem(genre, { choose(genre) }, selected = genre == chosen, end = countText(count)) }
    }
    GenresNote(filtered, Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
}

@Composable
private fun NothingLeft(filtered: FilteredTitles, tab: FilteredTab, onClear: () -> Unit) = Column(
    modifier = Modifier.fillMaxWidth().padding(top = 56.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(20.dp)
) {
    Text(filtered.nothingLeftText(tab), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
    TouchButton(stringResource(R.string.filter_clear), onClear)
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
