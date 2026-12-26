package be.streaming.realstream.feature.torrents.touch

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.streaming.realstream.core.designsystem.component.Backdrop
import be.streaming.realstream.core.designsystem.component.FittingTitle
import be.streaming.realstream.core.designsystem.component.TopImage
import be.streaming.realstream.core.designsystem.component.TouchButton
import be.streaming.realstream.core.designsystem.component.TouchIconButton
import be.streaming.realstream.core.designsystem.component.WatchProgressBar
import be.streaming.realstream.core.designsystem.component.Wordmark
import be.streaming.realstream.core.designsystem.device.TouchWindow
import be.streaming.realstream.core.designsystem.device.touchWindow
import be.streaming.realstream.core.designsystem.text.remainingText
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Slate
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.feature.torrents.Library
import be.streaming.realstream.feature.torrents.PosterCard
import be.streaming.realstream.feature.torrents.R
import be.streaming.realstream.feature.torrents.StartedCard
import be.streaming.realstream.feature.torrents.StartedTitle
import be.streaming.realstream.feature.torrents.TitleActions
import be.streaming.realstream.feature.torrents.displayName
import be.streaming.realstream.feature.torrents.playText
import be.streaming.realstream.feature.torrents.titleInfos
import be.streaming.realstream.core.designsystem.R as DesignR

/** Le titre mis en avant : celui qu'on regardait, sinon le dernier arrivé. */
private class Featured(val title: LibraryTitle, val started: StartedTitle?)

/** Accueil : un titre en grand, puis les autres titres commencés, les derniers ajouts et les séries. */
@Composable
internal fun HomePage(
    library: Library,
    metadata: Map<String, MediaMetadata>,
    actions: TitleActions,
    onOpenSettings: () -> Unit,
    onScrolled: (Boolean) -> Unit
) {
    val window = touchWindow()
    val list = rememberLazyListState()
    ReportScroll(list, onScrolled)
    val featured = library.started.firstOrNull()?.let { Featured(it.title, it) } ?: Featured(library.recent.first(), started = null)
    val others = library.started.drop(1)

    LazyColumn(state = list, contentPadding = PaddingValues(bottom = window.bottomSpace())) {
        item(key = "une") {
            LaunchedEffect(featured.title.filename) { actions.requestMetadata(featured.title) }
            val fiche = metadata[featured.title.filename]
            if (window.isTablet) TabletFeatured(featured, fiche, actions, window) else PhoneFeatured(featured, fiche, actions, onOpenSettings)
        }
        row(R.string.home_continue, others, { it.title.key }, window) { started ->
            StartedCard(
                started = started,
                metadata = metadata[started.title.filename],
                onResume = { actions.resume(started) },
                onOptions = { actions.showOptions(started.title) },
                onDisplayed = { actions.requestMetadata(started.title) },
                modifier = Modifier.size(if (window.isTablet) DpSize(288.dp, 162.dp) else DpSize(236.dp, 133.dp))
            )
        }
        row(R.string.home_recent, library.recent, { it.key }, window) { Poster(it, metadata, actions, window) }
        row(R.string.tab_shows, library.recentShows, { it.key }, window) { Poster(it, metadata, actions, window) }
    }
}

private fun <T> LazyListScope.row(
    @StringRes label: Int,
    elements: List<T>,
    key: (T) -> String,
    window: TouchWindow,
    card: @Composable (T) -> Unit
) {
    if (elements.isEmpty()) return
    item(key = label) {
        Column {
            Text(
                text = stringResource(label),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = window.edge, end = window.edge, top = 30.dp, bottom = 14.dp).semantics { heading() }
            )
            LazyRow(contentPadding = PaddingValues(horizontal = window.edge), horizontalArrangement = Arrangement.spacedBy(window.gap)) {
                items(elements, key) { card(it) }
            }
        }
    }
}

@Composable
private fun Poster(title: LibraryTitle, metadata: Map<String, MediaMetadata>, actions: TitleActions, window: TouchWindow) = PosterCard(
    title = title,
    metadata = metadata[title.filename],
    onOpen = { actions.open(title) },
    onOptions = { actions.showOptions(title) },
    onDisplayed = { actions.requestMetadata(title) },
    modifier = Modifier.size(if (window.isTablet) DpSize(152.dp, 228.dp) else DpSize(116.dp, 174.dp))
)

