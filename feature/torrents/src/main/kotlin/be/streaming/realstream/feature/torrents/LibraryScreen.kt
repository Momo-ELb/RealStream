package be.streaming.realstream.feature.torrents

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import be.streaming.realstream.core.designsystem.component.EmptyLogo
import be.streaming.realstream.core.designsystem.component.ErrorScreen
import be.streaming.realstream.core.designsystem.component.LoadingScreen
import be.streaming.realstream.core.designsystem.component.MessageAction
import be.streaming.realstream.core.designsystem.component.MessageScreen
import be.streaming.realstream.core.designsystem.component.Notice
import be.streaming.realstream.core.designsystem.component.TvIconButton
import be.streaming.realstream.core.designsystem.component.TvTab
import be.streaming.realstream.core.designsystem.component.Wordmark
import be.streaming.realstream.core.designsystem.component.defaultFocus
import be.streaming.realstream.core.designsystem.component.focusOnArrival
import be.streaming.realstream.core.designsystem.text.text
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.model.UserMessage
import kotlinx.coroutines.delay
import be.streaming.realstream.core.designsystem.R as DesignR

private const val NOTICE_MS = 5_000L
private const val QUIT_WARNING_MS = 2_000L
private const val SEARCH_KEY = "search"
private const val SETTINGS_KEY = "settings"
private const val UPDATE_KEY = "update"

internal enum class LibraryTab(@StringRes val label: Int) {
    HOME(R.string.tab_home), MOVIES(R.string.tab_movies), SHOWS(R.string.tab_shows), FAVORITES(R.string.tab_favorites)
}

/** Ce qu'on peut faire d'un titre depuis une liste. */
internal class TitleActions(
    val open: (LibraryTitle) -> Unit,
    val resume: (StartedTitle) -> Unit,
    val showOptions: (LibraryTitle) -> Unit,
    val requestMetadata: (LibraryTitle) -> Unit,
    val requestAllMetadata: suspend (List<LibraryTitle>) -> Unit
)

/**
 * La bibliothèque sur un téléviseur : accueil, films, séries et favoris, sous un même menu.
 *
 * @param onOpenTitle ouvre la fiche du titre qui contient ce torrent
 * @param onOpenUpdate ouvre la mise à jour qui attend ; null s'il n'y en a pas
 */
@Composable
fun LibraryScreen(
    onOpenTitle: (torrentId: String) -> Unit,
    onPlay: (link: String, title: String, torrentId: String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpdate: (() -> Unit)? = null,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val doors = MenuDoors(onOpenSearch, onOpenSettings, onOpenUpdate)
    KeepUpToDate(viewModel)

    when (val shown = state) {
        is LibraryUiState.Loading -> LoadingScreen(stringResource(R.string.library_opening))
        is LibraryUiState.Empty -> LibraryFrame(null, doors) { _, content ->
            LaunchedEffect(Unit) { content.onFocusTaken() }
            MessageScreen(
                title = stringResource(R.string.library_empty),
                advice = stringResource(R.string.library_empty_advice),
                actions = listOf(MessageAction(stringResource(R.string.library_refresh), DesignR.drawable.ic_refresh, viewModel::update)),
                takesFocus = content.takesFocus,
                illustration = { EmptyLogo(it) }
            )
        }
        is LibraryUiState.Failed -> LibraryFrame(null, doors) { _, content ->
            LaunchedEffect(Unit) { content.onFocusTaken() }
            ErrorScreen(shown.message, takesFocus = content.takesFocus, onRetry = viewModel::update)
        }
        is LibraryUiState.Ready -> {
            val metadata by viewModel.metadata.collectAsStateWithLifecycle()
            var options by remember { mutableStateOf<LibraryTitle?>(null) }
            val library = shown.library
            LibraryFrame(shown.outdated, doors) { tab, content ->
                val actions = remember(viewModel, onOpenTitle, onPlay) {
                    TitleActions(
                        open = { onOpenTitle(it.torrents.first().id) },
                        resume = { onPlay(it.history.fileLink, it.title.name, it.history.torrentId) },
                        showOptions = { options = it },
                        requestMetadata = viewModel::requestMetadata,
                        requestAllMetadata = viewModel::requestAllMetadata
                    )
                }
                val titles = when (tab) {
                    LibraryTab.HOME -> library.recent
                    LibraryTab.MOVIES -> library.movies
                    LibraryTab.SHOWS -> library.shows
                    LibraryTab.FAVORITES -> library.favorites
                }
                when {
                    titles.isEmpty() -> EmptyTab(tab, content)
                    tab == LibraryTab.HOME -> HomeTab(library, metadata, content, actions)
                    else -> GridTab(titles, tab.filtered, library, metadata, content, actions, viewModel::setSort)
                }
            }
            options?.let { TitleOptions(it, library, metadata[it.filename], viewModel, onOpenTitle, onPlay, onDismiss = { options = null }) }
            DeletionDialogs(viewModel.deleter, metadata = { metadata[it.filename] })
        }
    }
}

private val LibraryTab.filtered: FilteredTab?
    get() = when (this) {
        LibraryTab.MOVIES -> FilteredTab.MOVIES
        LibraryTab.SHOWS -> FilteredTab.SHOWS
        LibraryTab.HOME, LibraryTab.FAVORITES -> null
    }

@Composable
private fun EmptyTab(tab: LibraryTab, content: TabContent) {
    // Aussi quand on vient de retirer le dernier favori : la carte qui avait le focus n'est plus là
    LaunchedEffect(Unit) { if (!content.isFocusElsewhere) content.onNothingToFocus() }
    MessageScreen(
        title = stringResource(
            when (tab) {
                LibraryTab.SHOWS -> R.string.shows_empty
                LibraryTab.FAVORITES -> R.string.favorites_empty
                else -> R.string.movies_empty
            }
        ),
        advice = if (tab == LibraryTab.FAVORITES) stringResource(R.string.favorites_empty_advice) else null,
        actions = emptyList(),
        illustration = { EmptyLogo(it) }
    )
}

/** Les écrans que le menu ouvre, en plus de ses onglets. */
private data class MenuDoors(val search: () -> Unit, val settings: () -> Unit, val update: (() -> Unit)?)

/**
 * Le menu et ce qui l'entoure. Retour va du contenu au menu, du menu à l'accueil, puis quitte l'app.
 *
 * @param outdated pourquoi le contenu n'est pas à jour
 */
@Composable
private fun LibraryFrame(
    outdated: UserMessage?,
    doors: MenuDoors,
    content: @Composable (LibraryTab, TabContent) -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(LibraryTab.HOME) }
    val menu = rememberFocusMemory()
    var isInMenu by remember { mutableStateOf(false) }
    // Au retour d'un autre écran, la télécommande revient là où elle était : dans le menu ou sur une carte
    var leftFromMenu by rememberSaveable { mutableStateOf(false) }
    var contentTakesFocus by remember { mutableStateOf(!leftFromMenu) }
    LaunchedEffect(Unit) { if (leftFromMenu) menu.moveTo(menu.last ?: tab.name) }

    BackHandler {
        if (isInMenu) tab = LibraryTab.HOME
        menu.moveTo(tab.name)
    }
    Box(Modifier.fillMaxSize().defaultFocus { menu.focus(tab.name) }) {
        val tabs = rememberSaveableStateHolder()
        Box(Modifier.fillMaxSize().onFocusChanged { if (it.hasFocus) leftFromMenu = false }) {
            tabs.SaveableStateProvider(tab) {
                val tabContent = TabContent(
                    memory = rememberFocusMemory(),
                    takesFocus = contentTakesFocus,
                    onFocusTaken = { contentTakesFocus = false },
                    onNothingToFocus = {
                        contentTakesFocus = false
                        menu.moveTo(tab.name)
                    },
                    isFocusElsewhere = isInMenu || leftFromMenu
                )
                content(tab, tabContent)
            }
        }
        Menu(
            selected = tab,
            memory = menu,
            onSelect = { tab = it },
            doors = doors,
            onOpen = { open ->
                leftFromMenu = true
                open()
            },
            modifier = Modifier.onFocusChanged { isInMenu = it.hasFocus }
        )
        BackTwiceToQuit(enabled = isInMenu && tab == LibraryTab.HOME, Modifier.align(Alignment.BottomCenter))
        if (outdated != null) OutdatedNotice(outdated, Modifier.align(Alignment.BottomCenter))
    }
}

