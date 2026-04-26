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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.foundation.lazy.list.TvLazyColumn
import androidx.tv.foundation.lazy.list.itemsIndexed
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

    // LaunchedEffect principal : chargement des données au montage ou changement de torrentId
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
                TorrentDetailSuccessLayout(
                    state = state,
                    onPlayFile = onPlayFile,
                    onBack = onBack
                )
            }
        }
    }
}

/**
 * Layout principal de l'état Success — extrait pour garder TorrentDetailScreen lisible.
 * Gère la navigation D-pad inter-colonnes via FocusRequester explicites (ADR-005).
 */
@Composable
private fun TorrentDetailSuccessLayout(
    state: TorrentDetailUiState.Success,
    onPlayFile: (link: String, title: String) -> Unit,
    onBack: () -> Unit
) {
    val torrent = state.torrent

    // ADR-005 : calcul de videoFiles avant les effets, car utilisé comme clé de LaunchedEffect
    val videoFiles = torrent.files.filter { it.isVideo && it.selected }

    // ADR-005 : ancres de focus inter-colonnes
    val backButtonFocus = remember { FocusRequester() }
    val firstFileFocus = remember { FocusRequester() }

    // ADR-005 : focus initial selon disponibilité des fichiers vidéo
    LaunchedEffect(videoFiles.isNotEmpty()) {
        if (videoFiles.isNotEmpty()) {
            firstFileFocus.requestFocus()
        } else {
            backButtonFocus.requestFocus()
        }
    }

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(48.dp)) {

        // ── Colonne gauche : métadonnées + bouton Retour ──────────────────────────
        Column(modifier = Modifier.width(320.dp)) {
            Text(torrent.filename, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            InfoRow("Taille", formatBytes(torrent.bytes))
            InfoRow("Statut", torrent.status.name.lowercase().replaceFirstChar { it.uppercase() })
            InfoRow("Progression", "${torrent.progress}%")
            InfoRow("Fichiers", "${torrent.files.size}")
            Spacer(Modifier.weight(1f))

            // ADR-005 : focusRequester + navigation D-pad droite vers colonne fichiers
            Button(
                onClick = onBack,
                modifier = Modifier
                    .focusRequester(backButtonFocus)
                    .focusProperties { right = firstFileFocus }
            ) {
                Text("Retour")
            }
        }

        // ── Colonne droite : liste des fichiers vidéo ─────────────────────────────
        Column(modifier = Modifier.weight(1f)) {
            Text("Fichiers disponibles", color = Color.Gray, fontSize = 18.sp)
            Spacer(Modifier.height(16.dp))

            if (videoFiles.isEmpty()) {
                Text("Aucun fichier vidéo disponible", color = Color.Gray)
            } else {
                TvLazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    // ADR-005 : itemsIndexed pour distinguer le premier item des suivants
                    itemsIndexed(videoFiles) { index, file ->
                        val itemModifier = if (index == 0) {
                            // Premier item : ancre de focus + navigation D-pad gauche vers bouton Retour
                            Modifier
                                .focusRequester(firstFileFocus)
                                .focusProperties { left = backButtonFocus }
                        } else {
                            // Items suivants : navigation D-pad gauche uniquement
                            Modifier.focusProperties { left = backButtonFocus }
                        }

                        FileRow(
                            file = file,
                            torrentLink = torrent.links.getOrNull(file.id - 1) ?: "",
                            onPlay = { link -> onPlayFile(link, file.name) },
                            modifier = itemModifier
                        )
                    }
                }
            }
        }
    }
}

/**
 * Ligne représentant un fichier vidéo dans la liste.
 *
 * @param modifier Modifier injecté par le parent pour appliquer les focusProperties ADR-005.
 */
@Composable
private fun FileRow(
    file: TorrentFile,
    torrentLink: String,
    onPlay: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(file.name, color = Color.White, fontSize = 18.sp, maxLines = 1)
            Text(formatBytes(file.bytes), color = Color.Gray, fontSize = 14.sp)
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
        Text("$label : ", color = Color.Gray, fontSize = 18.sp)
        Text(value, color = Color.White, fontSize = 18.sp)
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824 -> "%.1f Go".format(bytes / 1_073_741_824.0)
    bytes >= 1_048_576 -> "%.0f Mo".format(bytes / 1_048_576.0)
    else -> "%.0f Ko".format(bytes / 1024.0)
}
