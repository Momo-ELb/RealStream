@file:OptIn(UnstableApi::class)

package be.streaming.realstream.feature.player

import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import be.streaming.realstream.core.designsystem.component.ErrorScreen
import be.streaming.realstream.core.designsystem.component.LoadingScreen
import be.streaming.realstream.core.designsystem.component.Logo
import be.streaming.realstream.core.designsystem.component.TvButton
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.text.positionText
import be.streaming.realstream.core.designsystem.text.text
import be.streaming.realstream.core.designsystem.theme.Night
import be.streaming.realstream.core.domain.model.SubtitleStyle
import kotlinx.coroutines.delay
import be.streaming.realstream.core.designsystem.R as DesignR

internal const val HIDE_CONTROLS_AFTER_MS = 5_000L
private const val POSITION_EVERY_MS = 250L

/** Une coupure plus courte ne se remarque pas : l'annoncer ferait clignoter l'écran. */
private const val SHOW_BUFFERING_AFTER_MS = 500L

/** Place des sous-titres, en part de la hauteur : au-dessus des commandes quand elles sont là. */
private const val SUBTITLES_BOTTOM = 0.07f
private const val SUBTITLES_ABOVE_CONTROLS = 0.31f

/** Au-dessus de deux lignes de sous-titres. */
internal val SkipButtonBottom = 112.dp

/** Hauteur des commandes du bas, au doigt. */
private val TouchControlsHeight = 140.dp