/** Sur un téléphone, l'image occupe le haut de l'écran et le titre se pose dessus. */
@Composable
private fun PhoneFeatured(featured: Featured, metadata: MediaMetadata?, actions: TitleActions, onOpenSettings: () -> Unit) {
    // Sur un petit téléphone, on doit deviner la première rangée
    val height = (LocalConfiguration.current.screenHeightDp * 0.66f).dp.coerceIn(400.dp, 560.dp)
    Box {
        TopImage(metadata?.backdropUrl, Modifier.fillMaxWidth().height(height - 100.dp))
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = height),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(Modifier.statusBarsPadding().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Wordmark(size = 20.sp)
                Spacer(Modifier.weight(1f))
                TouchIconButton(DesignR.drawable.ic_settings, stringResource(R.string.settings_title), onOpenSettings, Modifier.offset(x = 8.dp))
            }
            Column(Modifier.padding(top = 40.dp)) {
                FittingTitle(featured.title.displayName(metadata), MaterialTheme.typography.displayLarge, smallest = 26, maxLines = 3)
                Infos(titleInfos(featured.title, metadata, featured.started), Modifier.padding(top = 10.dp))
                featured.started?.let { Progress(it.history, Modifier.padding(top = 16.dp)) }
                PhoneActions(featured, actions, Modifier.padding(top = 18.dp))
            }
        }
    }
}

/** Couchée, une tablette a la composition du téléviseur, l'image à droite des textes. Debout, l'image est au-dessus, comme sur une fiche. */
@Composable
private fun TabletFeatured(featured: Featured, metadata: MediaMetadata?, actions: TitleActions, window: TouchWindow) {
    val isWide = window == TouchWindow.WIDE_TABLET
    Box(Modifier.fillMaxWidth()) {
        if (isWide) Backdrop(metadata?.backdropUrl, Modifier.align(Alignment.TopEnd).fillMaxWidth(0.766f).aspectRatio(16 / 9f))
        else TopImage(metadata?.backdropUrl, Modifier.fillMaxWidth().height(TabletImageHeight))
        val top = if (isWide) statusBarHeight() + TabletMenuHeight + 24.dp else TabletImageHeight - TitleOverImage
        Column(Modifier.padding(start = window.edge, end = window.edge, top = top)) {
            FittingTitle(
                text = featured.title.displayName(metadata),
                style = MaterialTheme.typography.displayLarge,
                smallest = 32,
                maxLines = 2,
                modifier = Modifier.widthIn(max = TextWidth)
            )
            Infos(titleInfos(featured.title, metadata, featured.started), Modifier.padding(top = 14.dp))
            metadata?.overview?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Mist,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 12.dp).widthIn(max = 500.dp)
                )
            }
            featured.started?.let { Progress(it.history, Modifier.padding(top = 20.dp).widthIn(max = 320.dp)) }
            TabletActions(featured, actions, Modifier.padding(top = 22.dp))
        }
    }
}

/** Ce qu'il reste à voir, et où on en est. */
@Composable
internal fun Progress(history: WatchHistory, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(remainingText(history.remainingMs), style = MaterialTheme.typography.bodySmall)
        WatchProgressBar(history.progressPercent / 100f)
    }
}

/** Reprendre, ou ouvrir la fiche si rien n'est commencé ; le menu a le reste. */
@Composable
private fun PhoneActions(featured: Featured, actions: TitleActions, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (featured.started != null) Resume(featured.started, actions, Modifier.weight(1f))
        else OpenDetails(featured, actions, Modifier.weight(1f))
        MoreActions(featured, actions)
    }
}

@Composable
private fun TabletActions(featured: Featured, actions: TitleActions, modifier: Modifier) {
    FlowRow(modifier, Arrangement.spacedBy(12.dp), Arrangement.spacedBy(10.dp)) {
        if (featured.started != null) Resume(featured.started, actions)
        OpenDetails(featured, actions)
        MoreActions(featured, actions)
    }
}

@Composable
private fun Resume(started: StartedTitle, actions: TitleActions, modifier: Modifier = Modifier) =
    TouchButton(playText(started.history), { actions.resume(started) }, modifier, DesignR.drawable.ic_play, main = true)

@Composable
private fun OpenDetails(featured: Featured, actions: TitleActions, modifier: Modifier = Modifier) = TouchButton(
    text = stringResource(R.string.open_details),
    onClick = { actions.open(featured.title) },
    modifier = modifier,
    icon = DesignR.drawable.ic_info,
    main = featured.started == null
)

@Composable
private fun MoreActions(featured: Featured, actions: TitleActions) = TouchIconButton(
    icon = DesignR.drawable.ic_more,
    description = stringResource(R.string.options),
    onClick = { actions.showOptions(featured.title) },
    background = Slate,
    size = 52.dp
)
