package be.streaming.realstream.feature.torrents

import androidx.annotation.DrawableRes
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
import be.streaming.realstream.core.designsystem.component.BottomSheet
import be.streaming.realstream.core.designsystem.component.ImageWidth
import be.streaming.realstream.core.designsystem.component.KeyHint
import be.streaming.realstream.core.designsystem.component.SidePanel
import be.streaming.realstream.core.designsystem.component.TitleImage
import be.streaming.realstream.core.designsystem.component.TouchListItem
import be.streaming.realstream.core.designsystem.component.TvListItem
import be.streaming.realstream.core.designsystem.component.atWidth
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.model.MediaMetadata
import kotlinx.coroutines.launch
import be.streaming.realstream.core.designsystem.R as DesignR

/** Une ligne d'un menu ; [note] dit sur quoi elle agit, quand son texte ne le dit pas. */
internal class MenuOption(val text: String, @DrawableRes val icon: Int, val note: String? = null, val onClick: () -> Unit)

/**
 * Menu « Options » d'un titre ou d'un épisode : en maintenant OK sur un téléviseur, d'un appui long au doigt, ou par « … ».
 *
 * @param options reçoit de quoi refermer le menu
 */
@Composable
internal fun OptionsMenu(
    header: @Composable (Modifier) -> Unit,
    onDismiss: () -> Unit,
    options: @Composable (close: () -> Unit) -> List<MenuOption>
) {
    if (!LocalIsTelevision.current) {
        BottomSheet(onDismiss) { close ->
            header(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 14.dp))
            options(close).forEach { TouchListItem(it.text, it.onClick, icon = it.icon, note = it.note) }
        }
        return
    }
    SidePanel(onDismiss) {
        val firstItem = remember { FocusRequester() }
        LaunchedEffect(Unit) { firstItem.requestFocus() }
        header(Modifier)
        Column(Modifier.padding(top = 26.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            options(onDismiss).forEachIndexed { index, option ->
                TvListItem(option.text, option.onClick, if (index == 0) Modifier.focusRequester(firstItem) else Modifier, option.icon, option.note)
            }
        }
        Spacer(Modifier.weight(1f))
        KeyHint(stringResource(R.string.key_back), stringResource(R.string.dialog_close))
    }
}

/** Menu d'un titre, ouvert depuis une liste : il agit sans la quitter. */
@Composable
internal fun TitleOptions(
    title: LibraryTitle,
    library: Library,
    metadata: MediaMetadata?,
    viewModel: LibraryViewModel,
    onOpenTitle: (torrentId: String) -> Unit,
    onPlay: (link: String, title: String, torrentId: String) -> Unit,
    onDismiss: () -> Unit
) = OptionsMenu(header = { TitleHeader(title, metadata, it) }, onDismiss) { close ->
    titleOptions(title, library, viewModel, onOpenTitle, onPlay, close)
}

/** Ce qu'on peut faire de [title], ce qu'on attend le plus d'abord. */
@Composable
private fun titleOptions(
    title: LibraryTitle,
    library: Library,
    viewModel: LibraryViewModel,
    onOpenTitle: (torrentId: String) -> Unit,
    onPlay: (link: String, title: String, torrentId: String) -> Unit,
    onDismiss: () -> Unit
): List<MenuOption> {
    val scope = rememberCoroutineScope()
    val started = library.started(title)
    val isFavorite = library.isFavorite(title)

    fun open() {
        onDismiss()
        onOpenTitle(title.torrents.first().id)
    }

    fun resume(started: StartedTitle) {
        onDismiss()
        onPlay(started.history.fileLink, title.name, started.history.torrentId)
    }

    fun restart(started: StartedTitle) = scope.launch {
        viewModel.forgetPosition(started)
        resume(started)
    }

    fun playNext() = scope.launch {
        val video = viewModel.nextVideo(title).getOrNull()?.video
        // Rien à lire, ou pas de réponse : la fiche dit pourquoi
        if (video == null) return@launch open()
        onDismiss()
        onPlay(video.link, title.name, video.torrentId)
    }

    fun mark(watched: Boolean) = scope.launch {
        // Sans réponse de Real-Debrid, la fiche dit pourquoi
        if (viewModel.setWatched(title, watched).isSuccess) onDismiss() else open()
    }

    fun forget(started: StartedTitle) = scope.launch {
        viewModel.forgetPosition(started)
        onDismiss()
    }

    return buildList {
        if (started != null) {
            add(MenuOption(playText(started.history), DesignR.drawable.ic_play) { resume(started) })
            add(MenuOption(stringResource(R.string.restart), DesignR.drawable.ic_restart) { restart(started) })
        } else if (title.isReady) {
            add(MenuOption(stringResource(R.string.play), DesignR.drawable.ic_play) { playNext() })
        }
        add(MenuOption(stringResource(R.string.open_details), DesignR.drawable.ic_info, onClick = ::open))
        // Une série se marque depuis sa fiche, où l'on voit ses saisons
        if (title is LibraryTitle.Movie && title.isReady) add(watchedOption(library.isWatched(title), ::mark))
        val favorite = stringResource(if (isFavorite) R.string.favorite_remove else R.string.favorite_add)
        add(
            MenuOption(favorite, if (isFavorite) DesignR.drawable.ic_star_filled else DesignR.drawable.ic_star) {
                viewModel.toggleFavorite(title)
                onDismiss()
            }
        )
        if (started != null) add(MenuOption(stringResource(R.string.continue_remove), DesignR.drawable.ic_remove) { forget(started) })
    }
}

/** « Marquer comme vu », ou « comme non vu » si c'est déjà fait. */
@Composable
internal fun watchedOption(isWatched: Boolean, mark: (watched: Boolean) -> Unit) = MenuOption(
    text = stringResource(if (isWatched) R.string.mark_unwatched else R.string.mark_watched),
    icon = DesignR.drawable.ic_watched,
    onClick = { mark(!isWatched) }
)

@Composable
internal fun TitleHeader(title: LibraryTitle, metadata: MediaMetadata?, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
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