/** Lecteur vidéo. On y entre depuis une fiche ou l'accueil, et Retour y ramène. */
@Composable
fun PlayerScreen(link: String, name: String, torrentId: String, onBack: () -> Unit, viewModel: PlayerViewModel = hiltViewModel()) {
    LaunchedEffect(link) { viewModel.open(link, name, torrentId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val playback = rememberPlayback(viewModel)
    val controls = remember { ControlsState() }
    val isTelevision = LocalIsTelevision.current
    val smallWindow = if (isTelevision) null else rememberSmallWindow(playback)
    val isSmall = smallWindow?.isOpen == true
    if (!isTelevision) {
        HideSystemBars()
        ShareWithSystem(playback.player, nowPlaying, viewModel)
    }

    // Avant le changement d'écran : le son s'arrête tout de suite, et la fiche lit une position à jour.
    fun leave() {
        val player = playback.player
        player.pause()
        viewModel.onProgress(player.currentPosition, player.duration)
        onBack()
    }
    // Une fiche ne se lirait pas dans la petite fenêtre : on n'y revient qu'en grand
    LaunchedEffect(state, isSmall) { if (state is PlayerUiState.Ended && !isSmall) onBack() }

    val showsVideo = state !is PlayerUiState.Loading && state !is PlayerUiState.Error
    // Une image qui n'a pas la forme de l'écran laisse des bandes : du noir pur, comme un écran éteint. La couleur de l'app s'y verrait en gris
    Box(Modifier.fillMaxSize().background(if (showsVideo) Color.Black else Night)) {
        // La même vue jusqu'au bout : elle garde la dernière image derrière « À suivre », et dans la petite fenêtre
        if (showsVideo) {
            val subtitlesBottom = when {
                !controls.isVisible || isSmall || state is PlayerUiState.UpNext -> SUBTITLES_BOTTOM
                isTelevision -> SUBTITLES_ABOVE_CONTROLS
                else -> (TouchControlsHeight / LocalConfiguration.current.screenHeightDp.dp).coerceAtMost(0.5f)
            }
            val style by viewModel.subtitleStyle.collectAsStateWithLifecycle()
            VideoView(playback, SubtitlePlace(subtitlesBottom, controls.panel), style)
        }
        when (val shown = state) {
            is PlayerUiState.Loading -> when {
                isSmall -> Waiting()
                else -> {
                    LoadingScreen(stringResource(R.string.player_loading, nowPlaying.name.ifEmpty { name }))
                    if (!isTelevision) BackButton(onBack, Modifier.padding(controlsMargins()))
                }
            }
            is PlayerUiState.Error -> when {
                // Ce qu'on peut y faire attend le retour en grand
                isSmall -> Text(
                    text = shown.message.text(),
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(12.dp)
                )
                else -> ErrorScreen(shown.message, onRetry = viewModel::retry, onBack = onBack)
            }
            is PlayerUiState.Ready -> when {
                isTelevision -> Watching(playback, controls, nowPlaying, viewModel, ::leave)
                isSmall -> if (playback.isBuffering) Waiting()
                else -> TouchWatching(playback, controls, nowPlaying, viewModel, smallWindow, ::leave)
            }
            is PlayerUiState.UpNext -> nowPlaying.next?.let { UpNext(nowPlaying, it, isSmall, onPlay = viewModel::playNext, onStop = onBack) }
            is PlayerUiState.Ended -> Unit
        }
    }
}

/** Ce qui est posé sur l'image. */
@Stable
internal class ControlsState {
    /** Titre, avancement et boutons : là au début, le temps de les découvrir. */
    var isShown by mutableStateOf(true)
    var panel by mutableStateOf<PlayerPanel?>(null)

    /** Vrai jusqu'à ce que les boutons, qui viennent d'apparaître, aient pris le focus. */
    var focusesButtons by mutableStateOf(false)
    var isOnButtons by mutableStateOf(false)

    val isVisible: Boolean get() = isShown && panel == null
}

/** Les commandes, et ce que fait la télécommande (voir [remoteAction]). */
@Composable
private fun Watching(playback: Playback, controls: ControlsState, nowPlaying: NowPlaying, viewModel: PlayerViewModel, onLeave: () -> Unit) {
    val screen = remember { FocusRequester() }
    // Chaque touche relance le délai avant de masquer les commandes
    var keyPresses by remember { mutableIntStateOf(0) }
    LaunchedEffect(controls.isVisible, keyPresses, playback.isPlaying) {
        if (!controls.isVisible || !playback.isPlaying) return@LaunchedEffect
        delay(HIDE_CONTROLS_AFTER_MS)
        controls.isShown = false
    }
    LaunchedEffect(Unit) { controls.isShown = true }
    val introSkip = rememberIntroSkip(playback)
    val skipButton = remember { FocusRequester() }
    val isSkipOffered = introSkip.isOffered && !controls.isShown && controls.panel == null
    WithdrawOffer(introSkip, isSkipOffered)
    // Quand un bouton disparaît, le focus part avec lui : l'écran le reprend, sinon la touche suivante serait perdue
    LaunchedEffect(controls.isVisible, isSkipOffered) {
        if (!controls.isVisible) controls.isOnButtons = false
        if (controls.panel == null && !controls.focusesButtons) (if (isSkipOffered) skipButton else screen).requestFocus()
    }
    FollowPosition(playback, controls)
    BackHandler {
        when {
            controls.isShown -> controls.isShown = false
            isSkipOffered -> introSkip.isOffered = false
            else -> onLeave()
        }
    }

    fun perform(action: RemoteAction, repeatCount: Int) {
        val isFirstPress = repeatCount == 0
        controls.isShown = true
        when (action) {
            RemoteAction.PLAY_PAUSE -> if (isFirstPress && !playback.confirmSeek()) playback.togglePlayPause()
            RemoteAction.PLAY -> playback.play()
            RemoteAction.PAUSE -> playback.pause()
            RemoteAction.BACKWARD -> playback.seekBy(-seekStepMs(repeatCount))
            RemoteAction.FORWARD -> playback.seekBy(seekStepMs(repeatCount))
            RemoteAction.SHOW_TITLE -> screen.requestFocus()
            RemoteAction.SHOW_BUTTONS -> controls.focusesButtons = true
            RemoteAction.SHOW_LANGUAGES -> controls.panel = PlayerPanel.LANGUAGES
            RemoteAction.PREVIOUS -> if (isFirstPress) viewModel.playPrevious()
            RemoteAction.NEXT -> if (isFirstPress) viewModel.playNext()
            RemoteAction.LEAVE -> onLeave()
        }
    }

    val playPauseLabel = stringResource(if (playback.isPlaying) R.string.player_pause else R.string.player_resume)
    val position = stringResource(R.string.player_position, positionText(playback.shownPositionMs), positionText(playback.durationMs))
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent {
                if (it.type == KeyEventType.KeyDown) keyPresses++
                false
            }
            .onKeyEvent { event ->
                val action = remoteAction(event.nativeKeyEvent.keyCode, controls.isOnButtons) ?: return@onKeyEvent false
                if (event.type == KeyEventType.KeyDown) perform(action, event.nativeKeyEvent.repeatCount)
                true
            }
            .focusRequester(screen)
            .semantics {
                contentDescription = nowPlaying.name
                // Pas pendant la lecture : TalkBack la répéterait sans arrêt
                if (!playback.isPlaying || playback.seekTargetMs != null) stateDescription = position
                onClick(playPauseLabel) {
                    playback.togglePlayPause()
                    true
                }
            }
            .focusable()
    ) {
        if (playback.isBuffering) Buffering()
        if (isSkipOffered) {
            TvButton(
                text = stringResource(R.string.player_skip_intro),
                icon = DesignR.drawable.ic_next,
                onClick = introSkip::skip,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = ScreenEdge, bottom = SkipButtonBottom).focusRequester(skipButton)
            )
        }
        AnimatedVisibility(controls.isVisible, enter = fadeIn(), exit = fadeOut()) {
            PlayerControls(
                playback = playback,
                nowPlaying = nowPlaying,
                isOnTimeline = !controls.isOnButtons,
                takesFocus = controls.focusesButtons,
                onFocusTaken = { controls.focusesButtons = false },
                onButtonsFocus = { controls.isOnButtons = it },
                actions = PlayerActions(
                    restart = {
                        viewModel.restart()
                        playback.restart()
                    },
                    previous = viewModel::playPrevious,
                    next = viewModel::playNext,
                    skipIntro = {
                        introSkip.skip()
                        controls.isShown = false
                    },
                    show = { controls.panel = it }
                ),
                canSkipIntro = introSkip.isPossible
            )
        }
    }
    PlayerPanels(playback, controls, viewModel)
}

