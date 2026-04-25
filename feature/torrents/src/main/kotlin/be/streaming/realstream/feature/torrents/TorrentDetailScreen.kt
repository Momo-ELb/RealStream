package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.foundation.lazy.list.TvLazyColumn
import androidx.tv.foundation.lazy.list.items
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import be.streaming.realstream.core.domain.model.TorrentFile

@Composable
fun TorrentDetailScreen(
    torrentId: String,
    onPlayFile: (link: String, title: String) -> Unit,
    onBack: () -> Unit,
    viewModel: TorrentsViewModel = hiltViewModel()
) {
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()

    LaunchedEffect(torrentId) { viewModel.loadTorrentDetail(torrentId) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(48.dp)
    ) {
        when (val state = detailState) {
            is TorrentDetailUiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Chargement…", color = Color.Gray, fontSize = 20.sp)
                }
            }
            is TorrentDetailUiState.Error -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(state.message, color = Color(0xFFE50914), fontSize = 18.sp)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = onBack) { Text("Retour") }
                    }
                }
            }
            is TorrentDetailUiState.Success -> {
                val torrent = state.torrent
                Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                    Column(modifier = Modifier.width(320.dp)) {
                        Text(torrent.filename, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(16.dp))
                        InfoRow("Taille", formatBytes(torrent.bytes))
                        InfoRow("Statut", torrent.status.name.lowercase().replaceFirstChar { it.uppercase() })
                        InfoRow("Progression", "${torrent.progress}%")
                        InfoRow("Fichiers", "${torrent.files.size}")
                        Spacer(Modifier.weight(1f))
                        Button(onClick = onBack) { Text("Retour") }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Fichiers disponibles", color = Color.Gray, fontSize = 16.sp)
                        Spacer(Modifier.height(16.dp))
                        val videoFiles = torrent.files.filter { it.isVideo && it.selected }
                        if (videoFiles.isEmpty()) {
                            Text("Aucun fichier vidéo disponible", color = Color.Gray)
                        } else {
                            TvLazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 32.dp)
                            ) {
                                items(videoFiles) { file ->
                                    FileRow(
                                        file = file,
                                        torrentLink = torrent.links.getOrNull(file.id - 1) ?: "",
                                        onPlay = { link -> onPlayFile(link, file.name) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileRow(file: TorrentFile, torrentLink: String, onPlay: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(file.name, color = Color.White, fontSize = 15.sp, maxLines = 1)
            Text(formatBytes(file.bytes), color = Color.Gray, fontSize = 12.sp)
        }
        Spacer(Modifier.width(16.dp))
        Button(onClick = { onPlay(torrentLink) }) {
            Text("▶ Lire")
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.padding(vertical = 4.dp)) {
        Text("$label : ", color = Color.Gray, fontSize = 15.sp)
        Text(value, color = Color.White, fontSize = 15.sp)
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824 -> "%.1f Go".format(bytes / 1_073_741_824.0)
    bytes >= 1_048_576 -> "%.0f Mo".format(bytes / 1_048_576.0)
    else -> "%.0f Ko".format(bytes / 1024.0)
}
