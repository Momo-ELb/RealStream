package be.streaming.realstream.feature.player

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.component.TouchButton
import be.streaming.realstream.core.designsystem.component.TouchIconButton
import be.streaming.realstream.core.designsystem.component.WaitingLines
import be.streaming.realstream.core.designsystem.text.appLocale
import be.streaming.realstream.core.designsystem.text.positionText
import be.streaming.realstream.core.designsystem.text.remainingText
import be.streaming.realstream.core.designsystem.theme.Blue
import be.streaming.realstream.core.designsystem.theme.Chalk
import be.streaming.realstream.core.designsystem.theme.Night
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import be.streaming.realstream.core.designsystem.R as DesignR

/** Au-delà, deux touchers sont deux gestes différents. */
private const val DOUBLE_TAP_MS = 300L

/** Temps pendant lequel un toucher de plus ajoute 10 secondes au saut. */
private const val SKIP_SHOWN_MS = 900L
private const val SKIP_SECONDS = (SEEK_STEP_MS / 1_000).toInt()

/** Côté de l'image. Le temps d'un film s'écoule de gauche à droite, même quand on lit de droite à gauche. */
private enum class Side(val direction: Int) { LEFT(-1), RIGHT(1) }

/** Sauts qui s'additionnent tant qu'on touche le même côté. */
@Stable
private class Skips(private val playback: Playback) {
    var side by mutableStateOf<Side?>(null)
        private set
    var count by mutableIntStateOf(0)
        private set

    fun skip(to: Side) {
        count = if (side == to) count + 1 else 1
        side = to
        playback.seekBy(to.direction * SEEK_STEP_MS)
    }

    fun end() {
        side = null
    }
}

/**
 * Lecture au doigt. Toucher l'image montre ou cache les commandes ; deux fois de suite sur un côté, on recule ou on avance de
 * 10 secondes.
 */
@Composable
internal fun TouchWatching(
    playback: Playback,
    controls: ControlsState,
    nowPlaying: NowPlaying,
    viewModel: PlayerViewModel,
    smallWindow: SmallWindow?,
    onLeave: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val skips = remember(playback) { Skips(playback) }
    var touches by remember { mutableIntStateOf(0) }
    HideWhenIdle(playback, controls, touches)
    FollowPosition(playback, controls)
    LaunchedEffect(Unit) { controls.isShown = true }
    val introSkip = rememberIntroSkip(playback)
    LaunchedEffect(skips.side, skips.count) {
        delay(SKIP_SHOWN_MS)
        skips.end()
    }
    BackHandler(onBack = onLeave)

    // Le temps d'un saut, son annonce prend la place des commandes
    fun areControlsSeen() = controls.isVisible && skips.side == null
    fun showControls(show: Boolean) {
        skips.end()
        controls.isShown = show
    }

    val toggleLabel = stringResource(if (areControlsSeen()) R.string.player_hide_controls else R.string.player_show_controls)
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            // Chaque toucher relance le délai avant de cacher les commandes, sans rien prendre aux boutons
            awaitPointerEventScope {
                while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) touches++
            }
        }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(skips) { detectTaps(scope, skips, ::areControlsSeen, ::showControls) }
                .semantics {
                    contentDescription = nowPlaying.name
                    onClick(toggleLabel) {
                        showControls(!areControlsSeen())
                        true
                    }
                }
        )
        if (playback.isBuffering && !controls.isVisible) Buffering()
        skips.side?.let { SkipFeedback(it, skips.count) }
        val isSkipOffered = introSkip.isOffered && !controls.isShown && controls.panel == null && skips.side == null
        WithdrawOffer(introSkip, isSkipOffered)
        if (isSkipOffered) {
            SkipIntroButton(introSkip, Modifier.align(Alignment.BottomEnd).padding(controlsMargins()).padding(end = 12.dp, bottom = 60.dp))
        }
        AnimatedVisibility(areControlsSeen(), enter = fadeIn(), exit = fadeOut()) {
            TouchControls(playback, nowPlaying, introSkip, smallWindow, onLeave, viewModel::playNext) { controls.panel = it }
        }
        PlayerPanels(playback, controls, viewModel)
    }
}

