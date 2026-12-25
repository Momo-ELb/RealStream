@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import be.streaming.realstream.core.designsystem.component.ErrorScreen
import be.streaming.realstream.core.designsystem.text.appLocale
import be.streaming.realstream.core.designsystem.text.text
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val PROGRESS_TICK_MS = 10_000L

@Composable
fun PlayerScreen(
    torrentLink: String,
    title: String,
    onBack: () -> Unit,
    torrentId: String = "",
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentTitle by viewModel.currentTitle.collectAsStateWithLifecycle()
    val hasPreviousEpisode by viewModel.hasPreviousEpisode.collectAsStateWithLifecycle()
    val hasNextEpisode by viewModel.hasNextEpisode.collectAsStateWithLifecycle()

    var tracks by remember { mutableStateOf(Tracks.EMPTY) }
    var keepScreenOn by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(false) }
    var openPanel by remember { mutableStateOf<TrackPanelTarget?>(null) }
    val locale = appLocale()
    val audioTracks = remember(tracks, locale) { tracks.audioTracks(locale) }
    val subtitleTracks = remember(tracks, locale) { tracks.subtitleTracks(locale) }

    val player = rememberPlayer(
        viewModel = viewModel,
        onTracks = { tracks = it },
        onPlaying = { keepScreenOn = it }
    )
    PlaybackEffects(player, viewModel)

    LaunchedEffect(Unit) { viewModel.loadStream(torrentLink, title) }
    LaunchedEffect(torrentId, torrentLink) { viewModel.loadEpisodeContext(torrentId, torrentLink) }
    LaunchedEffect(uiState) { if (uiState is PlayerUiState.Ended) onBack() }

    // Avant le changement d'écran : le son s'arrête tout de suite, et la fiche lit une position à jour.
    fun leave() {
        player.pause()
        viewModel.onProgressTick(player.currentPosition, player.duration)
        onBack()
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (val state = uiState) {
            is PlayerUiState.Loading -> Text(
                text = stringResource(R.string.player_loading, state.title),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.align(Alignment.Center)
            )
            is PlayerUiState.Ready -> VideoView(
                player = player,
                controls = PlayerControls(
                    title = currentTitle.ifBlank { title },
                    hasPreviousEpisode = hasPreviousEpisode,
                    hasNextEpisode = hasNextEpisode,
                    hasSubtitles = subtitleTracks.isNotEmpty(),
                    subtitlesOn = subtitleTracks.any { it.isSelected },
                    soundOff = audioTracks.isNotEmpty() && audioTracks.none { it.isSelected }
                ),
                actions = PlayerActions(
                    restart = { viewModel.restartFromBeginning(); player.seekTo(0L) },
                    previousEpisode = viewModel::navigateToPreviousEpisode,
                    nextEpisode = viewModel::navigateToNextEpisode,
                    showTracks = { openPanel = it },
                    onControlsVisibility = { controlsVisible = it }
                ),
                keepScreenOn = keepScreenOn,
                modifier = Modifier.fillMaxSize()
            )
            is PlayerUiState.Error -> ErrorScreen(
                message = state.message.text(),
                onPrimaryAction = if (state.canRetry) viewModel::retry else null,
                onSecondaryAction = onBack
            )
            is PlayerUiState.Idle, is PlayerUiState.Ended -> Unit
        }

        val watching = uiState is PlayerUiState.Ready
        if (watching && controlsVisible || uiState is PlayerUiState.Loading) Clock(Modifier.align(Alignment.TopEnd))
        if (watching) BackTwiceToExit(onExit = ::leave, Modifier.align(Alignment.BottomCenter))
    }

    when (openPanel) {
        TrackPanelTarget.AUDIO -> TrackPanel(
            title = stringResource(R.string.player_panel_audio),
            options = trackOptions(stringResource(R.string.player_audio_disable), audioTracks) { player.selectAudio(it) },
            onDismiss = { openPanel = null }
        )
        TrackPanelTarget.SUBTITLE -> TrackPanel(
            title = stringResource(R.string.player_panel_subtitles),
            options = trackOptions(stringResource(R.string.player_subtitles_off), subtitleTracks) {
                player.selectSubtitles(it)
                viewModel.saveSubtitleLanguage(it?.language)
            },
            onDismiss = { openPanel = null }
        )
        null -> Unit
    }
}

