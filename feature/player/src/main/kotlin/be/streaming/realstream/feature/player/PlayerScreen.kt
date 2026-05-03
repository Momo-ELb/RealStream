package be.streaming.realstream.feature.player

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import be.streaming.realstream.core.designsystem.component.PrimaryButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

private const val PROGRESS_TICK_MS = 10_000L

/**
 * MediaCodecSelector qui mappe Dolby Vision → HEVC quand aucun décodeur DV n'est disponible.
 * Couvre DV Profile 8 (hev1.08.06), dont la base layer HEVC est décodable sur tout hardware HEVC.
 * Profile 5 (pur DV, pas de base layer) reste non lisible sans hardware DV — rien à faire.
 */
private fun buildHdrAwareCodecSelector(): MediaCodecSelector =
    MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
        // DV Profile 8 (hev1.08.xx) : base layer HEVC décodable sans hardware DV.
        // On substitue TOUJOURS HEVC pour DV — couvre les cas où le décodeur DV
        // existe mais renvoie NO_EXCEEDS_CAPABILITIES (émulateur, hardware limité).
        // Si le device a un vrai décodeur DV hardware, setEnableDecoderFallback
        // tentera HEVC en second recours de toute façon.
        if (mimeType == MimeTypes.VIDEO_DOLBY_VISION) {
            try {
                MediaCodecUtil.getDecoderInfos(MimeTypes.VIDEO_H265, requiresSecureDecoder, requiresTunnelingDecoder)
            } catch (_: MediaCodecUtil.DecoderQueryException) { emptyList() }
        } else {
            try {
                MediaCodecUtil.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
            } catch (_: MediaCodecUtil.DecoderQueryException) { emptyList() }
        }
    }

private fun buildExoPlayer(context: android.content.Context): ExoPlayer {
    val trackSelector = DefaultTrackSelector(context).apply {
        setParameters(
            buildUponParameters()
                // Accepte des pistes de MIME types différents (utile si la source propose
                // plusieurs représentations HDR10/DV du même contenu)
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
        )
    }
    return ExoPlayer.Builder(context)
        .setRenderersFactory(
            DefaultRenderersFactory(context)
                .setEnableDecoderFallback(true)
                .setMediaCodecSelector(buildHdrAwareCodecSelector())
        )
        .setTrackSelector(trackSelector)
        .build()
}

@Composable
fun PlayerScreen(
    torrentLink: String,
    title: String,
    onBack: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val streamUrl by viewModel.streamUrl.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Double-back pour quitter — actif uniquement pendant la lecture
    val isPlaying = uiState is PlayerUiState.Ready || uiState is PlayerUiState.Idle
    var showExitHint by remember { mutableStateOf(false) }

    LaunchedEffect(showExitHint) {
        if (showExitHint) {
            delay(2_000)
            showExitHint = false
        }
    }

    BackHandler(enabled = isPlaying) {
        if (showExitHint) onBack() else showExitHint = true
    }

    val exoPlayer = remember {
        buildExoPlayer(context).apply {
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) viewModel.onPlaybackEnded()
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    viewModel.onPlaybackError(error.message ?: "Erreur de lecture")
                }
            })
        }
    }

    LaunchedEffect(Unit) { viewModel.loadStream(torrentLink, title) }

    LaunchedEffect(streamUrl) {
        streamUrl?.let { url ->
            exoPlayer.setMediaItem(MediaItem.fromUri(url))
            exoPlayer.prepare()
            // Reprend à la position sauvegardée si Ready en a fourni une
            val resumeMs = (uiState as? PlayerUiState.Ready)?.resumePositionMs ?: 0L
            if (resumeMs > 0L) exoPlayer.seekTo(resumeMs)
            exoPlayer.play()
        }
    }

    LaunchedEffect(uiState) {
        if (uiState is PlayerUiState.Ended) onBack()
    }

    // Sauvegarde périodique de la position pour reprise ultérieure
    LaunchedEffect(streamUrl) {
        if (streamUrl == null) return@LaunchedEffect
        while (true) {
            delay(PROGRESS_TICK_MS)
            val pos = exoPlayer.currentPosition
            val dur = exoPlayer.duration.takeIf { it > 0 } ?: continue
            viewModel.onProgressTick(
                positionMs = pos,
                durationMs = dur,
                filename = title,
                torrentId = ""
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            // Sauvegarde finale au unmount (quitte avant la fin de la vidéo)
            val pos = exoPlayer.currentPosition
            val dur = exoPlayer.duration
            if (pos > 0 && dur > 0) {
                viewModel.onProgressTick(pos, dur, title, "")
            }
            exoPlayer.release()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (val state = uiState) {

            is PlayerUiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Chargement de « ${state.title} »…",
                        color = MaterialTheme.colorScheme.onBackground,
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }
            is PlayerUiState.Ready, is PlayerUiState.Idle -> {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                // Banner discret en haut si reprise possible — bouton Recommencer
                val resumeMs = (state as? PlayerUiState.Ready)?.resumePositionMs ?: 0L
                if (resumeMs > 0L) {
                    ResumeBanner(
                        resumeMs = resumeMs,
                        onRestart = {
                            viewModel.restartFromBeginning()
                            exoPlayer.seekTo(0L)
                        }
                    )
                }
            }
            is PlayerUiState.Error -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        if (state.canRetry) {
                            Spacer(modifier = Modifier.padding(16.dp))
                            PrimaryButton(
                                text = "Réessayer",
                                onClick = { viewModel.retry(torrentLink, title) }
                            )
                        }
                    }
                }
            }
            else -> Unit
        }

        // Bannière double-back (par-dessus le player)
        AnimatedVisibility(
            visible = showExitHint,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            ExitHintBanner("Appuyez à nouveau sur Retour pour quitter la lecture")
        }
    }
}

@Composable
private fun ExitHintBanner(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 48.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .background(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 24.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun ResumeBanner(resumeMs: Long, onRestart: () -> Unit) {
    val mins = resumeMs / 60_000
    val secs = (resumeMs % 60_000) / 1000
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
            .background(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                shape = RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Reprise à %d:%02d".format(mins, secs),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f)
        )
        PrimaryButton(text = "Recommencer", onClick = onRestart)
    }
}