/** Les commandes s'effacent d'elles-mêmes, sauf en pause ; qui a demandé plus de temps dans les réglages d'accessibilité l'obtient. */
@Composable
private fun HideWhenIdle(playback: Playback, controls: ControlsState, touches: Int) {
    val timeout = LocalAccessibilityManager.current
        ?.calculateRecommendedTimeoutMillis(HIDE_CONTROLS_AFTER_MS, containsIcons = true, containsText = true, containsControls = true)
        ?: HIDE_CONTROLS_AFTER_MS
    LaunchedEffect(controls.isVisible, touches, playback.isPlaying, playback.isHeld) {
        if (!controls.isVisible || !playback.isPlaying || playback.isHeld) return@LaunchedEffect
        delay(timeout)
        controls.isShown = false
    }
}

/** Un toucher seul montre ou cache les commandes ; dès le deuxième sur le même côté, chacun saute. */
private suspend fun PointerInputScope.detectTaps(
    scope: CoroutineScope,
    skips: Skips,
    areControlsSeen: () -> Boolean,
    showControls: (Boolean) -> Unit
) {
    var lastSide: Side? = null
    var lastAt = 0L
    var pending: Job? = null
    awaitEachGesture {
        awaitFirstDown()
        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
        val side = if (up.position.x < size.width / 2) Side.LEFT else Side.RIGHT
        val isAgain = side == lastSide && up.uptimeMillis - lastAt < DOUBLE_TAP_MS
        lastSide = side
        lastAt = up.uptimeMillis
        pending?.cancel()
        if (isAgain || skips.side == side) {
            skips.skip(side)
        } else {
            // Décidé en touchant : le temps d'attendre un deuxième toucher, les commandes ont pu revenir ou partir d'elles-mêmes
            val show = !areControlsSeen()
            pending = scope.launch {
                delay(DOUBLE_TAP_MS)
                showControls(show)
            }
        }
    }
}