/** « Désactivé », puis chaque piste ; [select] reçoit null pour le premier choix. */
@Composable
private fun trackOptions(off: String, tracks: List<TrackInfo>, select: (TrackInfo?) -> Unit): List<TrackOption> =
    listOf(TrackOption(off, tracks.none { it.isSelected }) { select(null) }) +
        tracks.mapIndexed { index, track ->
            val name = track.name ?: stringResource(R.string.player_track_number, index + 1)
            TrackOption(name, track.isSelected) { select(track) }
        }

/** ExoPlayer de l'écran, libéré quand on le quitte. */
@Composable
private fun rememberPlayer(
    viewModel: PlayerViewModel,
    onTracks: (Tracks) -> Unit,
    onPlaying: (Boolean) -> Unit
): ExoPlayer {
    val context = LocalContext.current
    val player = remember {
        buildExoPlayer(context).apply {
            addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    val loadedOrLoading = player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING
                    onPlaying(player.playWhenReady && loadedOrLoading)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) viewModel.onPlaybackEnded(duration)
                }

                override fun onPlayerError(error: PlaybackException) = viewModel.onPlaybackError(error.errorCode)

                override fun onTracksChanged(tracks: Tracks) = onTracks(tracks)
            })
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    return player
}

@Composable
private fun PlaybackEffects(player: ExoPlayer, viewModel: PlayerViewModel) {
    val streamUrl by viewModel.streamUrl.collectAsStateWithLifecycle()
    val subtitleLanguage by viewModel.preferredSubtitleLanguage.collectAsStateWithLifecycle()

    fun saveProgress() = viewModel.onProgressTick(player.currentPosition, player.duration)

    // Langue de sous-titres choisie lors d'une lecture précédente
    LaunchedEffect(subtitleLanguage) {
        val language = subtitleLanguage ?: return@LaunchedEffect
        player.trackSelectionParameters =
            player.trackSelectionParameters.buildUpon().setPreferredTextLanguage(language).build()
    }

    LaunchedEffect(streamUrl) {
        val url = streamUrl
        if (url == null) {
            // Un autre épisode se charge : le précédent s'arrête, on n'entend pas la suite sous l'écran d'attente.
            player.stop()
            player.clearMediaItems()
            return@LaunchedEffect
        }
        // Lue dans le ViewModel : la copie de l'écran (uiState) peut avoir une image de retard et reprendre à 0.
        val resumeMs = (viewModel.uiState.value as? PlayerUiState.Ready)?.resumePositionMs ?: 0L
        player.setMediaItem(MediaItem.fromUri(url), resumeMs)
        player.prepare()
        player.play()
        while (true) {
            delay(PROGRESS_TICK_MS)
            if (player.isPlaying) saveProgress() // en pause ou en arrière-plan, rien n'est regardé : la date de lecture ne bouge pas
        }
    }

    // Touche Accueil, autre app, veille : la lecture s'arrête, enregistre sa position et rend le décodeur. Au retour, elle
    // attend en pause au même endroit. Une vidéo en erreur n'est pas relancée : c'est le rôle de « Réessayer ».
    LifecycleStartEffect(player) {
        val stopped = player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0
        if (stopped && player.playerError == null) player.prepare()
        onStopOrDispose {
            saveProgress()
            player.pause()
            player.stop()
        }
    }
}

/** L'heure, affichée avec les commandes : fixe pendant tout le film, elle marquerait un écran OLED. */
@Composable
private fun Clock(modifier: Modifier) {
    var time by remember { mutableStateOf(formatClock()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            time = formatClock()
        }
    }
    Text(
        text = time,
        color = Color.White,
        fontSize = 18.sp,
        modifier = modifier.padding(top = 16.dp, end = 24.dp)
    )
}

private fun formatClock(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

/** Un premier Retour prévient, un second dans les 2 s quitte le lecteur. */
@Composable
private fun BackTwiceToExit(onExit: () -> Unit, modifier: Modifier) {
    var warned by remember { mutableStateOf(false) }
    BackHandler { if (warned) onExit() else warned = true }
    LaunchedEffect(warned) {
        if (warned) {
            delay(2_000)
            warned = false
        }
    }
    AnimatedVisibility(visible = warned, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 48.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.player_back_to_exit),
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
}
