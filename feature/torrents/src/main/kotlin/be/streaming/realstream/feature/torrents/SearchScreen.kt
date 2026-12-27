package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.component.KeepFocusedItemVisible
import be.streaming.realstream.core.designsystem.component.TvIconButton
import be.streaming.realstream.core.designsystem.component.edgeFocus
import be.streaming.realstream.core.designsystem.component.focusOnArrival
import be.streaming.realstream.core.designsystem.component.horizontalMovesStayInside
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Night
import be.streaming.realstream.core.designsystem.theme.Slate
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.designsystem.R as DesignR

private const val FIELD_KEY = "champ"
private const val COLUMNS = 5
private val PosterSize = DpSize(150.dp, 225.dp)

/** Place du contour du focus au-dessus de la première rangée. */
private val ResultsTopPadding = 14.dp

/** Recherche sur un téléviseur, à chaque lettre. Rien de tapé : tout est là. */
@Composable
fun SearchScreen(
    onOpenTitle: (torrentId: String) -> Unit,
    onPlay: (link: String, title: String, torrentId: String) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val metadata by viewModel.metadata.collectAsStateWithLifecycle()
    var options by remember { mutableStateOf<LibraryTitle?>(null) }
    val memory = rememberFocusMemory()

    // Au retour d'une fiche, on est toujours sur le même résultat
    LaunchedEffect(Unit) { memory.moveTo(memory.last ?: FIELD_KEY) }

    Column(Modifier.fillMaxSize()) {
        SearchField(query, viewModel::search, memory)
        val titles = results ?: return@Column
        Text(
            text = resultsText(query, titles.size),
            style = MaterialTheme.typography.bodyLarge,
            color = Mist,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = ScreenEdge, end = ScreenEdge, top = 16.dp)
        )
        if (titles.isNotEmpty()) {
            Results(titles, metadata, memory, viewModel::requestMetadata, { onOpenTitle(it.torrents.first().id) }, { options = it })
        }
    }

    val library = (state as? LibraryUiState.Ready)?.library
    options?.let { title ->
        if (library != null) TitleOptions(title, library, metadata[title.filename], viewModel, onOpenTitle, onPlay, onDismiss = { options = null })
    }
    DeletionDialogs(viewModel.deleter, metadata = { metadata[it.filename] })
}

/** Ce qu'on voit sous le champ : tout, rien, ou [count] titres. */
@Composable
internal fun resultsText(query: String, count: Int): String = when {
    query.isBlank() -> stringResource(R.string.search_everything)
    count == 0 -> stringResource(R.string.search_none, query.trim())
    else -> pluralStringResource(R.plurals.search_results, count, count, query.trim())
}

/** Le clavier s'ouvre en arrivant, puis avec OK. « Rechercher » sur le clavier descend aux résultats. */
@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, memory: FocusMemory) {
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val hint = stringResource(R.string.search_hint)

    CompositionLocalProvider(LocalContentColor provides if (focused) Night else Color.White) {
        Row(
            modifier = Modifier
                .padding(start = ScreenEdge, end = ScreenEdge, top = 28.dp)
                .edgeFocus(focused)
                .background(if (focused) Color.White else Slate, CircleShape)
                .fillMaxWidth()
                .height(56.dp)
                .padding(start = 26.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(15.dp)
        ) {
            Icon(painterResource(DesignR.drawable.ic_search), contentDescription = null, modifier = Modifier.size(22.dp))
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall.copy(color = LocalContentColor.current),
                cursorBrush = SolidColor(LocalContentColor.current),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    focus.moveFocus(FocusDirection.Down)
                }),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.headlineSmall,
                                color = LocalContentColor.current.copy(alpha = 0.72f),
                                maxLines = 1,
                                modifier = Modifier.clearAndSetSemantics {} // c'est déjà le nom du champ
                            )
                        }
                        field()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = hint }
                    // Le clavier fermé, les flèches quittent le champ au lieu de déplacer le curseur
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.DirectionDown -> focus.moveFocus(FocusDirection.Down)
                            Key.DirectionLeft -> focus.moveFocus(FocusDirection.Left)
                            Key.DirectionRight -> focus.moveFocus(FocusDirection.Right)
                            Key.DirectionCenter, Key.Enter -> { keyboard?.show(); true }
                            else -> false
                        }
                    }
                    .focusKey(FIELD_KEY, memory)
            )
            if (query.isNotEmpty()) {
                TvIconButton(
                    icon = DesignR.drawable.ic_close,
                    description = stringResource(R.string.search_clear),
                    onClick = {
                        onQuery("")
                        memory.focus(FIELD_KEY)
                    }
                )
            }
        }
    }
}

@Composable
private fun Results(
    titles: List<LibraryTitle>,
    metadata: Map<String, MediaMetadata>,
    memory: FocusMemory,
    requestMetadata: (LibraryTitle) -> Unit,
    onOpen: (LibraryTitle) -> Unit,
    onOptions: (LibraryTitle) -> Unit
) {
    val rows = remember(titles) { titles.chunked(COLUMNS) }
    val list = rememberLazyListState()
    LaunchedEffect(memory.awaited) { list.show(rows.indexOfFirst { row -> row.any { it.key == memory.awaited } }) }

    BoxWithConstraints(Modifier.padding(top = 5.dp)) {
        val gap = (maxWidth - ScreenEdge * 2 - PosterSize.width * COLUMNS) / (COLUMNS - 1)
        // Sous l'affiche, il y a encore son nom : la rangée entière doit se voir
        KeepFocusedItemVisible(before = ResultsTopPadding, after = 96.dp) {
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize().focusOnArrival(FocusDirection.Down) { memory.focus(titles.first().key) },
                verticalArrangement = Arrangement.spacedBy(30.dp),
                contentPadding = PaddingValues(top = ResultsTopPadding, bottom = 28.dp)
            ) {
                itemsIndexed(rows) { _, row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenEdge).horizontalMovesStayInside(),
                        horizontalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        row.forEach { title ->
                            key(title.key) {
                                Column(Modifier.width(PosterSize.width)) {
                                    val fiche = metadata[title.filename]
                                    PosterCard(
                                        title = title,
                                        metadata = fiche,
                                        onOpen = { onOpen(title) },
                                        onOptions = { onOptions(title) },
                                        onDisplayed = { requestMetadata(title) },
                                        isNamedBelow = true,
                                        modifier = Modifier.focusKey(title.key, memory).size(PosterSize)
                                    )
                                    Text(
                                        text = title.displayName(fiche),
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 16.dp)
                                    )
                                    Text(
                                        text = shortInfos(title, fiche, withSize = false),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Mist,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 2.dp)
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
