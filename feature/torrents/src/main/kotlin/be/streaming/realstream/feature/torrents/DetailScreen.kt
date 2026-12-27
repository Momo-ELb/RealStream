package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.component.Backdrop
import be.streaming.realstream.core.designsystem.component.ErrorScreen
import be.streaming.realstream.core.designsystem.component.FittingTitle
import be.streaming.realstream.core.designsystem.component.LoadingScreen
import be.streaming.realstream.core.designsystem.component.MessageAction
import be.streaming.realstream.core.designsystem.component.MessageScreen
import be.streaming.realstream.core.designsystem.component.TvButton
import be.streaming.realstream.core.designsystem.component.TvRoundButton
import be.streaming.realstream.core.designsystem.component.WatchProgressBar
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.text.remainingText
import be.streaming.realstream.core.designsystem.theme.Chalk
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.library.Video
import be.streaming.realstream.core.domain.library.VideoQuality
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.feature.torrents.touch.MoviePage
import be.streaming.realstream.feature.torrents.touch.ShowPage
import kotlinx.coroutines.launch
import be.streaming.realstream.core.designsystem.R as DesignR

/** Fiche d'un film ou d'une série, sur tous les appareils. */
@Composable
fun DetailScreen(
    torrentId: String,
    onPlay: (link: String, title: String, torrentId: String) -> Unit,
    onBack: () -> Unit,
    viewModel: DetailViewModel = hiltViewModel()
) {
    LaunchedEffect(torrentId) { viewModel.open(torrentId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val metadata by viewModel.metadata.collectAsStateWithLifecycle()

    when (val shown = state) {
        is DetailUiState.Loading -> LoadingScreen(stringResource(R.string.detail_loading))
        is DetailUiState.Failed -> ErrorScreen(shown.message, onRetry = viewModel::retry, onBack = onBack)
        is DetailUiState.Ready -> {
            val isTelevision = LocalIsTelevision.current
            val episodes by viewModel.episodes.collectAsStateWithLifecycle()
            var menu by remember { mutableStateOf<DetailMenu?>(null) }
            fun play(video: Video) = onPlay(video.link, shown.title.name, video.torrentId)
            when {
                shown.title.isReady && shown.videos.isEmpty() -> MessageScreen(
                    title = stringResource(R.string.no_video),
                    advice = stringResource(R.string.no_video_advice),
                    actions = listOf(
                        MessageAction(stringResource(DesignR.string.error_back), onClick = onBack),
                        MessageAction(stringResource(R.string.delete), DesignR.drawable.ic_delete) { viewModel.deleter.ask(shown.title) }
                    )
                )
                // Un film découpé en plusieurs fichiers se parcourt comme une saison
                shown.title is LibraryTitle.Show && shown.title.isReady || shown.videos.size > 1 -> {
                    val actions = ShowActions(viewModel::requestSeason, ::play, viewModel::toggleFavorite, showOptions = { menu = it })
                    if (isTelevision) ShowDetail(shown, metadata, episodes, actions) else ShowPage(shown, metadata, episodes, actions, onBack)
                }
                isTelevision -> MovieDetail(shown, metadata, viewModel, ::play, onOptions = { menu = DetailMenu.Movie })
                else -> MoviePage(shown, metadata, viewModel, ::play, onOptions = { menu = DetailMenu.Movie }, onBack)
            }
            menu?.let { DetailOptions(it, shown, metadata, episodes, viewModel, ::play, onDismiss = { menu = null }) }
            DeletionDialogs(viewModel.deleter, metadata = { metadata }, onDeleted = onBack)
        }
    }
}

/** Ce qu'on peut faire depuis la fiche d'une série. */
internal class ShowActions(
    val requestSeason: (Int) -> Unit,
    val play: (Video) -> Unit,
    val toggleFavorite: () -> Unit,
    val showOptions: (DetailMenu) -> Unit
)

@Composable
private fun MovieDetail(
    state: DetailUiState.Ready,
    metadata: MediaMetadata?,
    viewModel: DetailViewModel,
    onPlay: (Video) -> Unit,
    onOptions: () -> Unit
) {
    val title = state.title
    val video = state.videos.firstOrNull()
    val history = video?.let { state.history[it.link] }
    val scope = rememberCoroutineScope()
    val mainAction = remember { FocusRequester() }
    LaunchedEffect(video == null) { mainAction.requestFocus() }

    Box(Modifier.fillMaxSize()) {
        Backdrop(metadata?.backdropUrl, Modifier.align(Alignment.TopEnd).size(780.dp, 439.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(start = ScreenEdge, end = ScreenEdge, bottom = 36.dp)) {
            FittingTitle(
                text = title.displayName(metadata),
                style = MaterialTheme.typography.displayLarge,
                smallest = 34,
                maxLines = 2,
                modifier = Modifier.widthIn(max = 470.dp)
            )
            val infos = titleInfos(title, metadata, withQuality = false, genres = 2)
            if (infos.isNotEmpty()) {
                Row(Modifier.padding(top = 17.dp), horizontalArrangement = Arrangement.spacedBy(17.dp)) {
                    infos.forEach { Info(it) }
                    Rating(metadata)
                }
            }
            metadata?.overview?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Mist,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 14.dp).width(400.dp)
                )
            }
            if (history?.isInProgress == true) {
                Text(remainingText(history.remainingMs), Modifier.padding(top = 22.dp), style = MaterialTheme.typography.bodySmall)
                WatchProgressBar(history.progressPercent / 100f, Modifier.padding(top = 8.dp).width(280.dp), height = 5.dp)
            }
            if (history?.isFinished == true) WatchedMark(Modifier.padding(top = 22.dp))
            if (!title.isReady) Arriving(title)

            Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (video != null) {
                    TvButton(playText(history), { onPlay(video) }, Modifier.focusRequester(mainAction), DesignR.drawable.ic_play)
                    if (history?.isInProgress == true) {
                        TvButton(
                            text = stringResource(R.string.restart),
                            icon = DesignR.drawable.ic_restart,
                            onClick = {
                                scope.launch {
                                    viewModel.forgetPosition(video)
                                    onPlay(video)
                                }
                            }
                        )
                    }
                }
                TvButton(
                    text = stringResource(if (state.isFavorite) R.string.favorite_on else R.string.favorite_add),
                    icon = if (state.isFavorite) DesignR.drawable.ic_star_filled else DesignR.drawable.ic_star,
                    onClick = viewModel::toggleFavorite,
                    modifier = if (video == null) Modifier.focusRequester(mainAction) else Modifier
                )
                TvRoundButton(DesignR.drawable.ic_more, stringResource(R.string.options), onOptions)
            }
            Row(Modifier.padding(top = 23.dp), horizontalArrangement = Arrangement.spacedBy(17.dp)) {
                fileInfos(title, video).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Mist) }
            }
        }
    }
}