/** De combien on vient de sauter, du côté qu'on a touché. */
@Composable
private fun BoxScope.SkipFeedback(side: Side, count: Int) = LeftToRight {
    val isBack = side == Side.LEFT
    Canvas(Modifier.matchParentSize()) {
        val oval = Size(size.width * 0.5f, size.height * 1.3f)
        val corner = Offset(if (isBack) -oval.width * 0.29f else size.width - oval.width * 0.71f, (size.height - oval.height) / 2)
        // Assez sombre pour se lire sur la neige, à peine plus clair que la nuit
        drawOval(Ink.copy(alpha = 0.62f), corner, oval)
        drawOval(Color.White.copy(alpha = 0.08f), corner, oval)
    }
    Column(
        modifier = Modifier.align(if (isBack) Alignment.CenterStart else Alignment.CenterEnd).fillMaxWidth(0.35f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Canvas(Modifier.size(60.dp, 38.dp)) {
            scale(scaleX = if (isBack) -1f else 1f, scaleY = 1f) {
                listOf(4.dp to 30.dp, 19.dp to 54.dp, 34.dp to 30.dp).forEach { (y, end) ->
                    drawLine(Color.White, Offset(4.dp.toPx(), y.toPx()), Offset(end.toPx(), y.toPx()), 6.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        val seconds = count * SKIP_SECONDS
        Text(pluralStringResource(R.plurals.player_seconds, seconds, seconds), style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun TouchControls(
    playback: Playback,
    nowPlaying: NowPlaying,
    introSkip: IntroSkip,
    smallWindow: SmallWindow?,
    onLeave: () -> Unit,
    onNext: () -> Unit,
    onShow: (PlayerPanel) -> Unit
) {
    // Sans ce voile, les boutons du milieu disparaîtraient sur une image claire
    Box(Modifier.fillMaxSize().background(Ink.copy(alpha = 0.45f))) {
        Box(Modifier.fillMaxWidth().height(130.dp).background(Brush.verticalGradient(listOf(Ink.copy(alpha = 0.82f), Ink.copy(alpha = 0f)))))
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(170.dp)
                .background(Brush.verticalGradient(listOf(Ink.copy(alpha = 0f), Ink.copy(alpha = 0.88f))))
        )
        Box(Modifier.fillMaxSize().padding(controlsMargins())) {
            Header(playback, nowPlaying, smallWindow, onLeave, onShow)
            LeftToRight {
                CenterButtons(playback, Modifier.align(Alignment.Center))
                Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp)) {
                    if (introSkip.isPossible) SkipIntroButton(introSkip, Modifier.align(Alignment.End).padding(bottom = 10.dp))
                    Bottom(playback, nowPlaying, onNext)
                }
            }
        }
    }
}

/** Les mêmes des deux côtés, même si l'appareil photo mord sur l'un d'eux : « Pause » reste au milieu de l'image. */
@Composable
internal fun controlsMargins(): PaddingValues {
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current
    val side = maxOf(safe.calculateLeftPadding(direction), safe.calculateRightPadding(direction)) + 12.dp
    return PaddingValues(start = side, end = side, top = safe.calculateTopPadding() + 12.dp, bottom = safe.calculateBottomPadding() + 12.dp)
}

@Composable
private fun Header(playback: Playback, nowPlaying: NowPlaying, smallWindow: SmallWindow?, onLeave: () -> Unit, onShow: (PlayerPanel) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BackButton(onLeave)
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(nowPlaying.name, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val detail = detailText(nowPlaying)
            if (detail.isNotEmpty()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = Chalk, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        SpeedButton(playback.speed) { onShow(PlayerPanel.SPEED) }
        if (smallWindow != null) TouchIconButton(DesignR.drawable.ic_small_window, stringResource(R.string.player_small_window), smallWindow::open)
        if (!playback.tracks.isEmpty) {
            TouchIconButton(DesignR.drawable.ic_subtitles, stringResource(R.string.player_languages), { onShow(PlayerPanel.LANGUAGES) })
        }
    }
}

/** Un compteur, ou la vitesse elle-même quand elle n'est pas normale. */
@Composable
private fun SpeedButton(speed: Float, onClick: () -> Unit) {
    val description = stringResource(R.string.player_speed)
    if (speed == NORMAL_SPEED) return TouchIconButton(DesignR.drawable.ic_speed, description, onClick)
    val text = speedText(speed)
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$description, $text" }
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, style = MaterialTheme.typography.titleSmall) }
}

@Composable
internal fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier) =
    TouchIconButton(DesignR.drawable.ic_back, stringResource(DesignR.string.error_back), onBack, modifier)

/** Reculer, lire ou mettre en pause, avancer. */
@Composable
private fun CenterButtons(playback: Playback, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(58.dp)) {
        SkipButton(DesignR.drawable.ic_restart, stringResource(R.string.player_rewind, SKIP_SECONDS)) { playback.seekBy(-SEEK_STEP_MS) }
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(Color.White)
                .clickable(role = Role.Button) { if (!playback.confirmSeek()) playback.togglePlayPause() },
            contentAlignment = Alignment.Center
        ) {
            val description = stringResource(if (playback.isPlaying) R.string.player_pause else R.string.player_resume)
            if (playback.isBuffering && playback.isPlaying) {
                WaitingLines(Modifier.semantics { contentDescription = description })
            } else {
                val icon = if (playback.isPlaying) DesignR.drawable.ic_pause else DesignR.drawable.ic_play
                Icon(painterResource(icon), description, Modifier.size(34.dp), tint = Night)
            }
        }
        SkipButton(DesignR.drawable.ic_forward, stringResource(R.string.player_forward, SKIP_SECONDS)) { playback.seekBy(SEEK_STEP_MS) }
    }
}

@Composable
private fun SkipButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(64.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(icon), description, Modifier.size(46.dp), tint = Color.White)
        Text(
            text = "%d".format(appLocale(), SKIP_SECONDS),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.clearAndSetSemantics {} // c'est déjà le nom du bouton
        )
    }
}

