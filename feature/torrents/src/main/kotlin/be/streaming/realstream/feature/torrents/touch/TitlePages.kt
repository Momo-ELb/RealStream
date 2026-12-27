package be.streaming.realstream.feature.torrents.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.component.Backdrop
import be.streaming.realstream.core.designsystem.component.FittingTitle
import be.streaming.realstream.core.designsystem.component.ImageVeil
import be.streaming.realstream.core.designsystem.component.TopImage
import be.streaming.realstream.core.designsystem.component.TouchButton
import be.streaming.realstream.core.designsystem.component.TouchIconButton
import be.streaming.realstream.core.designsystem.component.TouchTab
import be.streaming.realstream.core.designsystem.component.edgeFocus
import be.streaming.realstream.core.designsystem.device.TouchWindow
import be.streaming.realstream.core.designsystem.device.touchWindow
import be.streaming.realstream.core.designsystem.text.positionText
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Panel
import be.streaming.realstream.core.domain.library.Video
import be.streaming.realstream.core.domain.model.EpisodeMetadata
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.feature.torrents.Arriving
import be.streaming.realstream.feature.torrents.DetailMenu
import be.streaming.realstream.feature.torrents.DetailUiState
import be.streaming.realstream.feature.torrents.DetailViewModel
import be.streaming.realstream.feature.torrents.EpisodeImage
import be.streaming.realstream.feature.torrents.EpisodeNote
import be.streaming.realstream.feature.torrents.EpisodeUi
import be.streaming.realstream.feature.torrents.OTHER_VIDEOS
import be.streaming.realstream.feature.torrents.R
import be.streaming.realstream.feature.torrents.ShowActions
import be.streaming.realstream.feature.torrents.WatchedMark
import be.streaming.realstream.feature.torrents.displayName
import be.streaming.realstream.feature.torrents.episodeUi
import be.streaming.realstream.feature.torrents.fileInfos
import be.streaming.realstream.feature.torrents.pageMenu
import be.streaming.realstream.feature.torrents.playText
import be.streaming.realstream.feature.torrents.seasonText
import be.streaming.realstream.feature.torrents.titleInfos
import kotlinx.coroutines.launch
import be.streaming.realstream.core.designsystem.R as DesignR

/** Hauteur de ce qui reste en haut d'une fiche, sous l'heure et la batterie. */
private val PageBarHeight = 64.dp

/** Fiche d'un film. Couchée, une tablette montre l'image à droite des textes, comme un téléviseur ; sinon elle est au-dessus. */
@Composable
internal fun MoviePage(
    state: DetailUiState.Ready,
    metadata: MediaMetadata?,
    viewModel: DetailViewModel,
    onPlay: (Video) -> Unit,
    onOptions: () -> Unit,
    onBack: () -> Unit
) {
    val window = touchWindow()
    val isWide = window == TouchWindow.WIDE_TABLET
    val video = state.videos.firstOrNull()
    val history = video?.let { state.history[it.link] }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val image = if (window.isTablet) TabletImageHeight else 300.dp
    val titleTop = if (isWide) 150.dp else image - TitleOverImage

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
            if (isWide) Backdrop(metadata?.backdropUrl, Modifier.align(Alignment.TopEnd).fillMaxWidth(0.766f).aspectRatio(16 / 9f))
            else TopImage(metadata?.backdropUrl, Modifier.fillMaxWidth().height(image))
            Column(Modifier.padding(start = window.edge, end = window.edge, top = titleTop, bottom = window.bottomSpace())) {
                Title(state, metadata, window)
                Infos(titleInfos(state.title, metadata, withQuality = false, genres = 2), Modifier.padding(top = 12.dp), rated = metadata)
                if (history?.isInProgress == true) Progress(history, Modifier.padding(top = 18.dp).widthIn(max = if (window.isTablet) 320.dp else TextWidth))
                if (history?.isFinished == true) WatchedMark(Modifier.padding(top = 18.dp))
                if (!state.title.isReady) Arriving(state.title)
                Buttons(window) { width ->
                    if (video != null) {
                        TouchButton(playText(history), { onPlay(video) }, width, DesignR.drawable.ic_play, main = true)
                        if (history?.isInProgress == true) {
                            TouchButton(
                                text = stringResource(R.string.restart),
                                icon = DesignR.drawable.ic_restart,
                                modifier = width,
                                onClick = {
                                    scope.launch {
                                        viewModel.forgetPosition(video)
                                        onPlay(video)
                                    }
                                }
                            )
                        }
                    }
                    if (isWide) FavoriteButton(state.isFavorite, viewModel::toggleFavorite)
                }
                metadata?.overview?.let {
                    Text(it, Modifier.padding(top = 22.dp).widthIn(max = TextWidth), Mist, style = MaterialTheme.typography.bodyMedium)
                }
                FlowRow(Modifier.padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    fileInfos(state.title, video).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Mist) }
                }
            }
        }
        PageBar(
            name = state.title.displayName(metadata),
            titleTop = titleTop,
            scrolled = { scroll.value },
            isFavorite = state.isFavorite.takeIf { !isWide },
            onBack = onBack,
            onToggleFavorite = viewModel::toggleFavorite,
            onOptions = onOptions.takeIf { video != null }
        )
    }
}

