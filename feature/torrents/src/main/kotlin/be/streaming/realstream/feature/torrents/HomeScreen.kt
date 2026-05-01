package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.tv.foundation.lazy.list.TvLazyRow
import be.streaming.realstream.core.designsystem.component.FocusableCard
import be.streaming.realstream.core.designsystem.theme.Info
import be.streaming.realstream.core.designsystem.theme.Success
import be.streaming.realstream.core.designsystem.theme.Warning
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentStatus

@Composable
fun HomeScreen(
    onTorrentSelected: (String) -> Unit,
    viewModel: TorrentsViewModel = hiltViewModel()
) {
    val torrents = viewModel.torrentsPager.collectAsLazyPagingItems()
    val username by viewModel.username.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 48.dp, top = 32.dp)
    ) {
        Text(
            text = "RealStream",
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.displayMedium
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (username != null) "Connecté : $username" else "Mes torrents",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(32.dp))

        when {
            torrents.loadState.refresh is LoadState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Chargement…",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            torrents.loadState.refresh is LoadState.Error -> {
                val err = (torrents.loadState.refresh as LoadState.Error).error.message
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Erreur : $err",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            torrents.itemCount == 0 -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Aucun torrent trouvé",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            else -> {
                TvLazyRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(end = 48.dp)
                ) {
                    items(torrents.itemCount) { index ->
                        val torrent = torrents[index]
                        if (torrent != null) {
                            TorrentCard(
                                torrent = torrent,
                                onClick = { onTorrentSelected(torrent.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TorrentCard(
    torrent: Torrent,
    onClick: () -> Unit
) {
    FocusableCard(
        onClick = onClick,
        modifier = Modifier.size(width = 240.dp, height = 160.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(torrent.status)
                    Spacer(modifier = Modifier.width(8.dp))
                    if (torrent.status == TorrentStatus.DOWNLOADING) {
                        Text(
                            text = "${torrent.progress}%",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = torrent.filename,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = formatBytes(torrent.bytes),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

@Composable
private fun StatusBadge(status: TorrentStatus) {
    val (label, color) = when (status) {
        TorrentStatus.DOWNLOADED -> "Prêt" to Success
        TorrentStatus.DOWNLOADING -> "En cours" to Info
        TorrentStatus.ERROR, TorrentStatus.DEAD, TorrentStatus.VIRUS ->
            "Erreur" to MaterialTheme.colorScheme.error
        else -> "En attente" to Warning
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.2f))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes >= 1_073_741_824 -> "%.1f Go".format(bytes / 1_073_741_824.0)
        bytes >= 1_048_576 -> "%.0f Mo".format(bytes / 1_048_576.0)
        else -> "%.0f Ko".format(bytes / 1024.0)
    }
}
