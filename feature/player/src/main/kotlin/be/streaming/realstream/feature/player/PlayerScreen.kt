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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import be.streaming.realstream.core.designsystem.component.ErrorScreen
import be.streaming.realstream.core.designsystem.component.LoadingScreen
import be.streaming.realstream.core.designsystem.component.Logo
import be.streaming.realstream.core.designsystem.theme.Night
import kotlinx.coroutines.delay

private const val HIDE_CONTROLS_AFTER_MS = 5_000L
private const val POSITION_EVERY_MS = 250L

/** Une coupure plus courte ne se remarque pas : l'annoncer ferait clignoter l'écran. */
private const val SHOW_BUFFERING_AFTER_MS = 500L

/** Place des sous-titres, en part de la hauteur : au-dessus des commandes quand elles sont là. */
private const val SUBTITLES_BOTTOM = 0.07f
private const val SUBTITLES_ABOVE_CONTROLS = 0.31f

/** Lecteur vidéo. On y entre depuis une fiche ou l'accueil, et Retour y ramène. */
@Composable
fun PlayerScreen(link: String, name: String, torrentId: String, onBack: () -> Unit, viewModel: PlayerViewModel = hiltViewModel()) {
    LaunchedEffect(link) { viewModel.open(link, name, torrentId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val playback = rememberPlayback(viewModel)
    val controls = remember { ControlsState() }

    // Avant le changement d'écran : le son s'arrête tout de suite, et la fiche lit une position à jour.
    fun leave() {
        val player = playback.player
        player.pause()
        viewModel.onProgress(player.currentPosition, player.duration)
        onBack()
    }
    LaunchedEffect(state) { if (state is PlayerUiState.Ended) onBack() }

    Box(Modifier.fillMaxSize().background(Night)) {
        // La même vue pour « À suivre » : elle garde la dernière image derrière elle
        if (state is PlayerUiState.Ready || state is PlayerUiState.UpNext) VideoView(playback, controls.isVisible)
        when (val shown = state) {
            is PlayerUiState.Loading -> LoadingScreen(stringResource(R.string.player_loading, nowPlaying.name.ifEmpty { name }))
            is PlayerUiState.Error -> ErrorScreen(shown.message, onRetry = viewModel::retry, onBack = onBack)
            is PlayerUiState.Ready -> Watching(playback, controls, nowPlaying, viewModel, ::leave)
            is PlayerUiState.UpNext -> nowPlaying.next?.let { UpNext(nowPlaying, it, onPlay = viewModel::playNext, onStop = onBack) }
            is PlayerUiState.Ended -> Unit
        }
    }
}

/** Ce qui est posé sur l'image. */
@Stable
private class ControlsState {
    /** Titre, avancement et boutons : là au début, le temps de les découvrir. */
    var isShown by mutableStateOf(true)
    var showsLanguages by mutableStateOf(false)

    /** Vrai jusqu'à ce que les boutons, qui viennent d'apparaître, aient pris le focus. */
    var focusesButtons by mutableStateOf(false)
    var isOnButtons by mutableStateOf(false)

    val isVisible: Boolean get() = isShown && !showsLanguages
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
    // Quand les boutons disparaissent, le focus part avec eux : l'écran le reprend, sinon la touche suivante serait perdue
    LaunchedEffect(controls.isVisible) {
        if (!controls.isVisible) controls.isOnButtons = false
        if (!controls.showsLanguages && !controls.focusesButtons) screen.requestFocus()
    }
    LaunchedEffect(controls.isVisible) {
        while (controls.isVisible) {
            playback.refresh()
            delay(POSITION_EVERY_MS)
        }
    }
    BackHandler { if (controls.isShown) controls.isShown = false else onLeave() }

    fun perform(action: RemoteAction, repeatCount: Int) {
        val isFirstPress = repeatCount == 0
        controls.isShown = true
        when (action) {
            RemoteAction.PLAY_PAUSE -> if (isFirstPress && !playback.confirmSeek()) playback.togglePlayPause()
            RemoteAction.PLAY -> playback.player.play()
            RemoteAction.PAUSE -> playback.player.pause()
            RemoteAction.BACKWARD -> playback.seekBy(-seekStepMs(repeatCount))
            RemoteAction.FORWARD -> playback.seekBy(seekStepMs(repeatCount))
            RemoteAction.SHOW_TITLE -> screen.requestFocus()
            RemoteAction.SHOW_BUTTONS -> controls.focusesButtons = true
            RemoteAction.SHOW_LANGUAGES -> controls.showsLanguages = true
            RemoteAction.PREVIOUS -> if (isFirstPress) viewModel.playPrevious()
            RemoteAction.NEXT -> if (isFirstPress) viewModel.playNext()
            RemoteAction.LEAVE -> onLeave()
        }
    }

    val playPauseLabel = stringResource(if (playback.isPlaying) R.string.player_pause else R.string.player_resume)
    val position = stringResource(R.string.player_position, timeText(playback.shownPositionMs), timeText(playback.durationMs))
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
                    showLanguages = { controls.showsLanguages = true }
                )
            )
        }
    }
    if (controls.showsLanguages) {
        LanguagePanel(playback, viewModel::saveSubtitleLanguage, onDismiss = { controls.showsLanguages = false })
    }
}

/** L'image et ses sous-titres. L'écran reste allumé pendant la lecture. */
@Composable
private fun VideoView(playback: Playback, controlsVisible: Boolean) {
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
            // Sans cela, l'économiseur d'écran du téléviseur démarre au milieu du film
            view.keepScreenOn = playback.isPlaying
            view.subtitleView?.setBottomPaddingFraction(if (controlsVisible) SUBTITLES_ABOVE_CONTROLS else SUBTITLES_BOTTOM)
        },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun BoxScope.Buffering() {
    var isLong by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SHOW_BUFFERING_AFTER_MS)
        isLong = true
    }
    if (isLong) Logo(Modifier.align(Alignment.Center).width(90.dp), moving = true)
}