/** Fiche d'une série : l'épisode à regarder, puis la liste. Couchée, une tablette met la liste à côté. */
@Composable
internal fun ShowPage(
    state: DetailUiState.Ready,
    metadata: MediaMetadata?,
    episodes: Map<Int, List<EpisodeMetadata>>,
    actions: ShowActions,
    onBack: () -> Unit
) {
    val window = touchWindow()
    val next = state.next?.video ?: return
    val seasons = remember(state.videos) { state.videos.groupBy { it.season ?: OTHER_VIDEOS } }
    var season by rememberSaveable { mutableIntStateOf(next.season ?: OTHER_VIDEOS) }
    // Au retour du lecteur, l'épisode à regarder peut être dans la saison suivante
    var previousNext by rememberSaveable { mutableStateOf(next.link) }
    LaunchedEffect(next.link) {
        if (next.link == previousNext) return@LaunchedEffect
        previousNext = next.link
        season = next.season ?: OTHER_VIDEOS
    }
    LaunchedEffect(season) { if (season != OTHER_VIDEOS) actions.requestSeason(season) }
    val onOptions = { actions.showOptions(state.pageMenu) }

    val videos = seasons[season] ?: seasons.values.first()
    val fiches = episodes[season].orEmpty().associateBy { it.number }

    fun LazyListScope.episodeRows() = items(videos, key = { it.link }) { video ->
        val episode = episodeUi(video, video.episode?.let(fiches::get), state.history[video.link])
        EpisodeRow(episode, isNext = video.link == next.link, window, { actions.play(video) }, { actions.showOptions(DetailMenu.Episode(video)) })
    }

    @Composable
    fun Heading(modifier: Modifier) = Column(modifier) {
        Title(state, metadata, window)
        Infos(titleInfos(state.title, metadata), Modifier.padding(top = 12.dp), rated = metadata)
        if (window.isTablet) {
            metadata?.overview?.let {
                Text(it, Modifier.padding(top = 14.dp).widthIn(max = TextWidth), Mist, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Buttons(window) { width ->
            TouchButton(nextText(next, state.history[next.link]), { actions.play(next) }, width, DesignR.drawable.ic_play, main = true)
            if (window == TouchWindow.WIDE_TABLET) FavoriteButton(state.isFavorite, actions.toggleFavorite)
        }
    }

    @Composable
    fun Seasons(modifier: Modifier) = SeasonTabs(seasons.keys.toList(), season, { season = it }, modifier)

    if (window == TouchWindow.WIDE_TABLET) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(0.46f).fillMaxHeight()) {
                val scroll = rememberScrollState()
                val titleTop = 316.dp
                Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
                    TopImage(metadata?.backdropUrl, Modifier.fillMaxWidth().height(420.dp), fadesAtEnd = true)
                    Heading(Modifier.padding(start = window.edge, end = 40.dp, top = titleTop, bottom = window.bottomSpace()))
                }
                PageBar(state.title.displayName(metadata), titleTop, { scroll.value }, isFavorite = null, onBack, actions.toggleFavorite, onOptions)
            }
            Column(Modifier.weight(0.54f).statusBarsPadding().padding(top = 16.dp)) {
                Seasons(Modifier.padding(start = 12.dp, end = 40.dp))
                // L'épisode à regarder se voit tout de suite, même s'il est le quinzième
                val list = key(season) { rememberLazyListState(videos.indexOfFirst { it.link == next.link }.coerceAtLeast(0)) }
                LazyColumn(state = list, contentPadding = PaddingValues(end = 40.dp, top = 8.dp, bottom = window.bottomSpace())) { episodeRows() }
            }
        }
        return
    }
    val list = rememberLazyListState()
    val image = if (window.isTablet) TabletImageHeight else 236.dp
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = list, contentPadding = PaddingValues(bottom = window.bottomSpace())) {
            item(key = "titre") {
                Box {
                    TopImage(metadata?.backdropUrl, Modifier.fillMaxWidth().height(image))
                    Heading(Modifier.padding(start = window.edge, end = window.edge, top = image - TitleOverImage))
                }
            }
            item(key = "saisons") { Seasons(Modifier.padding(horizontal = window.edge - 12.dp, vertical = 8.dp)) }
            episodeRows()
        }
        PageBar(
            name = state.title.displayName(metadata),
            titleTop = image - TitleOverImage,
            scrolled = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset else Int.MAX_VALUE },
            isFavorite = state.isFavorite,
            onBack = onBack,
            onToggleFavorite = actions.toggleFavorite,
            onOptions = onOptions
        )
    }
}

