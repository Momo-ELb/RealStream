package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.component.ImageCard
import be.streaming.realstream.core.designsystem.component.ImageWidth
import be.streaming.realstream.core.designsystem.component.NameInsteadOfPoster
import be.streaming.realstream.core.designsystem.component.TitleImage
import be.streaming.realstream.core.designsystem.component.WatchProgressBar
import be.streaming.realstream.core.designsystem.component.atWidth
import be.streaming.realstream.core.designsystem.component.darkBottom
import be.streaming.realstream.core.designsystem.theme.Chalk
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.designsystem.R as DesignR

/**
 * Affiche d'un titre. Sans affiche, son nom et son poids ; tant qu'il n'est pas arrivé, son avancement.
 *
 * @param isNamedBelow le nom est déjà écrit sous la carte
 */
@Composable
internal fun PosterCard(
    title: LibraryTitle,
    metadata: MediaMetadata?,
    onOpen: () -> Unit,
    onOptions: () -> Unit,
    onDisplayed: () -> Unit,
    modifier: Modifier = Modifier,
    isNamedBelow: Boolean = false
) {
    LaunchedEffect(title.filename) { onDisplayed() }
    val name = title.displayName(metadata)
    ImageCard(
        onClick = onOpen,
        modifier = modifier,
        description = name,
        longClickLabel = stringResource(R.string.options),
        onLongClick = onOptions
    ) {
        TitleImage(
            url = metadata?.posterUrl?.atWidth(ImageWidth.W342),
            modifier = Modifier.fillMaxSize(),
            fallback = {
                if (isNamedBelow) {
                    if (title.isReady) NoImage() // sinon, son avancement s'écrirait par-dessus
                } else {
                    NameInsteadOfPoster(name) {
                        if (title.isReady) Text(sizeText(title.bytes), style = MaterialTheme.typography.bodySmall, color = Mist)
                    }
                }
            },
            overlay = { if (!title.isReady) ArrivalProgress(title) }
        )
    }
}

@Composable
private fun BoxScope.ArrivalProgress(title: LibraryTitle) {
    val percent = title.torrents.maxOf { it.progress }
    Column(
        modifier = Modifier.matchParentSize().darkBottom().padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)
    ) {
        Text(arrivingText(percent), style = MaterialTheme.typography.bodySmall, color = Chalk)
        WatchProgressBar(percent / 100f)
    }
}

/** Vidéo commencée : une image large, ce qu'il en reste, et où on en est. */
@Composable
internal fun StartedCard(
    started: StartedTitle,
    metadata: MediaMetadata?,
    onResume: () -> Unit,
    onOptions: () -> Unit,
    onDisplayed: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(started.title.filename) { onDisplayed() }
    ImageCard(
        onClick = onResume,
        modifier = modifier,
        longClickLabel = stringResource(R.string.options),
        onLongClick = onOptions
    ) {
        TitleImage(
            url = (metadata?.backdropUrl ?: metadata?.posterUrl)?.atWidth(ImageWidth.W500),
            modifier = Modifier.fillMaxSize(),
            overlay = {
                Column(
                    modifier = Modifier.matchParentSize().darkBottom().padding(12.dp),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = started.title.displayName(metadata),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = timeLeftText(started),
                        style = MaterialTheme.typography.bodySmall,
                        color = Chalk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 7.dp)
                    )
                    WatchProgressBar(started.history.progressPercent / 100f)
                }
            }
        )
    }
}

/** Épisode : son image, puis son nom et où on en est. */
@Composable
internal fun EpisodeCard(episode: EpisodeUi, onPlay: () -> Unit, onOptions: () -> Unit, modifier: Modifier = Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ImageCard(onPlay, modifier, episode.heading, longClickLabel = stringResource(R.string.options), onLongClick = onOptions) {
            EpisodeImage(episode, Modifier.fillMaxSize())
        }
        Column {
            Text(episode.shortName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            EpisodeNote(episode)
        }
    }
}

/** Image d'un épisode, et où on en est s'il est commencé. */
@Composable
internal fun EpisodeImage(episode: EpisodeUi, modifier: Modifier) = TitleImage(
    url = episode.imageUrl?.atWidth(ImageWidth.W500),
    modifier = modifier,
    fallback = { NoImage() },
    overlay = {
        if (episode.progress != null) {
            Column(
                modifier = Modifier.matchParentSize().darkBottom().padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.Bottom
            ) { WatchProgressBar(episode.progress) }
        }
    }
)

/** Durée, ce qu'il en reste, ou « Vu ». */
@Composable
internal fun EpisodeNote(episode: EpisodeUi) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (episode.isWatched) WatchedIcon()
        Text(episode.note, style = MaterialTheme.typography.bodySmall, color = Mist, maxLines = 1)
    }
}

/** « ✓ Vu », sur la fiche d'un film. */
@Composable
internal fun WatchedMark(modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        WatchedIcon()
        Text(stringResource(R.string.watched), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun WatchedIcon() = Icon(painterResource(DesignR.drawable.ic_check), contentDescription = null, tint = Mist, modifier = Modifier.size(16.dp))

@Composable
private fun BoxScope.NoImage() = Icon(
    painter = painterResource(DesignR.drawable.ic_film),
    contentDescription = null,
    tint = Mist,
    modifier = Modifier.align(Alignment.Center).size(48.dp)
)
