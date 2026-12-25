package be.streaming.realstream.feature.torrents

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.component.ErrorScreen
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import be.streaming.realstream.core.designsystem.component.BackdropImage
import be.streaming.realstream.core.designsystem.component.FocusableCard
import be.streaming.realstream.core.designsystem.component.PosterImage
import be.streaming.realstream.core.designsystem.component.PrimaryButton
import be.streaming.realstream.core.designsystem.component.SecondaryButton
import be.streaming.realstream.core.designsystem.component.WatchProgressBar
import be.streaming.realstream.core.designsystem.text.appLocale
import be.streaming.realstream.core.designsystem.text.text
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.PlayableFile
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentFile
import be.streaming.realstream.core.domain.model.WatchHistory

@Composable
fun TorrentDetailScreen(
    torrentId: String,
    onPlayFile: (link: String, title: String, torrentId: String) -> Unit,
    onBack: () -> Unit,
    viewModel: TorrentsViewModel = hiltViewModel()
) {
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val metadata by viewModel.detailMetadata.collectAsStateWithLifecycle()
    val watchHistory by viewModel.detailWatchHistory.collectAsStateWithLifecycle()

    LaunchedEffect(torrentId) { viewModel.loadTorrentDetail(torrentId) }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val state = detailState) {
            is TorrentDetailUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.detail_loading),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            is TorrentDetailUiState.Error -> {
                ErrorScreen(
                    message = state.message.text(),
                    onSecondaryAction = onBack
                )
            }
            is TorrentDetailUiState.Success -> {
                BackdropImage(
                    backdropUrl = metadata?.backdropUrl,
                    modifier = Modifier.fillMaxSize()
                )
                DetailSuccessLayout(
                    torrent = state.torrent,
                    metadata = metadata,
                    watchHistory = watchHistory,
                    onPlayFile = { link, title -> onPlayFile(link, title, state.torrent.id) },
                    onRestart = { link, title ->
                        viewModel.restart(link) { onPlayFile(link, title, state.torrent.id) }
                    },
                    onBack = onBack
                )
            }
        }
    }
}

internal data class PlayStrings(
    val play: String,
    val rewatch: String,
    val resumeAt: String,           // contains %s for duration
    val resumeEpisodeAt: String,    // contains %1$s (episode) and %2$s (time)
    val playEpisode: String,        // contains %s for episode label
    val rewatchEpisode: String      // contains %s for episode label
)