@Composable
private fun Title(state: DetailUiState.Ready, metadata: MediaMetadata?, window: TouchWindow) {
    val style = if (window.isTablet) MaterialTheme.typography.displayLarge else MaterialTheme.typography.displayMedium
    FittingTitle(state.title.displayName(metadata), style, smallest = 26, maxLines = 3, Modifier.widthIn(max = TextWidth))
}

/** Boutons d'une fiche : l'un sous l'autre et sur toute la largeur d'un téléphone, à la suite sur une tablette. */
@Composable
private fun Buttons(window: TouchWindow, buttons: @Composable (width: Modifier) -> Unit) = FlowRow(
    modifier = Modifier.padding(top = 20.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
) { buttons(if (window.isTablet) Modifier else Modifier.fillMaxWidth()) }

@Composable
private fun FavoriteButton(isFavorite: Boolean, onToggle: () -> Unit) = TouchButton(
    text = stringResource(if (isFavorite) R.string.favorite_remove else R.string.favorite_add),
    icon = if (isFavorite) DesignR.drawable.ic_star_filled else DesignR.drawable.ic_star,
    onClick = onToggle
)

/**
 * Retour et favori, qui restent là quand on descend dans la page : posés sur l'image, puis, dès que le titre passe dessous, sur une
 * barre qui le rappelle.
 *
 * @param titleTop où le titre est écrit, depuis le haut de la page
 * @param scrolled de combien de pixels la page a défilé
 * @param isFavorite null quand la page a déjà un bouton pour les favoris
 * @param onOptions null s'il n'y a encore rien à lire
 */
@Composable
private fun PageBar(
    name: String,
    titleTop: Dp,
    scrolled: () -> Int,
    isFavorite: Boolean?,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOptions: (() -> Unit)?
) {
    val limit = with(LocalDensity.current) { (titleTop - statusBarHeight() - PageBarHeight).roundToPx() }
    val isOverText by remember(limit) { derivedStateOf { scrolled() > limit } }
    val isScrolled by remember { derivedStateOf { scrolled() > 0 } }
    val veil = if (isOverText) Color.Transparent else ImageVeil
    StatusBarVeil(isScrolled && !isOverText)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isOverText) Panel else Color.Transparent)
            .statusBarsPadding()
            .height(PageBarHeight)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TouchIconButton(DesignR.drawable.ic_back, stringResource(DesignR.string.error_back), onBack, background = veil)
        Text(
            text = if (isOverText) name else "",
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).clearAndSetSemantics {} // c'est déjà le titre de la page
        )
        if (isFavorite != null) {
            TouchIconButton(
                icon = if (isFavorite) DesignR.drawable.ic_star_filled else DesignR.drawable.ic_star,
                description = stringResource(if (isFavorite) R.string.favorite_remove else R.string.favorite_add),
                onClick = onToggleFavorite,
                background = veil
            )
        }
        if (onOptions != null) TouchIconButton(DesignR.drawable.ic_more, stringResource(R.string.options), onOptions, background = veil)
    }
}

