package be.streaming.realstream.feature.torrents.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.component.TouchIconButton
import be.streaming.realstream.core.designsystem.device.touchWindow
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Slate
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.feature.torrents.LibraryViewModel
import be.streaming.realstream.feature.torrents.PosterCard
import be.streaming.realstream.feature.torrents.R
import be.streaming.realstream.feature.torrents.TitleActions
import be.streaming.realstream.feature.torrents.displayName
import be.streaming.realstream.feature.torrents.resultsText
import be.streaming.realstream.core.designsystem.R as DesignR

/** Recherche, à chaque lettre. Rien de tapé : toute la bibliothèque est là. */
@Composable
internal fun SearchPage(
    viewModel: LibraryViewModel,
    metadata: Map<String, MediaMetadata>,
    actions: TitleActions,
    onScrolled: (Boolean) -> Unit
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val window = touchWindow()
    val grid = rememberLazyGridState()
    val focus = LocalFocusManager.current
    // Le champ reste en haut : rien ne passe sous l'heure ni sous le menu
    LaunchedEffect(Unit) { onScrolled(false) }
    // Le clavier cacherait la moitié de ce qu'on parcourt
    val isDragged by grid.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isDragged) { if (isDragged) focus.clearFocus() }
    // Les meilleurs résultats sont en haut ; au retour d'une fiche, en revanche, on reste où l'on était
    var shownQuery by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (query == shownQuery) return@LaunchedEffect
        shownQuery = query
        grid.scrollToItem(0)
    }

    Column(Modifier.statusBarsPadding().padding(top = if (window.isTablet) TabletMenuHeight else 16.dp)) {
        SearchField(query, viewModel::search, Modifier.padding(horizontal = window.edge).widthIn(max = 640.dp))
        val titles = results ?: return@Column
        Text(
            text = resultsText(query, titles.size),
            style = MaterialTheme.typography.bodySmall,
            color = Mist,
            modifier = Modifier.padding(start = window.edge, end = window.edge, top = 18.dp).semantics { liveRegion = LiveRegionMode.Polite }
        )
        PosterGrid(grid, window, top = 14.dp) {
            items(titles, key = { it.key }) { title ->
                Column {
                    val fiche = metadata[title.filename]
                    PosterCard(
                        title = title,
                        metadata = fiche,
                        onOpen = { actions.open(title) },
                        onOptions = { actions.showOptions(title) },
                        onDisplayed = { actions.requestMetadata(title) },
                        isNamedBelow = true,
                        modifier = Modifier.fillMaxWidth().aspectRatio(2 / 3f)
                    )
                    Text(
                        text = title.displayName(fiche),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp).clearAndSetSemantics {} // c'est déjà le nom de l'affiche
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier) {
    val focus = LocalFocusManager.current
    val field = remember { FocusRequester() }
    val hint = stringResource(R.string.search_hint)
    val style = MaterialTheme.typography.labelLarge
    Row(
        modifier = modifier.background(Slate, CircleShape).fillMaxWidth().heightIn(min = 52.dp).padding(start = 18.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(painterResource(DesignR.drawable.ic_search), contentDescription = null, tint = Mist, modifier = Modifier.size(22.dp))
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = style.copy(color = Color.White),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            decorationBox = { text ->
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                    // Le même texte est déjà le nom du champ pour TalkBack
                    if (query.isEmpty()) Text(hint, Modifier.clearAndSetSemantics {}, Mist, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    text()
                }
            },
            modifier = Modifier.weight(1f).focusRequester(field).semantics { contentDescription = hint }
        )
        if (query.isNotEmpty()) {
            TouchIconButton(
                icon = DesignR.drawable.ic_close,
                description = stringResource(R.string.search_clear),
                onClick = {
                    onQuery("")
                    field.requestFocus()
                }
            )
        }
    }
}