/** Met la liste à jour tant que la bibliothèque est à l'écran. */
@Composable
internal fun KeepUpToDate(viewModel: LibraryViewModel) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.keepUpToDate() } }
}

/** Dit, quelques secondes, que ce qui est affiché date d'une visite précédente. */
@Composable
internal fun OutdatedNotice(outdated: UserMessage, modifier: Modifier) {
    var visible by remember(outdated) { mutableStateOf(true) }
    LaunchedEffect(outdated) {
        delay(NOTICE_MS)
        visible = false
    }
    Notice(stringResource(R.string.library_outdated, outdated.text()), visible, modifier)
}

@Composable
private fun Menu(
    selected: LibraryTab,
    memory: FocusMemory,
    onSelect: (LibraryTab) -> Unit,
    doors: MenuDoors,
    onOpen: (door: () -> Unit) -> Unit,
    modifier: Modifier
) {
    Row(
        modifier = modifier
            .padding(start = ScreenEdge, end = ScreenEdge - 10.dp, top = 22.dp)
            .fillMaxWidth()
            .height(38.dp)
            // En remontant d'une rangée, on arrive sur l'onglet où l'on est, pas sur le plus proche
            .focusOnArrival(FocusDirection.Up) { memory.focus(selected.name) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Wordmark()
        Spacer(Modifier.width(18.dp))
        LibraryTab.entries.forEach { tab ->
            TvTab(
                text = stringResource(tab.label),
                selected = tab == selected,
                onClick = {
                    onSelect(tab)
                    memory.focus(tab.name)
                },
                onFocus = { onSelect(tab) },
                modifier = Modifier.focusKey(tab.name, memory)
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (doors.update != null) UpdatePill({ onOpen(doors.update) }, Modifier.focusKey(UPDATE_KEY, memory))
        }
        TvIconButton(DesignR.drawable.ic_search, stringResource(R.string.search_title), { onOpen(doors.search) }, Modifier.focusKey(SEARCH_KEY, memory))
        Spacer(Modifier.width(6.dp))
        TvIconButton(DesignR.drawable.ic_settings, stringResource(R.string.settings_title), { onOpen(doors.settings) }, Modifier.focusKey(SETTINGS_KEY, memory))
    }
}

/** Un premier Retour prévient, un second dans les 2 s quitte l'app. */
@Composable
private fun BackTwiceToQuit(enabled: Boolean, modifier: Modifier) {
    val activity = LocalActivity.current
    var warned by remember { mutableStateOf(false) }
    LaunchedEffect(warned) {
        if (warned) {
            delay(QUIT_WARNING_MS)
            warned = false
        }
    }
    BackHandler(enabled) { if (warned) activity?.finish() else warned = true }
    Notice(stringResource(R.string.home_back_to_exit), visible = warned, modifier)
}