/** « Reprendre l'épisode 4 à 30:12 », ou « Reprendre à 30:12 » pour une vidéo sans numéro. */
@Composable
private fun nextText(video: Video, history: WatchHistory?): String {
    val episode = video.episode ?: return playText(history)
    return when {
        history?.isInProgress == true -> stringResource(R.string.episode_resume_at, episode, positionText(history.positionMs))
        history?.isFinished == true -> stringResource(R.string.episode_play_again, episode)
        else -> stringResource(R.string.episode_play, episode)
    }
}

@Composable
private fun SeasonTabs(seasons: List<Int>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    if (seasons.size > 1) {
        Row(modifier.horizontalScroll(rememberScrollState()).selectableGroup()) {
            seasons.forEach { TouchTab(seasonText(it), it == selected, { onSelect(it) }) }
        }
    } else if (selected != OTHER_VIDEOS) {
        val style = MaterialTheme.typography.titleMedium
        Text(seasonText(selected), modifier.padding(horizontal = 12.dp, vertical = 8.dp).semantics { heading() }, style = style)
    }
}

/** @param isNext l'épisode à regarder : il se détache, avec les traits du logo sur le bord */
@Composable
private fun EpisodeRow(episode: EpisodeUi, isNext: Boolean, window: TouchWindow, onPlay: () -> Unit, onOptions: () -> Unit) {
    val options = stringResource(R.string.options)
    // À côté du résumé, chaque ligne est une carte ; seule, la liste va d'un bord à l'autre
    val isCard = window == TouchWindow.WIDE_TABLET
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .edgeFocus(isNext)
            .clip(if (isCard) RoundedCornerShape(18.dp) else RectangleShape)
            .then(if (isNext) Modifier.background(Panel) else Modifier)
            .combinedClickable(
                onClickLabel = episode.action,
                role = Role.Button,
                onLongClickLabel = options,
                onLongClick = onOptions,
                onClick = onPlay
            )
            // « … » a déjà sa marge
            .padding(start = if (isCard) 24.dp else window.edge, end = if (isCard) 12.dp else window.edge - 12.dp)
            .padding(vertical = if (window.isTablet) 12.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (window.isTablet) 20.dp else 14.dp)
    ) {
        EpisodeImage(episode, Modifier.size(if (window.isTablet) DpSize(200.dp, 113.dp) else DpSize(128.dp, 72.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val style = if (window.isTablet) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium
            Text(episode.shortName, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
            EpisodeNote(episode)
            if (window.isTablet && episode.summary != null) {
                Text(episode.summary, style = MaterialTheme.typography.bodySmall, color = Mist, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        TouchIconButton(DesignR.drawable.ic_more, "$options, ${episode.shortName}", onOptions)
    }
}