@Composable
private fun DetailSuccessLayout(
    torrent: Torrent,
    metadata: MediaMetadata?,
    watchHistory: Map<String, WatchHistory?>,
    onPlayFile: (link: String, title: String) -> Unit,
    onRestart: (link: String, title: String) -> Unit,
    onBack: () -> Unit
) {
    val videos = remember(torrent) { torrent.videos }

    val playStrings = PlayStrings(
        play = stringResource(R.string.detail_play),
        rewatch = stringResource(R.string.detail_rewatch),
        resumeAt = stringResource(R.string.detail_resume),
        resumeEpisodeAt = stringResource(R.string.detail_resume_episode),
        playEpisode = stringResource(R.string.detail_play_episode),
        rewatchEpisode = stringResource(R.string.detail_rewatch_episode)
    )

    if (videos.isEmpty() && torrent.files.isNotEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = torrent.filename,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.detail_no_video),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(24.dp))
                SecondaryButton(text = stringResource(R.string.detail_back), onClick = onBack)
            }
        }
        return
    }

    val hasEpisodeList = videos.size > 1

    val primaryButtonFocus = remember { FocusRequester() }
    val firstEpisodeFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { primaryButtonFocus.requestFocus() }

    val playAction = remember(videos, watchHistory, metadata, playStrings) {
        computeSmartPlayAction(videos, watchHistory, metadata, playStrings)
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 48.dp, vertical = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(40.dp)
    ) {
        // Poster (160×240)
        PosterImage(
            posterUrl = metadata?.posterUrl,
            fallbackText = torrent.filename,
            modifier = Modifier
                .width(160.dp)
                .height(240.dp)
        )

        // Info + boutons + épisodes
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {

            Text(
                text = metadata?.title ?: torrent.filename,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.displayMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))

            MetaInfoRow(metadata)

            if (metadata?.genres?.isNotEmpty() == true) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = metadata.genres.joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleMedium
                )
            }

            metadata?.overview?.let { overview ->
                Spacer(Modifier.height(12.dp))
                Text(
                    text = overview,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(20.dp))

            // Boutons d'action
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (playAction != null) {
                    PrimaryButton(
                        text = playAction.label,
                        onClick = { onPlayFile(playAction.link, playAction.title) },
                        modifier = Modifier
                            .focusRequester(primaryButtonFocus)
                            .focusProperties { if (hasEpisodeList) down = firstEpisodeFocus }
                    )
                    if (playAction.canRestart) {
                        SecondaryButton(
                            text = stringResource(R.string.detail_restart),
                            onClick = { onRestart(playAction.link, playAction.title) }
                        )
                    }
                }
                SecondaryButton(text = stringResource(R.string.detail_back), onClick = onBack)
            }

            // Barre progression film (un seul fichier)
            if (!hasEpisodeList) {
                val progress = videos.firstOrNull()?.let { watchHistory[it.link]?.progressPercent } ?: 0
                if (progress in 1..94) {
                    Spacer(Modifier.height(12.dp))
                    WatchProgressBar(
                        progress = progress / 100f,
                        modifier = Modifier.fillMaxWidth(0.6f)
                    )
                }
            }


            // Liste épisodes (série / multi-fichiers)
            if (hasEpisodeList) {
                Spacer(Modifier.height(24.dp))
                Text(
                    text = stringResource(R.string.detail_episodes),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    itemsIndexed(videos) { index, video ->
                        // Seul le premier remonte au bouton : ailleurs, ↑ va à l'épisode précédent.
                        val itemModifier = if (index == 0) {
                            Modifier
                                .focusRequester(firstEpisodeFocus)
                                .focusProperties { up = primaryButtonFocus }
                        } else {
                            Modifier
                        }
                        EpisodeRow(
                            file = video.file,
                            watchHistory = watchHistory[video.link],
                            onPlay = { onPlayFile(video.link, video.file.name) },
                            modifier = itemModifier
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaInfoRow(metadata: MediaMetadata?) {
    if (metadata == null) return
    val locale = appLocale()
    val parts = buildList {
        metadata.releaseYear?.let { add(it.toString()) }
        (metadata as? MediaMetadata.Movie)?.runtimeMinutes?.let { add(formatRuntime(it)) }
        metadata.rating?.let { add("★ ${"%.1f".format(locale, it)}") }
    }
    if (parts.isEmpty()) return
    Text(
        text = parts.joinToString(" · "),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.titleMedium
    )
}

@Composable
private fun EpisodeRow(
    file: TorrentFile,
    watchHistory: WatchHistory?,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progressPercent = watchHistory?.progressPercent ?: 0
    val isFinished = watchHistory?.isFinished == true
    val episodeLabel = extractEpisodeLabel(file.name)

    FocusableCard(onClick = onPlay, modifier = modifier) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = episodeLabel,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.width(72.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = Formatter.formatShortFileSize(LocalContext.current, file.bytes),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall
                )
                if (progressPercent in 1..94) {
                    Spacer(Modifier.height(4.dp))
                    WatchProgressBar(
                        progress = progressPercent / 100f,
                        modifier = Modifier.fillMaxWidth(0.4f),
                        height = 3.dp
                    )
                }
            }
            when {
                isFinished -> Text(
                    text = stringResource(R.string.detail_watched),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall
                )
                progressPercent in 5..94 -> Text(
                    text = stringResource(R.string.detail_in_progress),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

// ── Helpers ───────────────────────────────────────────────────────────────────

internal data class PlayAction(
    val label: String,
    val link: String,
    val title: String,
    val canRestart: Boolean
)

internal fun computeSmartPlayAction(
    videos: List<PlayableFile>,
    watchHistory: Map<String, WatchHistory?>,
    metadata: MediaMetadata?,
    strings: PlayStrings
): PlayAction? {
    if (videos.isEmpty()) return null

    val isSeries = videos.size > 1 || metadata is MediaMetadata.TvShow

    if (!isSeries) {
        val (file, link) = videos.first()
        val history = watchHistory[link]
        val displayTitle = metadata?.title ?: file.name
        return when {
            history == null || history.progressPercent < 5 ->
                PlayAction(strings.play, link, displayTitle, canRestart = false)
            history.isFinished ->
                PlayAction(strings.rewatch, link, displayTitle, canRestart = false)
            else ->
                PlayAction(
                    strings.resumeAt.format(formatDuration(history.positionMs)),
                    link, displayTitle, canRestart = true
                )
        }
    }

    // Série — trouver l'épisode courant
    val inProgress = videos.firstOrNull { (watchHistory[it.link]?.progressPercent ?: 0) in 5..94 }
    if (inProgress != null) {
        return PlayAction(
            label = strings.resumeEpisodeAt.format(
                extractEpisodeLabel(inProgress.file.name),
                formatDuration(watchHistory[inProgress.link]?.positionMs ?: 0)
            ),
            link = inProgress.link,
            title = inProgress.file.name,
            canRestart = true
        )
    }

    // Le dernier épisode vu désigne le suivant ; -1 (rien de vu) désigne donc le premier.
    val lastDoneIndex = videos.indexOfLast { watchHistory[it.link]?.isFinished == true }
    val allWatched = lastDoneIndex == videos.lastIndex
    val next = if (allWatched) videos.first() else videos[lastDoneIndex + 1]
    val label = if (allWatched) strings.rewatchEpisode else strings.playEpisode
    return PlayAction(
        label = label.format(extractEpisodeLabel(next.file.name)),
        link = next.link,
        title = next.file.name,
        canRestart = false
    )
}

internal fun extractEpisodeLabel(filename: String): String {
    val match = Regex("S(\\d{1,2})E(\\d{1,2})", RegexOption.IGNORE_CASE).find(filename)
    return if (match != null) {
        "S${match.groupValues[1].padStart(2, '0')}E${match.groupValues[2].padStart(2, '0')}"
    } else {
        filename.substringBeforeLast(".")
    }
}

internal fun formatDuration(positionMs: Long): String {
    val total = positionMs / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private fun formatRuntime(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}h${"${m}".padStart(2, '0')}" else "${m}min"
}

