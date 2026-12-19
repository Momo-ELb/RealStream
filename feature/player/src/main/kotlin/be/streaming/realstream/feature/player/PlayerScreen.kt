@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package be.streaming.realstream.feature.player

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.content.res.ColorStateList
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import be.streaming.realstream.core.designsystem.component.ErrorScreen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import be.streaming.realstream.feature.player.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import be.streaming.realstream.core.designsystem.component.FocusableCard
import kotlinx.coroutines.delay
import java.util.Locale

private const val PROGRESS_TICK_MS = 10_000L

enum class TrackPanelTarget { AUDIO, SUBTITLE }

data class TrackInfo(
    val mediaTrackGroup: TrackGroup,
    val trackIndex: Int,
    val label: String,
    val isSelected: Boolean,
    val language: String?
)

private fun Tracks.audioTracks(): List<TrackInfo> =
    groups.flatMap { group ->
        if (group.type != C.TRACK_TYPE_AUDIO) return@flatMap emptyList()
        (0 until group.length)
            .filter { group.isTrackSupported(it) }
            .map { i ->
                val fmt = group.getTrackFormat(i)
                val lang = fmt.language?.let {
                    runCatching { Locale.forLanguageTag(it).getDisplayLanguage(Locale.FRENCH) }.getOrDefault(it)
                }
                val label = lang?.takeIf { it.isNotBlank() } ?: fmt.label ?: "Audio ${i + 1}"
                TrackInfo(group.mediaTrackGroup, i, label, group.isTrackSelected(i), fmt.language)
            }
    }

private fun Tracks.subtitleTracks(): List<TrackInfo> =
    groups.flatMap { group ->
        if (group.type != C.TRACK_TYPE_TEXT) return@flatMap emptyList()
        (0 until group.length)
            .filter { group.isTrackSupported(it) }
            .map { i ->
                val fmt = group.getTrackFormat(i)
                val lang = fmt.language?.let {
                    runCatching { Locale.forLanguageTag(it).getDisplayLanguage(Locale.FRENCH) }.getOrDefault(it)
                }
                val label = lang?.takeIf { it.isNotBlank() } ?: fmt.label ?: "Sous-titres ${i + 1}"
                TrackInfo(group.mediaTrackGroup, i, label, group.isTrackSelected(i), fmt.language)
            }
    }