/** Tient l'avancement à jour tant qu'il est affiché. */
@Composable
internal fun FollowPosition(playback: Playback, controls: ControlsState) {
    LaunchedEffect(controls.isVisible) {
        while (controls.isVisible) {
            playback.refresh()
            delay(POSITION_EVERY_MS)
        }
    }
}

/** L'image et ses sous-titres. L'écran reste allumé pendant la lecture. */
@Composable
private fun VideoView(playback: Playback, place: SubtitlePlace, style: SubtitleStyle) {
    // Pour régler les sous-titres, il faut en voir : une phrase d'exemple attend la prochaine du film
    val sample = stringResource(R.string.player_subtitles_sample).takeIf { place.panel == PlayerPanel.SUBTITLES && !playback.showsSubtitle }
    val panelWidth = with(LocalDensity.current) { if (place.panel == null) 0 else panelWidth().roundToPx() }
    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                useController = false
                isFocusable = false
                descendantFocusability = PlayerView.FOCUS_BLOCK_DESCENDANTS
                layoutParams = android.view.ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                player = playback.player
            }
        },
        update = { view ->
            // Sans cela, l'écran s'éteint ou l'économiseur démarre au milieu du film
            view.keepScreenOn = playback.isPlaying
            view.subtitleView?.let {
                it.show(style, place.bottom, panelWidth)
                it.setCues(if (sample == null) playback.player.currentCues.cues else listOf(Cue.Builder().setText(sample).build()))
            }
        },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
internal fun BoxScope.Buffering() {
    var isLong by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SHOW_BUFFERING_AFTER_MS)
        isLong = true
    }
    if (isLong) Waiting()
}

@Composable
private fun BoxScope.Waiting() = Logo(Modifier.align(Alignment.Center).width(90.dp), moving = true)
