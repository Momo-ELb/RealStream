package be.streaming.realstream.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.streaming.realstream.core.designsystem.component.SidePanel
import be.streaming.realstream.core.designsystem.component.SidePanelWidth
import be.streaming.realstream.core.designsystem.device.LocalIsTelevision
import be.streaming.realstream.core.designsystem.text.appLocale
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.designsystem.theme.Panel
import java.text.NumberFormat
import be.streaming.realstream.core.designsystem.R as DesignR

private val TouchPanelWidth = 332.dp
private val SPEEDS = listOf(0.75f, NORMAL_SPEED, 1.25f, 1.5f, 1.75f, 2f)

/** Ce qu'on règle sur le bord de l'image, en la regardant. */
internal enum class PlayerPanel { LANGUAGES, SUBTITLES, SPEED }

/** Place que prend un panneau ouvert. */
@Composable
internal fun panelWidth(): Dp = when {
    LocalIsTelevision.current -> SidePanelWidth
    else -> TouchPanelWidth + WindowInsets.safeDrawing.asPaddingValues().calculateEndPadding(LocalLayoutDirection.current)
}

/** Le panneau ouvert, s'il y en a un. Retour revient au précédent, puis à l'image ; toucher à côté fait de même. */
@Composable
internal fun PlayerPanels(playback: Playback, controls: ControlsState, viewModel: PlayerViewModel) {
    val panel = controls.panel ?: return
    // En revenant des réglages des sous-titres, on retrouve la ligne qui y menait
    var comesBack by remember { mutableStateOf(false) }

    fun close() {
        comesBack = panel == PlayerPanel.SUBTITLES
        controls.panel = if (comesBack) PlayerPanel.LANGUAGES else null
    }
    // Sans voile, les sous-titres qu'on règle se voient tels qu'ils seront
    PanelFrame(isImageVeiled = panel != PlayerPanel.SUBTITLES, ::close) {
        key(panel) {
            val focus = remember { FocusRequester() }
            val adjustFocus = remember { FocusRequester() }
            if (LocalIsTelevision.current) {
                LaunchedEffect(Unit) { (if (comesBack && panel == PlayerPanel.LANGUAGES) adjustFocus else focus).requestFocus() }
            }
            when (panel) {
                PlayerPanel.LANGUAGES ->
                    Languages(playback, viewModel::saveSubtitleLanguage, { controls.panel = PlayerPanel.SUBTITLES }, focus, adjustFocus)
                PlayerPanel.SUBTITLES -> {
                    val style by viewModel.subtitleStyle.collectAsStateWithLifecycle()
                    val delay by viewModel.subtitleDelayMs.collectAsStateWithLifecycle()
                    SubtitleSettings(playback, style, viewModel::saveSubtitleStyle, delay, viewModel::delaySubtitles, focus, ::close)
                }
                PlayerPanel.SPEED -> Speeds(playback, focus)
            }
        }
    }
}

@Composable
private fun PanelFrame(isImageVeiled: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (LocalIsTelevision.current) {
        SidePanel(onDismiss, dimmed = false) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
        }
    } else {
        TouchPanel(isImageVeiled, onDismiss, content)
    }
}

/** Dans la fenêtre du lecteur : une fenêtre de plus ferait revenir l'heure et la barre du système par-dessus la vidéo. */
@Composable
private fun TouchPanel(isImageVeiled: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onDismiss)
    val close = stringResource(DesignR.string.error_back)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(if (isImageVeiled) Ink.copy(alpha = 0.45f) else Color.Transparent)
                .clickable(interactionSource = null, indication = null, onClick = onDismiss)
                .semantics { contentDescription = close }
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .background(Panel)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Vertical))
                .width(TouchPanelWidth)
                .verticalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 20.dp, top = 18.dp, bottom = 18.dp),
            content = content
        )
    }
}

@Composable
private fun Speeds(playback: Playback, focus: FocusRequester) {
    val canChange = remember { playback.canChangeSpeed() }
    val title = stringResource(R.string.player_speed)
    Heading(title)
    SPEEDS.filter { canChange || it == NORMAL_SPEED }.forEach { speed ->
        val name = if (speed == NORMAL_SPEED) stringResource(R.string.player_speed_normal) else speedText(speed)
        Choice(name, isSelected = speed == playback.speed, focus, description = "$title, $name") { playback.changeSpeed(speed) }
    }
    PanelNote(stringResource(if (canChange) R.string.player_speed_note else R.string.player_speed_unavailable))
}

/** « 1,25× » */
@Composable
internal fun speedText(speed: Float): String {
    val locale = appLocale()
    return remember(speed, locale) { NumberFormat.getInstance(locale).format(speed) + "×" }
}

/** Ce qu'il faut savoir d'un réglage, sous ses choix. */
@Composable
internal fun PanelNote(text: String) {
    val start = if (LocalIsTelevision.current) 0.dp else 14.dp
    Text(text, Modifier.padding(start = start, top = 14.dp), Mist, style = MaterialTheme.typography.bodySmall)
}
