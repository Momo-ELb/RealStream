package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.component.ImageWidth
import be.streaming.realstream.core.designsystem.component.KeyHint
import be.streaming.realstream.core.designsystem.component.SidePanel
import be.streaming.realstream.core.designsystem.component.TitleImage
import be.streaming.realstream.core.designsystem.component.TvListItem
import be.streaming.realstream.core.designsystem.component.atWidth
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.model.MediaMetadata
import kotlinx.coroutines.launch
import be.streaming.realstream.core.designsystem.R as DesignR

/** Menu d'un titre, ouvert en maintenant OK. Il agit sans quitter la liste. */
@Composable
internal fun TitleOptions(
    title: LibraryTitle,
    library: Library,
    metadata: MediaMetadata?,
    viewModel: LibraryViewModel,
    onOpenTitle: (torrentId: String) -> Unit,
    onPlay: (link: String, title: String, torrentId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val firstItem = remember { FocusRequester() }
    val started = library.started(title)
    val isFavorite = library.isFavorite(title)

    fun open() {
        onDismiss()
        onOpenTitle(title.torrents.first().id)
    }

    fun play(started: StartedTitle) {
        onDismiss()
        onPlay(started.history.fileLink, title.name, started.history.torrentId)
    }

    SidePanel(onDismiss) {
        LaunchedEffect(Unit) { firstItem.requestFocus() }
        Header(title, metadata)
        Column(Modifier.padding(top = 26.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (started != null) {
                TvListItem(playText(started.history), { play(started) }, Modifier.focusRequester(firstItem), DesignR.drawable.ic_play)
                TvListItem(
                    text = stringResource(R.string.restart),
                    icon = DesignR.drawable.ic_restart,
                    onClick = {
                        scope.launch {
                            viewModel.forgetPosition(started)
                            play(started)
                        }
                    }
                )
            } else if (title.isReady) {
                TvListItem(
                    text = stringResource(R.string.play),
                    icon = DesignR.drawable.ic_play,
                    modifier = Modifier.focusRequester(firstItem),
                    onClick = {
                        scope.launch {
                            val video = viewModel.nextVideo(title).getOrNull()?.video
                            onDismiss()
                            // Rien à lire, ou pas de réponse : la fiche dit pourquoi
                            if (video == null) onOpenTitle(title.torrents.first().id) else onPlay(video.link, title.name, video.torrentId)
                        }
                    }
                )
            }
            TvListItem(
                text = stringResource(R.string.open_details),
                icon = DesignR.drawable.ic_info,
                modifier = if (started == null && !title.isReady) Modifier.focusRequester(firstItem) else Modifier,
                onClick = ::open
            )
            TvListItem(
                text = stringResource(if (isFavorite) R.string.favorite_remove else R.string.favorite_add),
                icon = if (isFavorite) DesignR.drawable.ic_star_filled else DesignR.drawable.ic_star,
                onClick = {
                    viewModel.toggleFavorite(title)
                    onDismiss()
                }
            )
            if (started != null) {
                TvListItem(
                    text = stringResource(R.string.continue_remove),
                    icon = DesignR.drawable.ic_remove,
                    onClick = {
                        scope.launch {
                            viewModel.forgetPosition(started)
                            onDismiss()
                        }
                    }
                )
            }
        }
        Spacer(Modifier.weight(1f))
        KeyHint(stringResource(R.string.key_back), stringResource(R.string.dialog_close))
    }
}

@Composable
private fun Header(title: LibraryTitle, metadata: MediaMetadata?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        TitleImage(
            url = metadata?.posterUrl?.atWidth(ImageWidth.W342),
            modifier = Modifier.size(64.dp, 96.dp),
            fallback = {
                Icon(painterResource(DesignR.drawable.ic_film), contentDescription = null, tint = Mist, modifier = Modifier.align(Alignment.Center).size(24.dp))
            }
        )
        Column {
            Text(
                text = title.displayName(metadata),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = shortInfos(title, metadata, withSize = false),
                style = MaterialTheme.typography.bodySmall,
                color = Mist,
                modifier = Modifier.padding(top = 5.dp)
            )
        }
    }
}