private fun buildHdrAwareCodecSelector(): MediaCodecSelector =
    MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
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
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .setMaxAudioChannelCount(8)
                .setTunnelingEnabled(true)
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
    torrentId: String = "",
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val streamUrl by viewModel.streamUrl.collectAsStateWithLifecycle()
    val hasPreviousEpisode by viewModel.hasPreviousEpisode.collectAsStateWithLifecycle()
    val hasNextEpisode by viewModel.hasNextEpisode.collectAsStateWithLifecycle()
    val currentTitle by viewModel.currentTitle.collectAsStateWithLifecycle()
    val preferredSubtitleLanguage by viewModel.preferredSubtitleLanguage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val genericPlaybackError = stringResource(R.string.player_error_generic)

    val isPlaying = uiState is PlayerUiState.Ready || uiState is PlayerUiState.Idle
    var showExitHint by remember { mutableStateOf(false) }
    var showTrackPanel by remember { mutableStateOf(false) }
    var trackPanelTarget by remember { mutableStateOf(TrackPanelTarget.AUDIO) }
    var audioTracks by remember { mutableStateOf<List<TrackInfo>>(emptyList()) }
    var subtitleTracks by remember { mutableStateOf<List<TrackInfo>>(emptyList()) }
    var subtitlesActive by remember { mutableStateOf(false) }
    var audioDisabled by remember { mutableStateOf(false) }
    var controllerVisible by remember { mutableStateOf(false) }
    var clockTime by remember { mutableStateOf(formatClock()) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            clockTime = formatClock()
        }
    }

    LaunchedEffect(showExitHint) {
        if (showExitHint) {
            delay(2_000)
            showExitHint = false
        }
    }

    BackHandler(enabled = isPlaying) {
        if (showTrackPanel) { showTrackPanel = false; return@BackHandler }
        if (showExitHint) onBack() else showExitHint = true
    }

    val exoPlayer = remember {
        buildExoPlayer(context).apply {
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) viewModel.onPlaybackEnded()
                }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    viewModel.onPlaybackError(error.message ?: genericPlaybackError)
                }
                override fun onTracksChanged(tracks: Tracks) {
                    audioTracks = tracks.audioTracks()
                    subtitleTracks = tracks.subtitleTracks()
                    subtitlesActive = tracks.subtitleTracks().any { it.isSelected }
                }
            })
        }
    }

    // Auto-apply saved subtitle language when a new stream is ready
    LaunchedEffect(streamUrl, preferredSubtitleLanguage) {
        val lang = preferredSubtitleLanguage ?: return@LaunchedEffect
        if (streamUrl == null) return@LaunchedEffect
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setPreferredTextLanguage(lang)
            .build()
    }

    LaunchedEffect(Unit) { viewModel.loadStream(torrentLink, title) }

    LaunchedEffect(torrentId, torrentLink) {
        viewModel.loadEpisodeContext(torrentId, torrentLink)
    }

    LaunchedEffect(streamUrl) {
        streamUrl?.let { url ->
            exoPlayer.setMediaItem(MediaItem.fromUri(url))
            exoPlayer.prepare()
            val resumeMs = (uiState as? PlayerUiState.Ready)?.resumePositionMs ?: 0L
            if (resumeMs > 0L) exoPlayer.seekTo(resumeMs)
            exoPlayer.play()
        }
    }

    LaunchedEffect(uiState) {
        if (uiState is PlayerUiState.Ended) onBack()
    }

    LaunchedEffect(streamUrl) {
        if (streamUrl == null) return@LaunchedEffect
        while (true) {
            delay(PROGRESS_TICK_MS)
            val pos = exoPlayer.currentPosition
            val dur = exoPlayer.duration.takeIf { it > 0 } ?: continue
            viewModel.onProgressTick(positionMs = pos, durationMs = dur, filename = title, torrentId = "")
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val pos = exoPlayer.currentPosition
            val dur = exoPlayer.duration
            if (pos > 0 && dur > 0) viewModel.onProgressTick(pos, dur, title, "")
            exoPlayer.release()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onKeyEvent { keyEvent ->
                playerViewRef?.dispatchKeyEvent(keyEvent.nativeKeyEvent) ?: false
            }
    ) {

        // System clock — always visible, top-right corner
        Text(
            text = clockTime,
            color = Color.White,
            fontSize = 18.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 16.dp, end = 24.dp)
        )

        when (val state = uiState) {
            is PlayerUiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.player_loading, state.title),
                        color = MaterialTheme.colorScheme.onBackground,
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }
            is PlayerUiState.Ready, is PlayerUiState.Idle -> {
                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.player_view, null) as PlayerView).apply {
                            player = exoPlayer
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setControllerVisibilityListener(
                                PlayerView.ControllerVisibilityListener { visibility ->
                                    controllerVisible = (visibility == View.VISIBLE)
                                }
                            )
                            playerViewRef = this
                            requestFocus()
                        }
                    },
                    update = { playerView ->
                        // Affiche le titre courant — se met à jour lors de la navigation entre épisodes
                        playerView.findViewById<TextView>(R.id.tv_title)?.text =
                            currentTitle.ifBlank { title }

                        // Bouton restart — recommence la lecture depuis le début
                        playerView.findViewById<ImageButton>(R.id.btn_restart)?.let { btn ->
                            btn.imageTintList = ColorStateList.valueOf(android.graphics.Color.WHITE)
                            btn.setOnClickListener {
                                viewModel.restartFromBeginning()
                                exoPlayer.seekTo(0L)
                            }
                        }

                        // Bouton audio — toujours visible, teinté gris si son désactivé
                        playerView.findViewById<ImageButton>(R.id.btn_audio)?.let { btn ->
                            val tint = if (audioDisabled) android.graphics.Color.GRAY
                                       else android.graphics.Color.WHITE
                            btn.imageTintList = ColorStateList.valueOf(tint)
                            btn.setOnClickListener {
                                trackPanelTarget = TrackPanelTarget.AUDIO
                                showTrackPanel = true
                            }
                        }

                        // Bouton sous-titres — visible uniquement si des pistes existent
                        playerView.findViewById<ImageButton>(R.id.btn_subtitle)?.let { btn ->
                            btn.visibility = if (subtitleTracks.isNotEmpty()) View.VISIBLE else View.GONE
                            btn.setImageResource(
                                if (subtitlesActive) androidx.media3.ui.R.drawable.exo_ic_subtitle_on
                                else androidx.media3.ui.R.drawable.exo_ic_subtitle_off
                            )
                            btn.imageTintList = ColorStateList.valueOf(android.graphics.Color.WHITE)
                            btn.setOnClickListener {
                                trackPanelTarget = TrackPanelTarget.SUBTITLE
                                showTrackPanel = true
                            }
                        }

                        // Bouton épisode précédent — visible si hasPreviousEpisode
                        playerView.findViewById<ImageButton>(R.id.btn_prev_ep)?.let { btn ->
                            btn.visibility = if (hasPreviousEpisode) View.VISIBLE else View.GONE
                            btn.imageTintList = ColorStateList.valueOf(android.graphics.Color.WHITE)
                            btn.setOnClickListener { viewModel.navigateToPreviousEpisode() }
                        }

                        // Bouton épisode suivant — visible si hasNextEpisode
                        playerView.findViewById<ImageButton>(R.id.btn_next_ep)?.let { btn ->
                            btn.visibility = if (hasNextEpisode) View.VISIBLE else View.GONE
                            btn.imageTintList = ColorStateList.valueOf(android.graphics.Color.WHITE)
                            btn.setOnClickListener { viewModel.navigateToNextEpisode() }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

            }
            is PlayerUiState.Error -> {
                ErrorScreen(
                    message = state.message,
                    onPrimaryAction = if (state.canRetry) {
                        { viewModel.retry(torrentLink, title) }
                    } else null,
                    onSecondaryAction = onBack
                )
            }
            else -> Unit
        }

        // Panel de sélection des pistes
        AnimatedVisibility(
            visible = showTrackPanel,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            TrackSelectorPanel(
                target = trackPanelTarget,
                audioTracks = audioTracks,
                subtitleTracks = subtitleTracks,
                subtitlesActive = subtitlesActive,
                audioDisabled = audioDisabled,
                onSelectAudio = { track ->
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                        .setOverrideForType(TrackSelectionOverride(track.mediaTrackGroup, listOf(track.trackIndex)))
                        .build()
                    audioDisabled = false
                    showTrackPanel = false
                },
                onDisableAudio = {
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                        .build()
                    audioDisabled = true
                    showTrackPanel = false
                },
                onSelectSubtitle = { track ->
                    val builder = exoPlayer.trackSelectionParameters.buildUpon()
                    if (track == null) {
                        builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .setPreferredTextLanguage(null)
                        subtitlesActive = false
                        viewModel.saveSubtitleLanguage(null)
                    } else {
                        builder.setOverrideForType(TrackSelectionOverride(track.mediaTrackGroup, listOf(track.trackIndex)))
                            .setPreferredTextLanguage(track.language)
                        subtitlesActive = true
                        viewModel.saveSubtitleLanguage(track.language)
                    }
                    exoPlayer.trackSelectionParameters = builder.build()
                    showTrackPanel = false
                },
                onDismiss = { showTrackPanel = false }
            )
        }

        AnimatedVisibility(
            visible = showExitHint,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            ExitHintBanner(stringResource(R.string.player_back_to_exit))
        }
    }
}

