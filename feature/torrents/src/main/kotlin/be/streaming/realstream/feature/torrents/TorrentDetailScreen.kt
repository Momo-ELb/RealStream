package be.streaming.realstream.feature.torrents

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.component.ErrorScreen
import androidx.tv.foundation.lazy.list.TvLazyColumn
import androidx.tv.foundation.lazy.list.itemsIndexed
import be.streaming.realstream.core.designsystem.component.BackdropImage
import be.streaming.realstream.core.designsystem.component.FocusableCard
import be.streaming.realstream.core.designsystem.component.PosterImage
import be.streaming.realstream.core.designsystem.component.PrimaryButton
import be.streaming.realstream.core.designsystem.component.SecondaryButton
import be.streaming.realstream.core.designsystem.component.WatchProgressBar
import be.streaming.realstream.core.domain.model.MediaMetadata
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
                    message = state.message,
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
    onBack: () -> Unit
) {
    val videoFiles = remember(torrent.files) {
        torrent.files.filter { it.isVideo && it.selected }.sortedBy { it.name }
    }

    val playStrings = PlayStrings(
        play = stringResource(R.string.detail_play),
        rewatch = stringResource(R.string.detail_rewatch),
        resumeAt = stringResource(R.string.detail_resume),
        resumeEpisodeAt = stringResource(R.string.detail_resume_episode),
        playEpisode = stringResource(R.string.detail_play_episode),
        rewatchEpisode = stringResource(R.string.detail_rewatch_episode)
    )

    if (videoFiles.isEmpty() && torrent.files.isNotEmpty()) {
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

    val hasEpisodeList = videoFiles.size > 1

    val primaryButtonFocus = remember { FocusRequester() }
    val firstEpisodeFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { primaryButtonFocus.requestFocus() }

    val playAction = remember(videoFiles, watchHistory, metadata, playStrings) {
        computeSmartPlayAction(videoFiles, torrent.links, watchHistory, metadata, playStrings)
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
                            onClick = { onPlayFile(playAction.link, playAction.title) }
                        )
                    }
                }
                SecondaryButton(text = stringResource(R.string.detail_back), onClick = onBack)
            }

            // Barre progression film (un seul fichier)
            if (!hasEpisodeList) {
                val singleLink = videoFiles.firstOrNull()
                    ?.let { torrent.links.getOrNull(it.id - 1) } ?: ""
                val progress = watchHistory[singleLink]?.progressPercent ?: 0
                if (progress in 1..94) {
                    Spacer(Modifier.height(12.dp))
                    WatchProgressBar(
                        progress = progress / 100f,
                        modifier = Modifier.fillMaxWidth(0.6f)
                    )
                }
            }

            // Infos techniques (film uniquement)
            if (!hasEpisodeList) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = torrent.filename,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatBytes(torrent.bytes)} · ${torrent.status.name.lowercase().replaceFirstChar { it.uppercase() }}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall
                )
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
                TvLazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    itemsIndexed(videoFiles) { index, file ->
                        val link = torrent.links.getOrNull(file.id - 1) ?: ""
                        val history = watchHistory[link]
                        val itemModifier = if (index == 0) {
                            Modifier
                                .focusRequester(firstEpisodeFocus)
                                .focusProperties { up = primaryButtonFocus }
                        } else {
                            Modifier.focusProperties { up = primaryButtonFocus }
                        }
                        EpisodeRow(
                            file = file,
                            watchHistory = history,
                            onPlay = { onPlayFile(link, file.name) },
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
    val parts = buildList {
        metadata.releaseYear?.let { add(it.toString()) }
        (metadata as? MediaMetadata.Movie)?.runtimeMinutes?.let { add(formatRuntime(it)) }
        metadata.rating?.let { add("★ ${"%.1f".format(it)}") }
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
                    text = formatBytes(file.bytes),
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
    videoFiles: List<TorrentFile>,
    links: List<String>,
    watchHistory: Map<String, WatchHistory?>,
    metadata: MediaMetadata?,
    strings: PlayStrings
): PlayAction? {
    if (videoFiles.isEmpty()) return null

    val isSeries = videoFiles.size > 1 || metadata is MediaMetadata.TvShow

    if (!isSeries) {
        val file = videoFiles.first()
        val link = links.getOrNull(file.id - 1) ?: return null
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
    val inProgress = videoFiles.firstOrNull { file ->
        val link = links.getOrNull(file.id - 1) ?: return@firstOrNull false
        (watchHistory[link]?.progressPercent ?: 0) in 5..94
    }
    if (inProgress != null) {
        val link = links.getOrNull(inProgress.id - 1) ?: return null
        val history = watchHistory[link]
        return PlayAction(
            label = strings.resumeEpisodeAt.format(
                extractEpisodeLabel(inProgress.name),
                formatDuration(history?.positionMs ?: 0)
            ),
            link = link,
            title = inProgress.name,
            canRestart = true
        )
    }

    val lastDoneIndex = videoFiles.indexOfLast { file ->
        val link = links.getOrNull(file.id - 1) ?: return@indexOfLast false
        watchHistory[link]?.isFinished == true
    }
    val allWatched = lastDoneIndex == videoFiles.size - 1
    val nextFile = when {
        lastDoneIndex < 0 -> videoFiles.first()
        !allWatched -> videoFiles[lastDoneIndex + 1]
        else -> videoFiles.first()
    }
    val link = links.getOrNull(nextFile.id - 1) ?: return null
    return PlayAction(
        label = if (allWatched) strings.rewatchEpisode.format(extractEpisodeLabel(nextFile.name))
                else strings.playEpisode.format(extractEpisodeLabel(nextFile.name)),
        link = link,
        title = nextFile.name,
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

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> "%.1f Go".format(bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> "%.0f Mo".format(bytes / 1_048_576.0)
    else -> "%.0f Ko".format(bytes / 1024.0)
}