@Composable
private fun SkipIntroButton(introSkip: IntroSkip, modifier: Modifier) =
    TouchButton(stringResource(R.string.player_skip_intro), introSkip::skip, modifier, DesignR.drawable.ic_next, main = true)

/** Où on en est, l'épisode suivant, la ligne de temps et ce qu'il reste. */
@Composable
private fun Bottom(playback: Playback, nowPlaying: NowPlaying, onNext: () -> Unit) {
    if (playback.durationMs <= 0L) return
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(positionText(playback.shownPositionMs), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            nowPlaying.next?.let { TouchButton(neighbourText(it, R.string.player_next), onNext, icon = DesignR.drawable.ic_next) }
        }
        TouchTimeline(playback)
        Text(
            text = remainingText(playback.durationMs - playback.shownPositionMs),
            style = MaterialTheme.typography.bodySmall,
            color = Chalk,
            modifier = Modifier.align(Alignment.End)
        )
    }
}

/** Ligne de temps qu'on tire du doigt : la vidéo suit quand on la lâche. TalkBack la règle comme un curseur. */
@Composable
private fun TouchTimeline(playback: Playback) {
    val label = stringResource(R.string.player_timeline)
    val position = stringResource(R.string.player_position, positionText(playback.shownPositionMs), positionText(playback.durationMs))
    val played = (playback.shownPositionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f)
    val buffered = (playback.bufferedMs.toFloat() / playback.durationMs).coerceIn(played, 1f)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            // Près du bord, le même geste servirait à revenir en arrière
            .systemGestureExclusion()
            .pointerInput(playback) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    playback.hold(down.position.x / size.width)
                    val isReleased = horizontalDrag(down.id) {
                        it.consume()
                        playback.hold(it.position.x / size.width)
                    }
                    if (isReleased) playback.confirmSeek() else playback.cancelSeek()
                }
            }
            .semantics {
                contentDescription = label
                stateDescription = position
                progressBarRangeInfo = ProgressBarRangeInfo(played, 0f..1f)
                setProgress { part ->
                    playback.hold(part)
                    playback.confirmSeek()
                }
            }
    ) {
        bar(0f, size.width, Color.White.copy(alpha = 0.32f))
        bar(0f, size.width * buffered, Color.White.copy(alpha = 0.4f))
        bar(0f, size.width * played, Blue)
        head(size.width * played, isHeld = playback.isHeld)
    }
}

private fun DrawScope.bar(from: Float, to: Float, color: Color) {
    if (to > from) drawLine(color, Offset(from, center.y), Offset(to, center.y), 6.dp.toPx(), StrokeCap.Round)
}

/** Tête de lecture : le trait blanc du logo entre ses deux traits bleus, qui la suivent. */
private fun DrawScope.head(x: Float, isHeld: Boolean) {
    val gap = 10.dp.toPx()
    listOf(center.y - gap, center.y + gap).forEach { y ->
        val start = (x - 27.dp.toPx()).coerceAtLeast(0f)
        val end = x - gap
        if (end > start) drawLine(Blue, Offset(start, y), Offset(end, y), 4.8.dp.toPx(), StrokeCap.Round)
    }
    drawLine(Color.White, Offset(x - 7.dp.toPx(), center.y), Offset(x, center.y), (if (isHeld) 14 else 8).dp.toPx(), StrokeCap.Round)
}

@Composable
private fun LeftToRight(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)
