package be.streaming.realstream.feature.torrents.touch

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.component.EmptyLogo
import be.streaming.realstream.core.designsystem.component.ErrorScreen
import be.streaming.realstream.core.designsystem.component.LoadingScreen
import be.streaming.realstream.core.designsystem.component.MessageAction
import be.streaming.realstream.core.designsystem.component.MessageScreen
import be.streaming.realstream.core.designsystem.device.touchWindow
import be.streaming.realstream.core.designsystem.theme.Slate
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.feature.torrents.DeletionDialogs
import be.streaming.realstream.feature.torrents.KeepUpToDate
import be.streaming.realstream.feature.torrents.LibraryUiState
import be.streaming.realstream.feature.torrents.LibraryViewModel
import be.streaming.realstream.feature.torrents.OutdatedNotice
import be.streaming.realstream.feature.torrents.R
import be.streaming.realstream.feature.torrents.TitleActions
import be.streaming.realstream.feature.torrents.TitleOptions
import kotlinx.coroutines.launch
import be.streaming.realstream.core.designsystem.R as DesignR

/**
 * La bibliothèque sur un téléphone ou une tablette. Retour ramène d'abord à l'accueil.
 *
 * @param page page affichée ; elle est retenue plus haut, parce que [LibraryBar] reste affichée sous les fiches
 * @param onOpenUpdate ouvre la mise à jour qui attend ; null s'il n'y en a pas
 */
@Composable
fun TouchLibraryScreen(
    page: LibraryPage,
    onPage: (LibraryPage) -> Unit,
    onOpenTitle: (torrentId: String) -> Unit,
    onPlay: (link: String, title: String, torrentId: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpdate: (() -> Unit)? = null,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val window = touchWindow()
    val pages = rememberSaveableStateHolder()
    var isScrolled by remember { mutableStateOf(false) }
    KeepUpToDate(viewModel)
    BackHandler(enabled = page != LibraryPage.HOME) { onPage(LibraryPage.HOME) }

    Box(Modifier.fillMaxSize()) {
        when (val shown = state) {
            is LibraryUiState.Loading -> LoadingScreen(stringResource(R.string.library_opening))
            is LibraryUiState.Empty -> MessageScreen(
                title = stringResource(R.string.library_empty),
                advice = stringResource(R.string.library_empty_advice),
                actions = listOf(MessageAction(stringResource(R.string.library_refresh), DesignR.drawable.ic_refresh, viewModel::update)),
                illustration = { EmptyLogo(it) }
            )
            is LibraryUiState.Failed -> ErrorScreen(shown.message, onRetry = viewModel::update)
            is LibraryUiState.Ready -> pages.SaveableStateProvider(page) {
                val header = @Composable { PhoneHeader(onOpenSettings, onOpenUpdate) }
                Content(page, shown, viewModel, onOpenTitle, onPlay, header, onScrolled = { isScrolled = it })
            }
        }
        when {
            window.isTablet -> TabletMenu(page, window, isScrolled, onPage, onOpenSettings, onOpenUpdate)
            // Sans bibliothèque, il faut encore pouvoir se déconnecter, ou installer la version qui corrige la panne
            state is LibraryUiState.Empty || state is LibraryUiState.Failed ->
                PhoneHeader(onOpenSettings, onOpenUpdate, Modifier.padding(horizontal = window.edge))
            else -> StatusBarVeil(isScrolled)
        }
        (state as? LibraryUiState.Ready)?.outdated?.let { OutdatedNotice(it, Modifier.align(Alignment.BottomCenter)) }
    }
}

@Composable
private fun Content(
    page: LibraryPage,
    state: LibraryUiState.Ready,
    viewModel: LibraryViewModel,
    onOpenTitle: (torrentId: String) -> Unit,
    onPlay: (link: String, title: String, torrentId: String) -> Unit,
    phoneHeader: @Composable () -> Unit,
    onScrolled: (Boolean) -> Unit
) {
    val library = state.library
    val metadata by viewModel.metadata.collectAsStateWithLifecycle()
    var options by remember { mutableStateOf<LibraryTitle?>(null) }
    val actions = remember(viewModel, onOpenTitle, onPlay) {
        TitleActions(
            open = { onOpenTitle(it.torrents.first().id) },
            resume = { onPlay(it.history.fileLink, it.title.name, it.history.torrentId) },
            showOptions = { options = it },
            requestMetadata = viewModel::requestMetadata,
            requestAllMetadata = viewModel::requestAllMetadata
        )
    }
    when (page) {
        LibraryPage.HOME -> PullToUpdate(viewModel) { HomePage(library, metadata, actions, phoneHeader, onScrolled) }
        LibraryPage.SEARCH -> SearchPage(viewModel, metadata, actions, onScrolled)
        LibraryPage.MOVIES, LibraryPage.SHOWS, LibraryPage.FAVORITES -> {
            val titles = when (page) {
                LibraryPage.MOVIES -> library.movies
                LibraryPage.SHOWS -> library.shows
                else -> library.favorites
            }
            if (titles.isEmpty()) {
                LaunchedEffect(Unit) { onScrolled(false) }
                EmptyPage(page)
            } else {
                PullToUpdate(viewModel) { GridPage(page, titles, library, metadata, actions, viewModel::setSort, onScrolled) }
            }
        }
    }
    options?.let { TitleOptions(it, library, metadata[it.filename], viewModel, onOpenTitle, onPlay, onDismiss = { options = null }) }
    DeletionDialogs(viewModel.deleter, metadata = { metadata[it.filename] })
}

@Composable
private fun EmptyPage(page: LibraryPage) = MessageScreen(
    title = stringResource(
        when (page) {
            LibraryPage.SHOWS -> R.string.shows_empty
            LibraryPage.FAVORITES -> R.string.favorites_empty
            else -> R.string.movies_empty
        }
    ),
    advice = if (page == LibraryPage.FAVORITES) stringResource(R.string.favorites_empty_advice_touch) else null,
    actions = emptyList(),
    illustration = { EmptyLogo(it) }
)

/** Tirer la page vers le bas redemande la liste : un film qu'on vient d'ajouter sur real-debrid.com apparaît sans attendre. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PullToUpdate(viewModel: LibraryViewModel, content: @Composable () -> Unit) {
    var isUpdating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pull = rememberPullToRefreshState()
    val top = if (touchWindow().isTablet) TabletMenuHeight else 0.dp
    PullToRefreshBox(
        isRefreshing = isUpdating,
        onRefresh = {
            scope.launch {
                isUpdating = true
                viewModel.updateAndWait()
                isUpdating = false
            }
        },
        state = pull,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pull,
                isRefreshing = isUpdating,
                containerColor = Slate,
                color = Color.White,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = top)
            )
        }
    ) { content() }
}