/** Qualité, poids et format du fichier. */
@Composable
internal fun fileInfos(title: LibraryTitle, video: Video?): List<String> =
    listOfNotNull(VideoQuality.of(title.filename)?.label, sizeText(title.bytes), containerOf(video?.filename ?: title.filename))

/** Format du fichier (« MKV »), utile quand un appareil n'en lit pas certains. */
private fun containerOf(filename: String): String? =
    filename.substringAfterLast('.', "").uppercase().takeIf { it.length in 2..4 && it.all(Char::isLetterOrDigit) }

/** Real-Debrid télécharge encore : combien il en a, et quand on pourra regarder. */
@Composable
internal fun Arriving(title: LibraryTitle) {
    val percent = title.torrents.maxOf { it.progress }
    Text(arrivingText(percent), Modifier.padding(top = 22.dp), style = MaterialTheme.typography.bodySmall)
    WatchProgressBar(percent / 100f, Modifier.padding(top = 8.dp).width(280.dp), height = 5.dp)
    Text(
        text = stringResource(R.string.arriving_advice),
        style = MaterialTheme.typography.bodySmall,
        color = Mist,
        modifier = Modifier.padding(top = 10.dp).widthIn(max = 430.dp)
    )
}

@Composable
internal fun Info(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = Chalk, maxLines = 1)

@Composable
internal fun Rating(metadata: MediaMetadata?) {
    val rating = ratingText(metadata?.rating) ?: return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(painterResource(DesignR.drawable.ic_star_filled), contentDescription = null, tint = Chalk, modifier = Modifier.size(15.dp))
        Info(rating)
    }
}