@Composable
private fun TrackSelectorPanel(
    target: TrackPanelTarget,
    audioTracks: List<TrackInfo>,
    subtitleTracks: List<TrackInfo>,
    subtitlesActive: Boolean,
    audioDisabled: Boolean,
    onSelectAudio: (TrackInfo) -> Unit,
    onDisableAudio: () -> Unit,
    onSelectSubtitle: (TrackInfo?) -> Unit,
    onDismiss: () -> Unit
) {
    val panelTitle = if (target == TrackPanelTarget.AUDIO) stringResource(R.string.player_panel_audio) else stringResource(R.string.player_panel_subtitles)
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .widthIn(min = 240.dp, max = 320.dp)
            .background(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                shape = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp)
            )
            .padding(24.dp)
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            Text(
                text = panelTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(16.dp))

            when (target) {
                TrackPanelTarget.AUDIO -> {
                    TrackOptionItem(
                        label = stringResource(R.string.player_audio_disable),
                        selected = audioDisabled,
                        onClick = onDisableAudio
                    )
                    audioTracks.forEach { track ->
                        TrackOptionItem(
                            label = track.label,
                            selected = !audioDisabled && track.isSelected,
                            onClick = { onSelectAudio(track) }
                        )
                    }
                }
                TrackPanelTarget.SUBTITLE -> {
                    TrackOptionItem(
                        label = stringResource(R.string.player_subtitles_off),
                        selected = !subtitlesActive,
                        onClick = { onSelectSubtitle(null) }
                    )
                    subtitleTracks.forEach { track ->
                        TrackOptionItem(
                            label = track.label,
                            selected = subtitlesActive && track.isSelected,
                            onClick = { onSelectSubtitle(track) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            FocusableCard(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.player_close),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun TrackSection(title: String, content: @Composable () -> Unit) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))
    content()
}

@Composable
private fun TrackOptionItem(label: String, selected: Boolean, onClick: () -> Unit) {
    FocusableCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (selected) "●" else "○",
                color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
            )
        }
    }
    Spacer(Modifier.height(4.dp))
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

private fun formatClock(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
